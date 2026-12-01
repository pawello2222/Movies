package com.tersacore.movies.presentation

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.usecase.CheckListingFreshnessUseCase
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.LoadNextMoviePageUseCase
import com.tersacore.movies.domain.usecase.ObserveConnectivityUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.ObserveMovieListingUseCase
import com.tersacore.movies.domain.usecase.RefreshMovieListingUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.presentation.favorites.FavoritesStore
import com.tersacore.movies.presentation.moviedetails.MovieDetailsStore
import com.tersacore.movies.presentation.movielist.MovieListStore
import com.tersacore.movies.support.FakeMovieRemote
import com.tersacore.movies.support.RecordingErrorReporter
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.createTestDriver
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/**
 * Real data sources, repositories and use cases over an in-memory database and a fake network, all on the test
 * scheduler. [queued] uses a dispatcher that queues work like `Dispatchers.Main` does, to expose ordering bugs.
 */
internal class StoreTestHarness(scope: TestScope, queued: Boolean = false) {
    val dispatcher: TestDispatcher =
        if (queued) StandardTestDispatcher(scope.testScheduler) else UnconfinedTestDispatcher(scope.testScheduler)
    val clock = TestClock()
    val remote = FakeMovieRemote()
    val connectivity = PushConnectivityMonitor()
    val errors = RecordingErrorReporter()
    val database = MoviesDatabase(createTestDriver())
    val favoritesLocal = SqlDelightFavoritesLocalDataSource(database, dispatcher)
    val movies = OfflineFirstMovieRepository(
        remote = remote,
        local = SqlDelightMovieLocalDataSource(database, dispatcher),
        favorites = favoritesLocal,
        clock = clock,
    )
    val favorites = LocalFirstFavoritesRepository(favoritesLocal, clock, synchronizer = null)
    private val toggleFavorite = ToggleFavoriteUseCase(favorites)

    fun listStore(start: Boolean = true, initialCategory: MovieCategory = MovieCategory.NOW_PLAYING) = MovieListStore(
        observeListing = ObserveMovieListingUseCase(movies),
        checkFreshness = CheckListingFreshnessUseCase(clock, maxAgeMillis = MAX_AGE_MILLIS),
        refreshListing = RefreshMovieListingUseCase(movies),
        loadNextPage = LoadNextMoviePageUseCase(movies),
        observeFavoriteIds = ObserveFavoriteIdsUseCase(favorites),
        toggleFavorite = toggleFavorite,
        observeConnectivity = ObserveConnectivityUseCase(connectivity),
        clock = clock,
        errorReporter = errors,
        dispatcher = dispatcher,
        initialCategory = initialCategory,
    ).also { if (start) it.start() }

    fun detailsStore(movieId: Int) = MovieDetailsStore(
        movieId = movieId,
        getCachedMovie = GetCachedMovieUseCase(movies),
        getMovieDetails = GetMovieDetailsUseCase(movies),
        observeFavoriteIds = ObserveFavoriteIdsUseCase(favorites),
        toggleFavorite = toggleFavorite,
        observeConnectivity = ObserveConnectivityUseCase(connectivity),
        clock = clock,
        errorReporter = errors,
        dispatcher = dispatcher,
    ).also { it.start() }

    fun favoritesStore(observeFavorites: ObserveFavoritesUseCase = ObserveFavoritesUseCase(favorites)) = FavoritesStore(
        observeFavorites = observeFavorites,
        removeFavorite = RemoveFavoriteUseCase(favorites),
        clock = clock,
        errorReporter = errors,
        dispatcher = dispatcher,
    ).also { it.start() }

    companion object {
        const val MAX_AGE_MILLIS = 60_000L
    }
}
