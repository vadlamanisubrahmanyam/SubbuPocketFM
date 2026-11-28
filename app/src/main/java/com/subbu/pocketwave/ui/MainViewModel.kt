package com.subbu.pocketwave.ui

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.subbu.pocketwave.alarm.AlarmScheduler
import com.subbu.pocketwave.app
import com.subbu.pocketwave.data.AlarmSettings
import com.subbu.pocketwave.data.Band
import com.subbu.pocketwave.data.BandPlan
import com.subbu.pocketwave.data.BandPlans
import com.subbu.pocketwave.data.EqSettings
import com.subbu.pocketwave.data.FrequencyParser
import com.subbu.pocketwave.data.PresetEntity
import com.subbu.pocketwave.data.PresetMode
import com.subbu.pocketwave.data.PresetWithStation
import com.subbu.pocketwave.data.RecordingEntity
import com.subbu.pocketwave.data.RegionChoice
import com.subbu.pocketwave.data.RegionPlan
import com.subbu.pocketwave.data.ScheduleEntity
import com.subbu.pocketwave.data.Settings
import com.subbu.pocketwave.data.StationEntity
import com.subbu.pocketwave.data.Tuned
import com.subbu.pocketwave.playback.PlaybackService
import com.subbu.pocketwave.playback.StaticNoise
import com.subbu.pocketwave.record.Recorder
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

