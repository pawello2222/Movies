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
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.service.Clock
import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.domain.usecase.CheckListingFreshnessUseCase
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.LoadNextMoviePageUseCase
import com.tersacore.movies.domain.usecase.ObserveAppHealthUseCase
import com.tersacore.movies.domain.usecase.ObserveConnectivityUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.ObserveMovieListingUseCase
import com.tersacore.movies.domain.usecase.RefreshMovieListingUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.domain.usecase.RetryBackendUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.platform.AppConfig
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.platform.SystemClock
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
    private val clock: Clock,
    /** The host's logger for failures handled without UI (write and sync failures, unexpected exceptions). */
    private val errorReporter: ErrorReporter,
    private val mainDispatcher: CoroutineDispatcher,
    ioDispatcher: CoroutineDispatcher,
) {
    private val backendUrl = config.backendBaseUrl?.trim()?.takeIf { it.isNotEmpty() }
    private val tmdbToken = config.tmdbAccessToken?.trim()?.takeIf { it.isNotEmpty() }

    // Background work maps failures to typed errors; the handler only keeps an unexpected one from killing the app,
    // and reports it.
    private val appScope = CoroutineScope(
        SupervisorJob() + mainDispatcher + CoroutineExceptionHandler { _, throwable ->
            errorReporter.report("app.uncaught", DataError.Unknown(throwable.message), throwable)
        },
    )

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
            catalog = movieLocal,
            installationId = InstallationIdLocalDataSource(database, ioDispatcher),
            connectivity = connectivity,
            circuitBreaker = circuitBreaker,
            clock = clock,
            errorReporter = errorReporter,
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
                onBackendRecovered = { synchronizer?.onBackendRecovered() },
            )

            tmdb != null -> tmdb

            else -> UnconfiguredMovieRemoteDataSource
        }
    }

    private val movieRepository = OfflineFirstMovieRepository(movieRemote, movieLocal, favoritesLocal, clock)
    private val favoritesRepository = LocalFirstFavoritesRepository(favoritesLocal, clock, synchronizer)
    private val backendStatusRepository = CircuitBreakerBackendStatusRepository(
        circuitBreaker = circuitBreaker,
        isConfigured = backendUrl != null,
    )

    // Domain (shared, so that every screen's favorite toggles run one at a time)
    private val observeFavoriteIds = ObserveFavoriteIdsUseCase(favoritesRepository)
    private val toggleFavorite = ToggleFavoriteUseCase(favoritesRepository)
    private val observeConnectivity = ObserveConnectivityUseCase(connectivity)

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
        observeListing = ObserveMovieListingUseCase(movieRepository),
        checkFreshness = CheckListingFreshnessUseCase(clock),
        refreshListing = RefreshMovieListingUseCase(movieRepository),
        loadNextPage = LoadNextMoviePageUseCase(movieRepository),
        observeFavoriteIds = observeFavoriteIds,
        toggleFavorite = toggleFavorite,
        observeConnectivity = observeConnectivity,
        clock = clock,
        errorReporter = errorReporter,
        dispatcher = mainDispatcher,
        initialCategory = initialCategory,
    )

    fun movieDetailsStore(movieId: Int): MovieDetailsStore = MovieDetailsStore(
        movieId = movieId,
        getCachedMovie = GetCachedMovieUseCase(movieRepository),
        getMovieDetails = GetMovieDetailsUseCase(movieRepository),
        observeFavoriteIds = observeFavoriteIds,
        toggleFavorite = toggleFavorite,
        observeConnectivity = observeConnectivity,
        clock = clock,
        errorReporter = errorReporter,
        dispatcher = mainDispatcher,
    )

    fun favoritesStore(): FavoritesStore = FavoritesStore(
        observeFavorites = ObserveFavoritesUseCase(favoritesRepository),
        removeFavorite = RemoveFavoriteUseCase(favoritesRepository),
        clock = clock,
        errorReporter = errorReporter,
        dispatcher = mainDispatcher,
    )

    fun appStatusStore(): AppStatusStore = AppStatusStore(
        observeAppHealth = ObserveAppHealthUseCase(connectivity, backendStatusRepository),
        retryBackend = RetryBackendUseCase(backendStatusRepository, favoritesRepository),
        errorReporter = errorReporter,
        dispatcher = mainDispatcher,
    )

    internal companion object {
        fun create(
            config: AppConfig,
            engineFactory: () -> HttpClientEngine,
            driver: SqlDriver,
            errorReporter: ErrorReporter,
            mainDispatcher: CoroutineDispatcher,
            ioDispatcher: CoroutineDispatcher,
            clock: Clock = SystemClock,
            connectivity: PushConnectivityMonitor = PushConnectivityMonitor(),
        ): MoviesContainer = MoviesContainer(
            config = config,
            engineFactory = engineFactory,
            driver = driver,
            connectivity = connectivity,
            clock = clock,
            errorReporter = errorReporter,
            mainDispatcher = mainDispatcher,
            ioDispatcher = ioDispatcher,
        )
    }
}
