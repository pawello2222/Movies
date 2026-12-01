package com.tersacore.movies

import app.cash.sqldelight.db.SqlDriver
import com.tersacore.movies.data.local.InstallationIdLocalDataSource
import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.data.remote.FailoverMovieRemoteDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.UnconfiguredMovieRemoteDataSource
import com.tersacore.movies.data.remote.backend.BackendFavoritesRemoteDataSource
import com.tersacore.movies.data.remote.backend.BackendMovieRemoteDataSource
import com.tersacore.movies.data.remote.createHttpClient
import com.tersacore.movies.data.remote.tmdb.TmdbMovieRemoteDataSource
import com.tersacore.movies.data.repository.CircuitBreakerBackendStatusRepository
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.data.sync.FavoritesSynchronizer
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.LoadMovieListingUseCase
import com.tersacore.movies.domain.usecase.LoadMoviePageUseCase
import com.tersacore.movies.domain.usecase.ObserveAppHealthUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.domain.usecase.RetryBackendUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.platform.AppConfig
import com.tersacore.movies.platform.Clock
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.presentation.appstatus.AppStatusStore
import com.tersacore.movies.presentation.favorites.FavoritesStore
import com.tersacore.movies.presentation.moviedetails.MovieDetailsStore
import com.tersacore.movies.presentation.movielist.MovieListStore
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The shared composition root: wires data sources, repositories and use cases, and creates stores. Platforms build
 * one container at launch (see `createMoviesContainer` in iosMain), call [start] once, and ask it for stores; each
 * screen starts its store and closes it when released.
 */
class MoviesContainer internal constructor(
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

    // Background work maps failures to typed errors; the handler only keeps an unexpected one from killing the app.
    private val appScope = CoroutineScope(SupervisorJob() + mainDispatcher + CoroutineExceptionHandler { _, _ -> })

    // Data
    private val database = MoviesDatabase(driver)
    private val movieLocal = SqlDelightMovieLocalDataSource(database, ioDispatcher)
    private val favoritesLocal = SqlDelightFavoritesLocalDataSource(database, ioDispatcher)
    private val circuitBreaker = BackendCircuitBreaker(clock)
    private val backendClient = backendUrl?.let { createHttpClient(engineFactory()) }
    private val tmdbClient = tmdbToken?.let { createHttpClient(engineFactory()) }

    private val synchronizer: FavoritesSynchronizer? = if (backendClient != null && backendUrl != null) {
        FavoritesSynchronizer(
            remote = BackendFavoritesRemoteDataSource(backendClient, backendUrl),
            local = favoritesLocal,
            installationId = InstallationIdLocalDataSource(database, ioDispatcher),
            connectivity = connectivity,
            circuitBreaker = circuitBreaker,
            clock = clock,
        )
    } else {
        null
    }

    private val movieRemote: MovieRemoteDataSource = run {
        val tmdb = if (tmdbClient != null && tmdbToken != null) {
            TmdbMovieRemoteDataSource(tmdbClient, tmdbToken, config.language)
        } else {
            null
        }
        when {
            backendClient != null && backendUrl != null -> FailoverMovieRemoteDataSource(
                primary = BackendMovieRemoteDataSource(backendClient, backendUrl, config.language),
                fallback = tmdb,
                circuitBreaker = circuitBreaker,
                connectivity = connectivity,
                onBackendRecovered = { synchronizer?.requestSync() },
            )

            tmdb != null -> tmdb

            else -> UnconfiguredMovieRemoteDataSource
        }
    }

    private val movieRepository = OfflineFirstMovieRepository(movieRemote, movieLocal, favoritesLocal, clock)
    private val favoritesRepository = LocalFirstFavoritesRepository(
        local = favoritesLocal,
        clock = clock,
        onLocalChange = { synchronizer?.requestSync() },
    )
    private val backendStatusRepository = CircuitBreakerBackendStatusRepository(
        circuitBreaker = circuitBreaker,
        isConfigured = backendUrl != null,
        requestSync = { synchronizer?.requestSync() },
    )

    // Domain
    private val observeFavoriteIds = ObserveFavoriteIdsUseCase(favoritesRepository)
    private val toggleFavorite = ToggleFavoriteUseCase(favoritesRepository)

    /** Starts background work (favorites sync). Idempotent. */
    fun start() {
        synchronizer?.start(appScope)
    }

    /** Stops background work and releases network clients. The container is unusable afterwards. */
    fun close() {
        appScope.cancel()
        backendClient?.close()
        tmdbClient?.close()
    }

    // Presentation

    fun movieListStore(initialCategory: MovieCategory = MovieCategory.NOW_PLAYING): MovieListStore = MovieListStore(
        loadListing = LoadMovieListingUseCase(movieRepository),
        loadPage = LoadMoviePageUseCase(movieRepository),
        observeFavoriteIds = observeFavoriteIds,
        toggleFavorite = toggleFavorite,
        dispatcher = mainDispatcher,
        initialCategory = initialCategory,
    )

    fun movieDetailsStore(movieId: Int): MovieDetailsStore = MovieDetailsStore(
        movieId = movieId,
        getCachedMovie = GetCachedMovieUseCase(movieRepository),
        getMovieDetails = GetMovieDetailsUseCase(movieRepository),
        observeFavoriteIds = observeFavoriteIds,
        toggleFavorite = toggleFavorite,
        dispatcher = mainDispatcher,
    )

    fun favoritesStore(): FavoritesStore = FavoritesStore(
        observeFavorites = ObserveFavoritesUseCase(favoritesRepository),
        removeFavorite = RemoveFavoriteUseCase(favoritesRepository),
        dispatcher = mainDispatcher,
    )

    fun appStatusStore(): AppStatusStore = AppStatusStore(
        observeAppHealth = ObserveAppHealthUseCase(connectivity, backendStatusRepository),
        retryBackend = RetryBackendUseCase(backendStatusRepository),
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
        ): MoviesContainer =
            MoviesContainer(config, engineFactory, driver, connectivity, clock, mainDispatcher, ioDispatcher)
    }
}