data class SearchUi(
    val query: String = "",
    val parsed: Tuned? = null,
    val exact: List<StationEntity> = emptyList(),
    val nearby: List<StationEntity> = emptyList(),
    val byName: List<StationEntity> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val c = application.app
    private val ctx get() = getApplication<Application>()

    val settings: StateFlow<Settings> = c.settings.flow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    private val _ready = MutableStateFlow(false)
    /** False until saved settings are loaded, so the dial does not jump on start. */
    val ready: StateFlow<Boolean> = _ready

    private val _band = MutableStateFlow(Band.FM)
    val band: StateFlow<Band> = _band
    private val _khz = MutableStateFlow(Band.entries.associateWith { BandPlans.defaultKhz(it) })

    val dial: StateFlow<List<StationEntity>> = _band.flatMapLatest { c.repo.dial(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val region: StateFlow<RegionPlan> = settings.map { s ->
        when (s.region) {
            RegionChoice.ITU_1_3 -> RegionPlan.ITU_1_3
            RegionChoice.AMERICAS -> RegionPlan.AMERICAS
            RegionChoice.AUTO -> BandPlans.regionFor(s.countryCode.ifBlank { c.locator.deviceCountry() })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, RegionPlan.ITU_1_3)

    val plan: StateFlow<BandPlan> = combine(_band, region, dial) { b, r, d -> BandPlans.plan(b, r, d.size) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BandPlans.plan(Band.FM, RegionPlan.ITU_1_3))

    val khz: StateFlow<Int> = combine(_band, _khz) { b, m -> m[b] ?: BandPlans.defaultKhz(b) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BandPlans.defaultKhz(Band.FM))

    val tuned: StateFlow<StationEntity?> = combine(dial, khz, plan) { d, k, p -> stationIn(d, k, p) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val presets: StateFlow<List<PresetWithStation>> = settings.map { it.activeFolder }.distinctUntilChanged()
        .flatMapLatest { c.repo.presetsIn(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The 10 quick slots under the dial, for the band being shown. Refreshes when the band changes. */
    val slots: StateFlow<List<PresetWithStation>> = _band.flatMapLatest { c.repo.slots(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recents = c.repo.recent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val songs = c.repo.songs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recordings = c.db.recordings().all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val schedules = c.db.recordings().upcoming(System.currentTimeMillis())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val nowPlaying = c.nowPlaying.state
    val sleepRemainingMs = c.sleepTimer.remainingMs
    val recording: StateFlow<Boolean> = Recorder.isRecording(application).stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val scan = c.scanner.state
    val eqInfo = c.audioFx.info

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages
    private val _needExactAlarm = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val needExactAlarm: SharedFlow<Unit> = _needExactAlarm

    private val controllerFuture = MediaController.Builder(
        application, SessionToken(application, ComponentName(application, PlaybackService::class.java))
    ).buildAsync()

    private suspend fun controller(): MediaController? = runCatching { controllerFuture.await() }.getOrNull()

    private val noise = StaticNoise()
    private var tuneJob: Job? = null
    private var noiseJob: Job? = null
    private var scanJob: Job? = null
    private var userTuning = false

    // ---- search ----
    val query = MutableStateFlow("")
    val searchBand = MutableStateFlow<Band?>(null)
    val searchMyCountry = MutableStateFlow(false)
    private val _search = MutableStateFlow(SearchUi())
    val search: StateFlow<SearchUi> = _search

    init {
        viewModelScope.launch {
            val s = c.settings.current()
            _band.value = s.lastBand
            _khz.value = _khz.value + s.lastKhz
            _ready.value = true
        }
        // The dial follows the station that is playing, also when it changes from the
        // notification, the car, a watch or a headset button.
        viewModelScope.launch {
            nowPlaying.map { it.stationUuid }.distinctUntilChanged().collect { uuid ->
                if (uuid.isBlank() || userTuning) return@collect
                val st = c.repo.station(uuid) ?: return@collect
                if (st.onDial) {
                    _band.value = st.band
                    setKhz(st.band, st.khz, persist = true)
                }
            }
        }
        viewModelScope.launch {
            combine(query, searchBand, searchMyCountry) { q, b, m -> Triple(q, b, m) }
                .debounce(350)
                .collectLatest { (q, b, mine) -> runSearch(q.trim(), b, mine) }
        }
    }

    override fun onCleared() {
        noise.stop()
        MediaController.releaseFuture(controllerFuture)
        super.onCleared()
    }

    fun say(msg: String) { _messages.tryEmit(msg) }

    // ---------------- tuning ----------------

    private fun stationIn(d: List<StationEntity>, k: Int, p: BandPlan): StationEntity? =
        if (p.band == Band.WEB) d.getOrNull(k) else d.firstOrNull { abs(it.khz - k) * 2 <= p.stepKhz }

    private fun setKhz(b: Band, k: Int, persist: Boolean) {
        _khz.update { it + (b to k) }
        if (persist) viewModelScope.launch {
            c.settings.update { it.copy(lastBand = _band.value, lastKhz = _khz.value) }
        }
    }

    fun onDialMove(k: Int) {
        userTuning = true
        setKhz(_band.value, k, persist = false)
        val st = stationIn(dial.value, k, plan.value)
        if (settings.value.staticNoise && st == null) {
            noiseJob?.cancel()
            noise.start()
        } else noise.stop()
    }

    fun onDialSettle(k: Int) {
        val b = _band.value
        setKhz(b, k, persist = true)
        tuneJob?.cancel()
        tuneJob = viewModelScope.launch {
            delay(300)
            // Read the dial fresh: the band may have just changed.
            val list = c.repo.dialNow(b)
            val st = stationIn(list, k, BandPlans.plan(b, region.value, list.size))
            if (st != null) {
                noise.stop()
                val np = nowPlaying.value
                if (np.stationUuid != st.uuid || !np.isPlaying) play(st, list)
            } else {
                controller()?.pause()
                if (settings.value.staticNoise) {
                    noiseJob?.cancel()
                    noise.start()
                    noiseJob = viewModelScope.launch { delay(3000); noise.stop() }
                }
            }
            delay(800)
            userTuning = false
        }
    }

    fun selectBand(b: Band) {
        if (b == _band.value) return
        noise.stop()
        _band.value = b
        viewModelScope.launch { c.settings.update { it.copy(lastBand = b) } }
    }

    fun step(delta: Int) {
        val p = plan.value
        val k = khz.value
        val next = if (p.band == Band.WEB) (k + delta).coerceIn(0, p.maxKhz)
        else p.khzAt(p.stepOf(k).roundToInt() + delta)
        onDialSettle(next)
    }

    fun seek(direction: Int) {
        val list = dial.value.sortedBy { it.khz }
        if (list.isEmpty()) { say("No stations on this band yet. Tap Scan to find some."); return }
        val k = khz.value
        val next = if (direction > 0) list.firstOrNull { it.khz > k } ?: list.first()
        else list.lastOrNull { it.khz < k } ?: list.last()
        userTuning = true
        onDialSettle(next.khz)
    }

    fun jumpTo(b: Band, k: Int) {
        userTuning = true
        _band.value = b
        onDialSettle(k)
    }

    /** Jumps to an SW meter band, landing on its first station if there is one. */
    fun jumpToMeterBand(fromKhz: Int, toKhz: Int) {
        selectBand(Band.SW)
        viewModelScope.launch {
            val first = c.repo.dialNow(Band.SW).firstOrNull { it.khz in fromKhz..toKhz }
            jumpTo(Band.SW, first?.khz ?: fromKhz)
        }
    }

    // ---------------- playback ----------------

    fun play(st: StationEntity, context: List<StationEntity> = listOf(st)) {
        viewModelScope.launch {
            val list = context.ifEmpty { listOf(st) }.distinctBy { it.uuid }.let { l ->
                if (l.none { it.uuid == st.uuid }) l + st else l
            }
            c.repo.save(list)
            val idx = list.indexOfFirst { it.uuid == st.uuid }.coerceAtLeast(0)
            val ctrl = controller() ?: run { say("Player is starting, try again"); return@launch }
            ctrl.setMediaItems(list.map { MediaItem.Builder().setMediaId(it.uuid).build() }, idx, C.TIME_UNSET)
            ctrl.prepare()
            ctrl.play()
        }
    }

    fun playStation(st: StationEntity) {
        if (st.onDial) {
            userTuning = true
            _band.value = st.band
            setKhz(st.band, st.khz, persist = true)
            viewModelScope.launch { delay(1200); userTuning = false }
        }
        viewModelScope.launch { play(st, if (st.onDial) c.repo.dialNow(st.band) else listOf(st)) }
    }

    fun playPreset(p: PresetWithStation) {
        val st = p.station ?: return
        if (st.onDial) {
            userTuning = true
            _band.value = st.band
            setKhz(st.band, st.khz, persist = true)
            viewModelScope.launch { delay(1200); userTuning = false }
        }
        play(st, presets.value.mapNotNull { it.station })
    }

    fun togglePlay() {
        viewModelScope.launch {
            val ctrl = controller() ?: return@launch
            when {
                ctrl.isPlaying -> ctrl.pause()
                tuned.value != null && tuned.value?.uuid != nowPlaying.value.stationUuid -> play(tuned.value!!, dial.value)
                ctrl.mediaItemCount > 0 -> { ctrl.prepare(); ctrl.play() }
                else -> {
                    val last = settings.value.lastStationUuid
                    val st = if (last.isNotBlank()) c.repo.station(last) else null
                    if (st != null) play(st, listOf(st)) else say("Tune to a station first")
                }
            }
        }
    }

    /** Stops the stream completely (pause keeps it ready; stop also removes the notification). */
    fun stop() {
        tuneJob?.cancel()
        noise.stop()
        viewModelScope.launch {
            val ctrl = controller() ?: return@launch
            ctrl.sendCustomCommand(PlaybackService.STOP_COMMAND, android.os.Bundle.EMPTY)
        }
    }

    /** Stops playback, any recording and the sleep timer, ends the background service, then [onDone] closes the app. */
    fun exit(onDone: () -> Unit) {
        tuneJob?.cancel()
        noise.stop()
        c.sleepTimer.cancel()
        if (recording.value) Recorder.stopNow(ctx)
        viewModelScope.launch {
            runCatching {
                kotlinx.coroutines.withTimeoutOrNull(2000) {
                    controller()?.sendCustomCommand(PlaybackService.EXIT_COMMAND, android.os.Bundle.EMPTY)?.await()
                }
            }
            onDone()
        }
    }

    fun skip(direction: Int) {
        viewModelScope.launch {
            val ctrl = controller() ?: return@launch
            if (direction > 0) ctrl.seekToNextMediaItem() else ctrl.seekToPreviousMediaItem()
            ctrl.play()
        }
    }

    // ---------------- presets & folders ----------------

    private suspend fun currentStation(): StationEntity? {
        val uuid = nowPlaying.value.stationUuid
        return (if (uuid.isNotBlank()) c.repo.station(uuid) else null) ?: tuned.value
    }

    fun saveToSlot(index: Int) {
        viewModelScope.launch {
            val b = _band.value
            // Prefer the station under the needle; otherwise the one playing.
            val st = tuned.value ?: currentStation()
                ?: run { say("Tune to a station, then hold a slot to save it"); return@launch }
            c.repo.save(st)
            c.repo.setSlot(b, index, st.uuid)
            say("Saved ${st.name} to ${b.label} P${index + 1}")
        }
    }

    // ---- per-band preset settings ----

    fun slotsOf(b: Band) = c.repo.slots(b)

    fun setSlotCount(b: Band, n: Int) = viewModelScope.launch {
        val v = n.coerceIn(Settings.MIN_SLOTS, Settings.MAX_SLOTS)
        c.settings.update { it.copy(slotCounts = it.slotCounts + (b to v)) }
    }

    fun setSlotStation(b: Band, index: Int, st: StationEntity) = viewModelScope.launch {
        c.repo.save(st)
        c.repo.setSlot(b, index, st.uuid)
    }

    fun clearSlotAt(b: Band, index: Int) = viewModelScope.launch { c.repo.clearSlot(b, index) }

    fun moveSlot(b: Band, from: Int, to: Int) = viewModelScope.launch {
        if (to in 0 until settings.value.slotsFor(b)) c.repo.moveSlot(b, from, to)
    }

    /** Stations that can go into a band's slots: that band's dial, then recently played ones on it. */
    suspend fun candidatesFor(b: Band): List<StationEntity> {
        val dial = c.repo.dialNow(b)
        val recent = c.repo.recent().first().filter { it.band == b }
        return (dial + recent).distinctBy { it.uuid }
    }

    fun clearSlot(index: Int) = viewModelScope.launch {
        c.repo.clearSlot(_band.value, index)
        say("Cleared ${_band.value.label} P${index + 1}")
    }

    fun playSlot(p: PresetWithStation) {
        val st = p.station ?: return
        if (st.onDial && st.band == _band.value) {
            userTuning = true
            setKhz(st.band, st.khz, persist = true)
            viewModelScope.launch { delay(1200); userTuning = false }
        }
        play(st, slots.value.sortedBy { it.preset.position }.mapNotNull { it.station })
    }

    fun addToPresets(st: StationEntity? = null, folder: String? = null) {
        viewModelScope.launch {
            val s = st ?: currentStation() ?: return@launch
            c.repo.save(s)
            val f = folder ?: settings.value.activeFolder
            if (c.repo.addPreset(f, s.uuid)) say("Added ${s.name} to $f") else say("${s.name} is already in $f")
        }
    }

    fun setActiveFolder(f: String) = viewModelScope.launch { c.settings.update { it.copy(activeFolder = f) } }

    fun addFolder(name: String) {
        val n = name.trim()
        if (n.isBlank()) return
        viewModelScope.launch { c.settings.update { it.copy(folders = (it.folders + n).distinct(), activeFolder = n) } }
    }

    fun renameFolder(from: String, to: String) {
        val n = to.trim()
        if (n.isBlank() || n == from) return
        viewModelScope.launch {
            c.repo.renameFolder(from, n)
            c.settings.update { s ->
                s.copy(
                    folders = s.folders.map { if (it == from) n else it }.distinct(),
                    activeFolder = if (s.activeFolder == from) n else s.activeFolder,
                )
            }
        }
    }

    fun deleteFolder(name: String) {
        viewModelScope.launch {
            c.repo.deleteFolder(name)
            c.settings.update { s ->
                val left = (s.folders - name).ifEmpty { listOf(Settings.DEFAULT_FOLDER) }
                s.copy(folders = left, activeFolder = if (s.activeFolder == name) left.first() else s.activeFolder)
            }
        }
    }

    fun renamePreset(p: PresetEntity, name: String) = viewModelScope.launch { c.repo.renamePreset(p, name) }
    fun deletePreset(p: PresetEntity) = viewModelScope.launch { c.repo.deletePreset(p) }
    fun movePreset(p: PresetEntity, folder: String) = viewModelScope.launch { c.repo.movePreset(p, folder) }
    fun shiftPreset(p: PresetEntity, delta: Int) = viewModelScope.launch { c.repo.shiftPreset(p, delta) }

    fun setStationFrequency(uuid: String, b: Band, k: Int) = viewModelScope.launch {
        c.repo.setUserFrequency(uuid, b, k)
        say("Placed on the ${b.chipLabel} dial")
    }

    fun removeFromDial(uuid: String) = viewModelScope.launch { c.repo.removeFromDial(uuid) }

    // ---------------- scan ----------------

    fun locationPermissionUseful(): Boolean =
        settings.value.locationMode == com.subbu.pocketwave.data.LocationMode.GPS && !c.locator.hasPermission()

    fun startScan(b: Band = _band.value, firstRun: Boolean = false) {
        scanJob?.cancel()
        selectBand(b)
        scanJob = viewModelScope.launch {
            try {
                val s = settings.value
                c.scanner.scan(b, c.locator.current(s), s.dataSaver)
            } finally {
                withContext(NonCancellable) { afterScan(b, firstRun) }
            }
        }
    }

    fun stopScan() { scanJob?.cancel() }
    fun dismissScan() { if (!scan.value.running) c.scanner.reset() }

    private suspend fun afterScan(b: Band, firstRun: Boolean) {
        val found = c.scanner.state.value.found
        if (firstRun) c.settings.update { it.copy(firstRunDone = true) }
        if (found.isEmpty()) return
        val mode = if (firstRun) PresetMode.REPLACE else settings.value.presetMode
        // Best 10 by distance and popularity, then laid out in dial order across P1..P10.
        val count = settings.value.slotsFor(b)
        val best = found.sortedWith(compareBy<StationEntity>({ it.distanceKm ?: 9999.0 }, { -it.clicks }))
            .take(count).sortedBy { it.khz }
        when (mode) {
            PresetMode.REPLACE -> {
                // Only this band's slots change; the other bands keep theirs.
                c.repo.replaceSlots(b, best.map { it.uuid }, count)
                say("Stored ${best.size} stations in ${b.label} P1–P${best.size}")
            }
            PresetMode.APPEND -> {
                val n = c.repo.fillEmptySlots(b, best.map { it.uuid }, count)
                say(if (n == 0) "${b.label} slots are full. Hold a slot to replace it." else "Added $n stations to empty ${b.label} slots")
            }
            PresetMode.REVIEW -> Unit
        }
        if (firstRun || tuned.value == null) {
            val start = best.firstOrNull() ?: found.first()
            _band.value = b
            setKhz(b, start.khz, persist = true)
            if (firstRun) play(start, c.repo.dialNow(b))
        }
    }

    fun storeReviewed(uuids: List<String>) = viewModelScope.launch {
        val b = scan.value.band
        val count = settings.value.slotsFor(b)
        val n = c.repo.fillEmptySlots(b, uuids, count)
        say(if (n < uuids.size) "Stored $n in ${b.label} slots; ${uuids.size - n} did not fit ($count slots on ${b.label}, change in Settings)" else "Stored $n in ${b.label} slots")
        c.scanner.reset()
    }

    fun skipFirstRun() = viewModelScope.launch { c.settings.update { it.copy(firstRunDone = true) } }

    // ---------------- search ----------------

    fun rememberSearch(q: String) {
        val t = q.trim()
        if (t.isBlank()) return
        viewModelScope.launch {
            c.settings.update { it.copy(recentSearches = (listOf(t) + it.recentSearches.filter { s -> s != t }).take(8)) }
        }
    }

    fun clearSearches() = viewModelScope.launch { c.settings.update { it.copy(recentSearches = emptyList()) } }

    private suspend fun runSearch(q: String, bandFilter: Band?, mine: Boolean) {
        if (q.isBlank()) { _search.value = SearchUi(); return }
        val parsed = FrequencyParser.fromQuery(q)
        _search.value = SearchUi(query = q, parsed = parsed, loading = true)
        val country = if (mine) settings.value.countryCode.ifBlank { c.locator.deviceCountry() } else null
        var error: String? = null
        val remote = runCatching { c.repo.remoteByName(q, country, null) }
            .onFailure { error = "Could not reach the station directory. Showing saved stations only." }
            .getOrDefault(emptyList())
        if (parsed != null) {
            val p = BandPlans.plan(parsed.band, region.value)
            val half = p.stepKhz / 2
            val span = when (parsed.band) { Band.FM -> 1000; Band.MW, Band.LW -> 40; Band.SW -> 60; Band.WEB -> 0 }
            val local = c.repo.localNearFrequency(parsed.band, parsed.khz, span)
            val exactLocal = local.filter { abs(it.khz - parsed.khz) <= half }
            val exactRemote = remote.filter { it.band == parsed.band && abs(it.khz - parsed.khz) <= half }
            val exact = (exactLocal + exactRemote).distinctBy { it.uuid }
            val nearby = local.filter { s -> exact.none { it.uuid == s.uuid } }
            val others = remote.filter { s -> exact.none { it.uuid == s.uuid } }
            _search.value = SearchUi(q, parsed, exact, nearby, others.take(20), false, error)
        } else {
            val local = c.repo.localByName(q)
            val all = (local + remote).distinctBy { it.uuid }
                .filter { bandFilter == null || it.band == bandFilter }
            _search.value = SearchUi(query = q, byName = all.take(60), loading = false, error = error)
        }
    }

    // ---------------- sleep, record, alarm, eq ----------------

    fun startSleep(minutes: Int) {
        c.sleepTimer.start(minutes)
        say("Radio will fade out in $minutes min")
    }

    fun cancelSleep() = c.sleepTimer.cancel()

    fun toggleRecord() {
        viewModelScope.launch {
            if (recording.value) { Recorder.stopNow(ctx); say("Recording saved to Music/SubbuPocketWave"); return@launch }
            val st = currentStation() ?: run { say("Play a station first"); return@launch }
            Recorder.cannotRecord(st)?.let { say(it); return@launch }
            Recorder.startNow(ctx, st)
            say("Recording ${st.name}")
        }
    }

    fun scheduleRecording(st: StationEntity, startAt: Long, minutes: Int) {
        viewModelScope.launch {
            Recorder.cannotRecord(st)?.let { say(it); return@launch }
            c.repo.save(st)
            if (Recorder.schedule(ctx, st, startAt, minutes)) say("Recording scheduled")
            else { say("Allow \"Alarms & reminders\" for SubbuPocketWave so recordings can start on time"); _needExactAlarm.tryEmit(Unit) }
        }
    }

    fun cancelSchedule(item: ScheduleEntity) = viewModelScope.launch { Recorder.cancelSchedule(ctx, item) }

    fun deleteRecording(r: RecordingEntity) = viewModelScope.launch {
        runCatching { ctx.contentResolver.delete(Uri.parse(r.uri), null, null) }
        c.db.recordings().delete(r)
    }

    fun saveAlarm(a: AlarmSettings) {
        viewModelScope.launch {
            c.settings.update { it.copy(alarm = a) }
            val ok = AlarmScheduler.schedule(ctx, a)
            if (!ok) { say("Allow \"Alarms & reminders\" for SubbuPocketWave to use the alarm"); _needExactAlarm.tryEmit(Unit) }
            else if (a.enabled) {
                val mins = ((AlarmScheduler.nextTrigger(a) - System.currentTimeMillis()) / 60000).toInt()
                say("Alarm set for ${mins / 60} h ${mins % 60} min from now")
            }
        }
    }

    fun setEq(e: EqSettings) = viewModelScope.launch { c.settings.update { it.copy(eq = e) } }

    fun updateSettings(block: (Settings) -> Settings) = viewModelScope.launch { c.settings.update { block(it) } }

    // ---------------- backup ----------------

    fun exportTo(uri: Uri) = viewModelScope.launch {
        runCatching {
            val text = c.backup.export()
            withContext(kotlinx.coroutines.Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
            }
        }.onSuccess { say("Presets exported") }.onFailure { say("Export failed: ${it.message}") }
    }

    fun importFrom(uri: Uri) = viewModelScope.launch {
        runCatching {
            val text = withContext(kotlinx.coroutines.Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
            c.backup.import(text)
        }.onSuccess { say("Imported $it presets") }.onFailure { say("That file is not a SubbuPocketWave backup") }
    }

    suspend fun stationFor(uuid: String): StationEntity? = c.repo.station(uuid)

    fun clearSongs() = viewModelScope.launch { c.repo.clearSongs() }
}
