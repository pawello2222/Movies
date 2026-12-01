package com.tersacore.movies

import app.cash.sqldelight.db.SqlDriver
import com.tersacore.movies.data.local.UserIdStore
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.remote.FailoverMovieDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.data.remote.UnconfiguredMovieDataSource
import com.tersacore.movies.data.remote.backend.BackendFavoritesDataSource
import com.tersacore.movies.data.remote.backend.BackendMovieDataSource
import com.tersacore.movies.data.remote.createHttpClient
import com.tersacore.movies.data.remote.tmdb.TmdbMovieDataSource
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.data.sync.FavoritesSyncer
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.AppConfig
import com.tersacore.movies.platform.Clock
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.presentation.AppStatusStore
import com.tersacore.movies.presentation.FavoritesStore
import com.tersacore.movies.presentation.MovieDetailsStore
import com.tersacore.movies.presentation.MovieListStore
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The composition root. Platforms build one graph at launch (see `createMoviesGraph` in iosMain), call [start] once,
 * and ask it for stores; stores are created per screen, started by their owner and closed when released.
 */
class MoviesGraph internal constructor(
    config: AppConfig,
    engineFactory: () -> HttpClientEngine,
    driver: SqlDriver,
    /** Fed by the platform's network monitor. */
    val connectivity: PushConnectivityMonitor,
    clock: Clock,
    private val mainDispatcher: CoroutineDispatcher,
    ioDispatcher: CoroutineDispatcher,
) {
    private val backendUrl = config.backendBaseUrl?.trim()?.takeIf { it.isNotEmpty() }
    private val tmdbToken = config.tmdbAccessToken?.trim()?.takeIf { it.isNotEmpty() }

    private val database = MoviesDatabase(driver)

    // Background work maps failures to typed errors; the handler only keeps an unexpected one from killing the app.
    private val appScope = CoroutineScope(SupervisorJob() + mainDispatcher + CoroutineExceptionHandler { _, _ -> })
    private val health = SourceHealthTracker(clock)

    private val backendClient = backendUrl?.let { createHttpClient(engineFactory()) }
    private val tmdbClient = tmdbToken?.let { createHttpClient(engineFactory()) }

    private val syncer: FavoritesSyncer? = if (backendClient != null && backendUrl != null) {
        FavoritesSyncer(
            remote = BackendFavoritesDataSource(backendClient, backendUrl),
            database = database,
            userIdStore = UserIdStore(database, ioDispatcher),
            connectivity = connectivity,
            health = health,
            clock = clock,
            ioDispatcher = ioDispatcher,
        )
    } else {
        null
    }

    private val remoteMovies: MovieRemoteDataSource = run {
        val tmdb = if (tmdbClient != null && tmdbToken != null) {
            TmdbMovieDataSource(tmdbClient, tmdbToken, config.language)
        } else {
            null
        }
        when {
            backendClient != null && backendUrl != null -> FailoverMovieDataSource(
                primary = BackendMovieDataSource(backendClient, backendUrl, config.language),
                fallback = tmdb,
                health = health,
                connectivity = connectivity,
                onBackendRecovered = { syncer?.requestSync() },
            )

            tmdb != null -> tmdb

            else -> UnconfiguredMovieDataSource
        }
    }

    private val movieRepository = OfflineFirstMovieRepository(remoteMovies, database, clock, ioDispatcher)
    private val favoritesRepository = LocalFirstFavoritesRepository(
        database = database,
        clock = clock,
        ioDispatcher = ioDispatcher,
        onLocalChange = { syncer?.requestSync() },
    )

    /** Starts background work (favorites sync). Idempotent. */
    fun start() {
        syncer?.start(appScope)
    }

    /** Stops background work and releases network clients. The graph is unusable afterwards. */
    fun close() {
        appScope.cancel()
        backendClient?.close()
        tmdbClient?.close()
    }

    fun movieListStore(initialCategory: MovieCategory = MovieCategory.NOW_PLAYING): MovieListStore =
        MovieListStore(movieRepository, favoritesRepository, mainDispatcher, initialCategory)

    fun movieDetailsStore(movieId: Int): MovieDetailsStore =
        MovieDetailsStore(movieId, movieRepository, favoritesRepository, mainDispatcher)

    fun favoritesStore(): FavoritesStore = FavoritesStore(favoritesRepository, mainDispatcher)

    fun appStatusStore(): AppStatusStore = AppStatusStore(
        connectivity = connectivity,
        isBackendHealthy = health.isBackendHealthy,
        hasBackend = backendUrl != null,
        onCheckAgain = {
            health.resetCooldown()
            syncer?.requestSync()
        },
        dispatcher = mainDispatcher,
    )

    internal companion object {
        fun create(
            config: AppConfig,
            engineFactory: () -> HttpClientEngine,
            driver: SqlDriver,
            mainDispatcher: CoroutineDispatcher,
            ioDispatcher: CoroutineDispatcher,
            clock: Clock = Clock.System,
            connectivity: PushConnectivityMonitor = PushConnectivityMonitor(),
        ): MoviesGraph = MoviesGraph(config, engineFactory, driver, connectivity, clock, mainDispatcher, ioDispatcher)
    }
}
