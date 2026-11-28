package com.subbu.pocketwave

import android.app.Application
import android.content.Context
import com.subbu.pocketwave.data.AppDatabase
import com.subbu.pocketwave.data.Backup
import com.subbu.pocketwave.data.BandScanner
import com.subbu.pocketwave.data.KnownFrequencies
import com.subbu.pocketwave.data.Locator
import com.subbu.pocketwave.data.RadioBrowserApi
import com.subbu.pocketwave.data.RadioRepository
import com.subbu.pocketwave.data.SettingsStore
import com.subbu.pocketwave.playback.AudioFx
import com.subbu.pocketwave.playback.Notifications
import com.subbu.pocketwave.playback.NowPlayingStore
import com.subbu.pocketwave.playback.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

const val USER_AGENT = "SubbuPocketWave/1.0 (Android)"

class PocketWaveApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.createChannels(this)
    }
}

/** Hand-made dependency container; small enough that a DI framework would only add build time. */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            chain.proceed(chain.request().newBuilder().header("User-Agent", USER_AGENT).build())
        }
        .build()

    val db: AppDatabase = AppDatabase.build(appContext)
    val settings = SettingsStore(appContext)
    val api = RadioBrowserApi(http)
    val repo = RadioRepository(api, db, KnownFrequencies(appContext))
    val locator = Locator(appContext)
    val scanner = BandScanner(api, repo, http)
    val backup = Backup(repo, settings)
    val nowPlaying = NowPlayingStore()
    val sleepTimer = SleepTimer(scope)
    val audioFx = AudioFx(settings, scope)
}

val Context.app: AppContainer get() = (applicationContext as PocketWaveApp).container
