package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory.NOW_PLAYING
import com.tersacore.movies.domain.model.MovieCategory.TOP_RATED
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MovieListReducerTest {
    private val reduce = MovieListReducer::reduce

    private fun items(vararg ids: Int) = ids.map { MovieListItem(movie(it), isFavorite = false, isUnreleased = false) }

    private fun listing(vararg ids: Int, loadedPage: Int = 1, totalPages: Int = 3) =
        MovieListMutation.ListingChanged(NOW_PLAYING, items(*ids), loadedPage, totalPages)

    private fun MovieListState.after(vararg mutations: MovieListMutation) = mutations.fold(this, reduce)

    private val loaded = MovieListState().after(
        MovieListMutation.RefreshStarted(NOW_PLAYING),
        listing(1, 2),
        MovieListMutation.RefreshSucceeded(NOW_PLAYING),
    )

    @Test
    fun theCacheDrivesItemsAndPaging() {
        assertEquals(listOf(1, 2), loaded.items.map { it.movie.id })
        assertEquals(ListStatus.Idle, loaded.status)
        assertTrue(loaded.hasMorePages)
    }

    @Test
    fun resultsForAnotherCategoryAreDropped() {
        val switched = reduce(loaded, MovieListMutation.CategorySelected(TOP_RATED))

        val stale = switched.after(listing(9), MovieListMutation.NextPageFailed(NOW_PLAYING, DataError.Network))

        assertEquals(switched, stale)
    }

    @Test
    fun switchingCategoryStartsOverButRemembersConnectivity() {
        val offline = loaded.after(MovieListMutation.ConnectivityChanged(isOnline = false))

        val switched = reduce(offline, MovieListMutation.CategorySelected(TOP_RATED))

        assertEquals(MovieListState(category = TOP_RATED, isOffline = true), switched)
    }

    @Test
    fun startingARefreshShowsLoadingOrRefreshing() {
        assertEquals(
            ListStatus.LoadingFirstPage,
            reduce(MovieListState(status = ListStatus.Idle), MovieListMutation.RefreshStarted(NOW_PLAYING)).status,
        )
        assertEquals(ListStatus.Refreshing, reduce(loaded, MovieListMutation.RefreshStarted(NOW_PLAYING)).status)
    }

    @Test
    fun cachedItemsArrivingDuringTheFirstLoadTurnItIntoARefresh() {
        val state = MovieListState().after(MovieListMutation.RefreshStarted(NOW_PLAYING), listing(1))

        assertEquals(ListStatus.Refreshing, state.status)
        assertTrue(state.isReloading)
    }

    @Test
    fun firstPageFailureWithoutItemsIsAnError() {
        val state = reduce(MovieListState(), MovieListMutation.RefreshFailed(NOW_PLAYING, DataError.Network))

        assertEquals(ListStatus.FirstPageFailed(DataError.Network), state.status)
    }

    @Test
    fun refreshFailureWithCachedItemsKeepsThemAndTheReason() {
        val state = loaded.after(
            MovieListMutation.RefreshStarted(NOW_PLAYING),
            MovieListMutation.RefreshFailed(NOW_PLAYING, DataError.Timeout),
        )

        assertEquals(ListStatus.Idle, state.status)
        assertEquals(DataError.Timeout, state.refreshError)
        assertTrue(state.isShowingCachedContent)
        assertEquals(listOf(1, 2), state.items.map { it.movie.id })
    }

    @Test
    fun aSuccessfulRefreshClearsTheReason() {
        val recovered = loaded.after(
            MovieListMutation.RefreshFailed(NOW_PLAYING, DataError.Timeout),
            MovieListMutation.RefreshSucceeded(NOW_PLAYING),
        )

        assertNull(recovered.refreshError)
    }

    @Test
    fun aRefreshFoundFreshDoesNotHideAFailedPage() {
        val failedPage = loaded.after(MovieListMutation.NextPageFailed(NOW_PLAYING, DataError.Network))

        val state = reduce(failedPage, MovieListMutation.RefreshSucceeded(NOW_PLAYING))

        assertEquals(ListStatus.NextPageFailed(DataError.Network), state.status)
    }

    @Test
    fun pagingStatusesFollowTheNextPageLoad() {
        val loading = reduce(loaded, MovieListMutation.NextPageStarted(NOW_PLAYING))
        assertEquals(ListStatus.LoadingNextPage, loading.status)

        val done = loading.after(listing(1, 2, 3, loadedPage = 2), MovieListMutation.NextPageFinished(NOW_PLAYING))

        assertEquals(ListStatus.Idle, done.status)
        assertEquals(2, done.loadedPage)
    }

    @Test
    fun anUnreadableCacheIsAnErrorOnlyWithoutItems() {
        assertEquals(
            ListStatus.FirstPageFailed(DataError.Storage),
            reduce(MovieListState(), MovieListMutation.ListingFailed(NOW_PLAYING, DataError.Storage)).status,
        )
        assertEquals(loaded, reduce(loaded, MovieListMutation.ListingFailed(NOW_PLAYING, DataError.Storage)))
    }

    @Test
    fun emptyOnlyAfterASuccessfulEmptyLoad() {
        assertFalse(MovieListState().isEmpty, "still loading")
        val empty = MovieListState().after(
            MovieListMutation.ListingChanged(NOW_PLAYING, emptyList(), loadedPage = 1, totalPages = 1),
            MovieListMutation.RefreshSucceeded(NOW_PLAYING),
        )
        assertTrue(empty.isEmpty)
    }
}
