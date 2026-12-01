package com.tersacore.movies.presentation

import com.tersacore.movies.data.local.SqlDelightFavoritesLocalDataSource
import com.tersacore.movies.data.local.SqlDelightMovieLocalDataSource
import com.tersacore.movies.data.local.db.MoviesDatabase
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.data.repository.OfflineFirstMovieRepository
import com.tersacore.movies.domain.usecase.GetCachedMovieUseCase
import com.tersacore.movies.domain.usecase.GetMovieDetailsUseCase
import com.tersacore.movies.domain.usecase.LoadMovieListingUseCase
import com.tersacore.movies.domain.usecase.LoadMoviePageUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoriteIdsUseCase
import com.tersacore.movies.domain.usecase.ObserveFavoritesUseCase
import com.tersacore.movies.domain.usecase.RemoveFavoriteUseCase
import com.tersacore.movies.domain.usecase.ToggleFavoriteUseCase
import com.tersacore.movies.presentation.favorites.FavoritesStore
import com.tersacore.movies.presentation.moviedetails.MovieDetailsStore
import com.tersacore.movies.presentation.movielist.MovieListStore
import com.tersacore.movies.support.FakeMovieRemote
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
    private val database = MoviesDatabase(createTestDriver())
    private val favoritesLocal = SqlDelightFavoritesLocalDataSource(database, dispatcher)
    val movies = OfflineFirstMovieRepository(
        remote = remote,
        local = SqlDelightMovieLocalDataSource(database, dispatcher),
        favorites = favoritesLocal,
        clock = clock,
        freshnessMillis = 60_000,
    )
    val favorites = LocalFirstFavoritesRepository(favoritesLocal, clock, onLocalChange = {})

    fun listStore(start: Boolean = true) = MovieListStore(
        loadListing = LoadMovieListingUseCase(movies),
        loadPage = LoadMoviePageUseCase(movies),
        observeFavoriteIds = ObserveFavoriteIdsUseCase(favorites),
        toggleFavorite = ToggleFavoriteUseCase(favorites),
        dispatcher = dispatcher,
    ).also { if (start) it.start() }

    fun detailsStore(movieId: Int) = MovieDetailsStore(
        movieId = movieId,
        getCachedMovie = GetCachedMovieUseCase(movies),
        getMovieDetails = GetMovieDetailsUseCase(movies),
        observeFavoriteIds = ObserveFavoriteIdsUseCase(favorites),
        toggleFavorite = ToggleFavoriteUseCase(favorites),
        dispatcher = dispatcher,
    ).also { it.start() }

    fun favoritesStore() = FavoritesStore(
        observeFavorites = ObserveFavoritesUseCase(favorites),
        removeFavorite = RemoveFavoriteUseCase(favorites),
        dispatcher = dispatcher,
    ).also { it.start() }
}
