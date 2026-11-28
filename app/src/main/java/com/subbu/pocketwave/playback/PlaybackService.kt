package com.subbu.pocketwave.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.subbu.pocketwave.R
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import kotlinx.coroutines.flow.first
import com.google.android.gms.cast.framework.CastContext
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.subbu.pocketwave.MainActivity
import com.subbu.pocketwave.USER_AGENT
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.widget.PocketWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch

/**
 * Plays streams in the background. Also serves Android Auto, the system media controls,
 * Bluetooth/headset/S Pen media keys and Galaxy Watch through the same Media3 session.
 */
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var exo: ExoPlayer
    private var castPlayer: CastPlayer? = null
    private var session: MediaLibrarySession? = null
    private var retries = 0
    private var retryJob: Job? = null
    private var widgetJob: Job? = null
    private var lastWidgetKey = ""
    private val searchCache = mutableMapOf<String, List<StationEntity>>()
    private var netCallback: ConnectivityManager.NetworkCallback? = null

    private val container get() = applicationContext.app

    override fun onCreate() {
        super.onCreate()
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(20_000)
        val sources = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(DefaultDataSource.Factory(this, http))
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
        val load = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 2_000, 4_000)
            .build()
        exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sources)
            .setLoadControl(load)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.addListener(listener)
        container.audioFx.attach(exo.audioSessionId)
        container.sleepTimer.onExpire = { fadeOutAndPause() }

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val exitButton = CommandButton.Builder()
            .setDisplayName("Exit")
            .setIconResId(R.drawable.ic_exit)
            .setSessionCommand(EXIT_COMMAND)
            .build()
        session = MediaLibrarySession.Builder(this, exo, LibraryCallback())
            .setSessionActivity(open)
            .setCustomLayout(ImmutableList.of(exitButton))
            .build()

        setupCast()
        watchNetwork()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        netCallback?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        container.sleepTimer.onExpire = null
        container.audioFx.release()
        container.nowPlaying.set(container.nowPlaying.state.value.copy(isPlaying = false, buffering = false))
        session?.release()
        session = null
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        exo.release()
        val ctx = applicationContext
        container.scope.launch { runCatching { PocketWidget().updateAll(ctx) } }
        scope.cancel()
        super.onDestroy()
    }

    // ---------- player state ----------

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retries = 0
            val id = mediaItem?.mediaId ?: return
            scope.launch(Dispatchers.Default) {
                container.repo.touchRecent(id)
                container.settings.update { it.copy(lastStationUuid = id) }
                container.repo.countClick(id)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) retries = 0
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            container.audioFx.attach(audioSessionId)
        }

        override fun onPlayerError(error: PlaybackException) {
            val p = session?.player ?: return
            if (retries >= 6) return
            retries++
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(1500L * retries)
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) p.seekToDefaultPosition()
                p.prepare()
                p.play()
            }
        }
    }

    private fun publish(player: Player) {
        val item = player.currentMediaItem
        val md = player.mediaMetadata
        val stationName = (item?.mediaMetadata?.station ?: item?.mediaMetadata?.title)?.toString().orEmpty()
        val title = md.title?.toString().orEmpty()
        val song = if (title.isNotBlank() && title != stationName) title else ""
        val np = NowPlaying(
            stationUuid = item?.mediaId.orEmpty(),
            stationName = stationName,
            song = song,
            artworkUri = item?.mediaMetadata?.artworkUri?.toString().orEmpty(),
            isPlaying = player.isPlaying,
            buffering = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            error = player.playerError?.let { "Station not answering. Retrying…" },
            casting = player === castPlayer,
        )
        val old = container.nowPlaying.state.value
        container.nowPlaying.set(np)
        if (song.isNotBlank() && song != old.song) {
            scope.launch(Dispatchers.Default) { container.repo.addSong(song, stationName) }
        }
        val key = "${np.stationUuid}|${np.isPlaying}|${np.song}"
        if (key != lastWidgetKey) {
            lastWidgetKey = key
            widgetJob?.cancel()
            widgetJob = scope.launch(Dispatchers.Default) {
                delay(400)
                runCatching { PocketWidget().updateAll(applicationContext) }
            }
        }
    }

    /** Stop button / Exit: stop the stream, forget the queue, drop the notification and end the service. */
    private fun stopEverything(endService: Boolean) {
        retryJob?.cancel()
        listOfNotNull(exo, castPlayer).forEach { p ->
            runCatching {
                p.stop()
                p.clearMediaItems()
            }
        }
        if (endService) {
            container.sleepTimer.cancel()
            stopSelf()
        }
    }

    private suspend fun fadeOutAndPause() {
        val p = session?.player ?: return
        val start = runCatching { p.volume }.getOrDefault(1f)
        for (i in 20 downTo 0) {
            runCatching { p.volume = start * i / 20f }
            delay(750)
        }
        p.pause()
        runCatching { p.volume = start }
    }

    private fun watchNetwork() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    val p = session?.player ?: return@launch
                    if (p.playerError != null && p.playWhenReady) {
                        retries = 0
                        p.prepare()
                        p.play()
                    }
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }.onSuccess { netCallback = cb }
    }

    // ---------- Cast ----------

    private fun setupCast() {
        val ctx = runCatching { CastContext.getSharedInstance(this) }.getOrNull() ?: return
        val cp = runCatching { CastPlayer(ctx) }.getOrNull() ?: return
        cp.addListener(listener)
        cp.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() = switchTo(cp)
            override fun onCastSessionUnavailable() = switchTo(exo)
        })
        castPlayer = cp
        if (cp.isCastSessionAvailable) switchTo(cp)
    }

    private fun switchTo(target: Player) {
        val s = session ?: return
        val current = s.player
        if (current === target) return
        val items = (0 until current.mediaItemCount).map { current.getMediaItemAt(it) }
        val index = current.currentMediaItemIndex.coerceAtLeast(0)
        val play = current.playWhenReady
        current.stop()
        if (items.isNotEmpty()) {
            target.setMediaItems(items, index, C.TIME_UNSET)
            target.playWhenReady = play
            target.prepare()
        }
        s.player = target
        publish(target)
    }

    // ---------- library (Android Auto, resumption, controllers) ----------

    private suspend fun contextFor(uuid: String): List<StationEntity> {
        val s = container.settings.current()
        val station = container.repo.station(uuid) ?: return emptyList()
        // Next/previous walk the band's P1..P10 when the station is one of them.
        val slots = container.repo.slotsNow(station.band).mapNotNull { it.station }
        if (slots.any { it.uuid == uuid }) return slots
        val presets = container.repo.db.presets().inFolderNow(s.activeFolder).mapNotNull { it.station }
        if (presets.any { it.uuid == uuid }) return presets
        if (station.onDial) {
            val dial = container.repo.dialNow(station.band)
            if (dial.any { it.uuid == uuid }) return dial
        }
        return listOf(station)
    }

    private suspend fun resolve(items: List<MediaItem>): List<MediaItem> = items.mapNotNull { item ->
        container.repo.station(item.mediaId)?.toMediaItem() ?: item.takeIf { it.localConfiguration != null }
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        private val root = folderItem("root", "SubbuPocketWave")

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(EXIT_COMMAND)
                .add(STOP_COMMAND)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_EXIT -> stopEverything(endService = true)
                ACTION_STOP -> stopEverything(endService = false)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(root, params))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val repo = container.repo
            val list: List<MediaItem> = when {
                parentId == "root" -> {
                    val slotFolders = Band.entries.filter { repo.slotsNow(it).isNotEmpty() }
                        .map { folderItem("slots:${it.name}", "${it.chipLabel} presets") }
                    val folders = container.settings.current().folders.map { folderItem("folder:$it", it) }
                    slotFolders + folders + folderItem("recent", "Recent") +
                        Band.entries.map { folderItem("dial:${it.name}", "${it.chipLabel} dial") }
                }
                parentId.startsWith("folder:") ->
                    repo.db.presets().inFolderNow(parentId.removePrefix("folder:")).mapNotNull { p ->
                        p.station?.toMediaItem()
                    }
                parentId.startsWith("slots:") -> {
                    val band = runCatching { Band.valueOf(parentId.removePrefix("slots:")) }.getOrNull()
                    if (band == null) emptyList() else repo.slotsNow(band).mapNotNull { it.station?.toMediaItem() }
                }
                parentId == "recent" -> repo.recent().first().map { s -> s.toMediaItem() }
                parentId.startsWith("dial:") -> {
                    val band = runCatching { Band.valueOf(parentId.removePrefix("dial:")) }.getOrNull()
                    if (band == null) emptyList() else repo.dialNow(band).map { it.toMediaItem() }
                }
                else -> emptyList()
            }
            val from = (page * pageSize).coerceAtMost(list.size)
            val to = (from + pageSize).coerceAtMost(list.size)
            LibraryResult.ofItemList(ImmutableList.copyOf(list.subList(from, to)), params)
        }

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            val s = container.repo.station(mediaId)
            if (s != null) LibraryResult.ofItem(s.toMediaItem(), null)
            else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onSearch(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> {
            scope.launch {
                val results = runSearch(query)
                searchCache[query] = results
                session.notifySearchResultChanged(browser, query, results.size, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String,
            page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            val results = searchCache[query] ?: runSearch(query)
            LibraryResult.ofItemList(ImmutableList.copyOf(results.map { it.toMediaItem() }), params)
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future { resolve(mediaItems).toMutableList() }

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>,
            startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val resolved = resolve(mediaItems)
            if (resolved.size == 1) {
                val ctx = contextFor(resolved[0].mediaId)
                val idx = ctx.indexOfFirst { it.uuid == resolved[0].mediaId }
                if (ctx.size > 1 && idx >= 0) {
                    return@future MediaSession.MediaItemsWithStartPosition(ctx.map { it.toMediaItem() }, idx, C.TIME_UNSET)
                }
            }
            val start = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
            MediaSession.MediaItemsWithStartPosition(resolved, start, C.TIME_UNSET)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            val last = container.settings.current().lastStationUuid
            val ctx = if (last.isBlank()) emptyList() else contextFor(last)
            val idx = ctx.indexOfFirst { it.uuid == last }.coerceAtLeast(0)
            MediaSession.MediaItemsWithStartPosition(ctx.map { it.toMediaItem() }, idx, C.TIME_UNSET)
        }
    }

    companion object {
        const val ACTION_EXIT = "com.subbu.pocketwave.EXIT"
        const val ACTION_STOP = "com.subbu.pocketwave.STOP"
        val EXIT_COMMAND = SessionCommand(ACTION_EXIT, Bundle.EMPTY)
        val STOP_COMMAND = SessionCommand(ACTION_STOP, Bundle.EMPTY)
    }

    private suspend fun runSearch(query: String): List<StationEntity> {
        val repo = container.repo
        val local = repo.localByName(query)
        val remote = runCatching { repo.remoteByName(query, null, null) }.getOrDefault(emptyList())
        val all = (local + remote).distinctBy { it.uuid }.take(40)
        repo.save(all)
        return all
    }
}
