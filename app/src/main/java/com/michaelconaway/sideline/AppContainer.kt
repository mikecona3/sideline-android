package com.michaelconaway.sideline

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.michaelconaway.sideline.data.Prefetcher
import com.michaelconaway.sideline.data.ScoreboardCache
import com.michaelconaway.sideline.data.SportsRepository
import com.michaelconaway.sideline.data.prefs.SettingsRepository
import com.michaelconaway.sideline.data.prefs.WatchlistRepository
import com.michaelconaway.sideline.data.prefs.sidelineDataStore
import com.michaelconaway.sideline.debugtools.DebugTools
import com.michaelconaway.sideline.ui.effects.PlayCommentator
import com.michaelconaway.sideline.ui.effects.ReadAloud
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/** Manual dependency container: one instance of each repository for the whole app. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val http: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    // Debug builds add made-up live games to every league (DebugTools lives in src/debug; src/release returns null).
    val sports = SportsRepository(http = http, simulator = DebugTools.liveSimulator())
    val scoreboardCache = ScoreboardCache(dir = context.cacheDir)
    val settings = SettingsRepository(store = context.sidelineDataStore, scope = appScope)
    val watchlist = WatchlistRepository(store = context.sidelineDataStore, scope = appScope)
    val prefetcher = Prefetcher(sports = sports, cache = scoreboardCache, scope = appScope)

    /** Gemini Nano commentary for Listen to the Game (falls back to reading the play text on phones without it). */
    val commentator = PlayCommentator(scope = appScope)

    /** The live games picked with the Read Aloud button, and the one voice that reads their plays. */
    val readAloud = ReadAloud(context = context.applicationContext, settings = settings, commentator = commentator, scope = appScope)
}

class SidelineApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(context = this)
    }

    /** Helmets and logos are cached on disk so the rows don't pop in one by one. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
        .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("images")).maxSizeBytes(64L * 1024 * 1024).build() }
        .crossfade(true)
        .build()
}

val Context.appContainer: AppContainer get() = (applicationContext as SidelineApp).container
