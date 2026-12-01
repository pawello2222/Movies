package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.movie
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class MovieListStoreTest {
    private val nowPlaying = MovieCategory.NOW_PLAYING
    private val topRated = MovieCategory.TOP_RATED

    private fun MovieListState.ids() = items.map { it.movie.id }

    @Test
    fun doesNothingUntilStarted() = runTest {
        val h = StoreTestHarness(this)

        val store = h.listStore(start = false)

        assertTrue(h.remote.pageRequests.isEmpty())
        store.close()
    }

    @Test
    fun loadsFirstPageAndPagesThroughToTheEnd() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 2, 1, 2)
        h.remote.pages[nowPlaying to 2] = page(2, 2, 3)
        val store = h.listStore()

        assertEquals(listOf(1, 2), store.state.value.ids())
        store.dispatch(MovieListIntent.LoadNextPage)
        store.dispatch(MovieListIntent.LoadNextPage)

        assertEquals(listOf(1, 2, 3), store.state.value.ids())
        assertEquals(ListStatus.Idle, store.state.value.status)
        assertFalse(store.state.value.hasMorePages)
        assertEquals(listOf(nowPlaying to 1, nowPlaying to 2), h.remote.pageRequests, "no request past the last page")
        store.close()
    }

    @Test
    fun nextPageIntentsInTheSameFrameLoadThePageOnce() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 2)
        val store = h.listStore()
        advanceUntilIdle()

        repeat(3) { store.dispatch(MovieListIntent.LoadNextPage) }
        advanceUntilIdle()

        assertEquals(listOf(nowPlaying to 1, nowPlaying to 2), h.remote.pageRequests)
        assertEquals(listOf(1, 2), store.state.value.ids())
        store.close()
    }

    @Test
    fun nextPageRequestedDuringARefreshRunsOnceTheRefreshIsDone() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 2)
        val store = h.listStore()
        advanceUntilIdle()

        store.dispatch(MovieListIntent.Refresh)
        store.dispatch(MovieListIntent.LoadNextPage)
        advanceUntilIdle()

        assertEquals(listOf(nowPlaying to 1, nowPlaying to 1, nowPlaying to 2), h.remote.pageRequests)
        assertEquals(listOf(1, 2), store.state.value.ids(), "the list doesn't stall at its end")
        assertEquals(ListStatus.Idle, store.state.value.status)
        store.close()
    }

    @Test
    fun aPageThatArrivesAfterACategorySwitchIsDropped() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 2)
        h.remote.pages[topRated to 1] = page(1, 3, 9)
        val store = h.listStore()
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        h.remote.gate = gate
        store.dispatch(MovieListIntent.LoadNextPage)
        runCurrent()
        store.dispatch(MovieListIntent.SelectCategory(topRated))
        h.remote.gate = null
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(topRated, store.state.value.category)
        assertEquals(listOf(9), store.state.value.ids())
        assertEquals(1, store.state.value.loadedPage)
        assertEquals(ListStatus.Idle, store.state.value.status)
        store.close()
    }

    @Test
    fun rapidCategorySwitchesEndOnTheLastCategory() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        h.remote.pages[topRated to 1] = page(1, 1, 9)
        h.remote.pages[MovieCategory.UPCOMING to 1] = page(1, 1, 5)
        val store = h.listStore()

        store.dispatch(MovieListIntent.SelectCategory(topRated))
        store.dispatch(MovieListIntent.SelectCategory(MovieCategory.UPCOMING))
        store.dispatch(MovieListIntent.SelectCategory(nowPlaying))
        store.dispatch(MovieListIntent.SelectCategory(topRated))
        advanceUntilIdle()

        assertEquals(topRated, store.state.value.category)
        assertEquals(listOf(9), store.state.value.ids())
        assertEquals(ListStatus.Idle, store.state.value.status)
        store.close()
    }

    @Test
    fun refreshIsMarkedSynchronouslyUntilTheCacheShowsTheResult() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = h.listStore()
        advanceUntilIdle()
        h.remote.pages[nowPlaying to 1] = page(1, 1, 5)
        val gate = CompletableDeferred<Unit>()
        h.remote.gate = gate
        h.clock.advance(1)

        store.dispatch(MovieListIntent.Refresh)
        assertTrue(store.state.value.isReloading, "set before dispatch returns")
        runCurrent()
        assertTrue(store.state.value.isReloading, "still loading while the request is held")

        gate.complete(Unit)
        val firstNotReloading = store.state.first { !it.isReloading }

        assertEquals(listOf(5), firstNotReloading.ids(), "never done before the new items are shown")
        store.close()
    }

    @Test
    fun aStaleListRefreshedInTheBackgroundKeepsItsLengthUntilSwapped() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1, 2)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 3)
        val store = h.listStore()
        advanceUntilIdle()
        store.dispatch(MovieListIntent.LoadNextPage)
        advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), store.state.value.ids())

        h.clock.advance(StoreTestHarness.MAX_AGE_MILLIS)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 10, 11)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 12)
        val gate = CompletableDeferred<Unit>()
        h.remote.gate = gate
        store.dispatch(MovieListIntent.AppBecameActive)
        runCurrent()

        assertEquals(ListStatus.Refreshing, store.state.value.status)
        assertEquals(listOf(1, 2, 3), store.state.value.ids(), "nothing is truncated while the refresh runs")

        h.remote.gate = null
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(10, 11, 12), store.state.value.ids(), "both loaded pages were swapped at once")
        assertEquals(2, store.state.value.loadedPage)
        assertEquals(ListStatus.Idle, store.state.value.status)
        store.close()
    }

    @Test
    fun pullToRefreshStartsOverFromThePageOne() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 2)
        val store = h.listStore()
        store.dispatch(MovieListIntent.LoadNextPage)

        store.dispatch(MovieListIntent.Refresh)

        assertEquals(listOf(1), store.state.value.ids())
        assertEquals(1, store.state.value.loadedPage)
        store.close()
    }

    @Test
    fun refreshDuringPagingSupersedesThePage() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        h.remote.pages[nowPlaying to 2] = page(2, 3, 2)
        val store = h.listStore()
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        h.remote.gate = gate
        store.dispatch(MovieListIntent.LoadNextPage)
        runCurrent()
        h.remote.gate = null
        h.remote.pages[nowPlaying to 1] = page(1, 3, 7)
        store.dispatch(MovieListIntent.Refresh)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf(7), store.state.value.ids())
        assertEquals(1, store.state.value.loadedPage, "the cancelled page never reached the cache")
        assertEquals(ListStatus.Idle, store.state.value.status)
        store.close()
    }

    @Test
    fun returningToTheAppRefreshesOnlyAStaleList() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = h.listStore()

        store.dispatch(MovieListIntent.AppBecameActive)
        assertEquals(1, h.remote.pageRequests.size, "fresh: no request")

        h.clock.advance(StoreTestHarness.MAX_AGE_MILLIS)
        store.dispatch(MovieListIntent.AppBecameActive)
        assertEquals(2, h.remote.pageRequests.size)
        store.close()
    }

    @Test
    fun showsErrorThenRecoversOnRetry() = runTest {
        val h = StoreTestHarness(this)
        h.remote.failure = DataError.Timeout
        val store = h.listStore()
        assertEquals(ListStatus.FirstPageFailed(DataError.Timeout), store.state.value.status)

        h.remote.failure = null
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        store.dispatch(MovieListIntent.Retry)

        assertEquals(ListStatus.Idle, store.state.value.status)
        assertEquals(listOf(1), store.state.value.ids())
        store.close()
    }

    @Test
    fun recoversByItselfWhenTheConnectionReturns() = runTest {
        val h = StoreTestHarness(this)
        h.connectivity.update(isOnline = false)
        h.remote.failure = DataError.Network
        val store = h.listStore()
        assertEquals(ListStatus.FirstPageFailed(DataError.Network), store.state.value.status)
        assertTrue(store.state.value.isOffline, "the screen can explain the failure")

        h.remote.failure = null
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        h.connectivity.update(isOnline = true)

        assertFalse(store.state.value.isOffline)
        assertEquals(ListStatus.Idle, store.state.value.status)
        assertEquals(listOf(1), store.state.value.ids())
        store.close()
    }

    @Test
    fun aFailedNextPageIsRetriedWhenTheConnectionReturns() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 2, 1)
        val store = h.listStore()
        h.connectivity.update(isOnline = false)
        h.remote.failure = DataError.Network
        store.dispatch(MovieListIntent.LoadNextPage)
        assertIs<ListStatus.NextPageFailed>(store.state.value.status)

        h.remote.failure = null
        h.remote.pages[nowPlaying to 2] = page(2, 2, 2)
        h.connectivity.update(isOnline = true)

        assertEquals(listOf(1, 2), store.state.value.ids())
        store.close()
    }

    @Test
    fun everySourceFailingWithoutCacheShowsTheError() = runTest {
        val h = StoreTestHarness(this)
        h.remote.failure = DataError.Network

        val store = h.listStore()

        assertEquals(ListStatus.FirstPageFailed(DataError.Network), store.state.value.status)
        assertTrue(store.state.value.items.isEmpty())
        store.close()
    }

    @Test
    fun anUnexpectedExceptionBecomesAnErrorInsteadOfAStuckSkeleton() = runTest {
        val h = StoreTestHarness(this)
        h.remote.unexpectedFailure = IllegalStateException("boom")

        val store = h.listStore()

        assertEquals(ListStatus.FirstPageFailed(DataError.Unknown("boom")), store.state.value.status)
        assertEquals(listOf<Pair<String, DataError>>("movies.refresh" to DataError.Unknown("boom")), h.errors.reports)
        store.close()
    }

    @Test
    fun nextPageFailureIsInlineAndRetryable() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 2, 1)
        val store = h.listStore()

        h.remote.failure = DataError.Network
        store.dispatch(MovieListIntent.LoadNextPage)
        assertEquals(ListStatus.NextPageFailed(DataError.Network), store.state.value.status)
        assertEquals(listOf(1), store.state.value.ids(), "loaded items stay")

        h.remote.failure = null
        h.remote.pages[nowPlaying to 2] = page(2, 2, 2)
        store.dispatch(MovieListIntent.LoadNextPage)
        assertIs<ListStatus.NextPageFailed>(store.state.value.status, "scrolling alone doesn't retry")
        store.dispatch(MovieListIntent.Retry)

        assertEquals(listOf(1, 2), store.state.value.ids())
        store.close()
    }

    @Test
    fun servesStaleCacheWithTheReasonWhenTheRefreshFails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1, 2)
        h.listStore().close()

        h.clock.advance(StoreTestHarness.MAX_AGE_MILLIS)
        h.remote.failure = DataError.Network
        val store = h.listStore()

        val state = store.state.value
        assertEquals(listOf(1, 2), state.ids())
        assertTrue(state.isShowingCachedContent)
        assertEquals(DataError.Network, state.refreshError)
        assertEquals(ListStatus.Idle, state.status)
        store.close()
    }

    @Test
    fun freshCacheSkipsTheNetwork() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        h.listStore().close()
        h.remote.pageRequests.clear()

        val store = h.listStore()

        assertEquals(listOf(1), store.state.value.ids())
        assertEquals(ListStatus.Idle, store.state.value.status)
        assertTrue(h.remote.pageRequests.isEmpty())
        store.close()
    }

    @Test
    fun refreshForcesTheNetworkEvenWhenFresh() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = h.listStore()
        h.remote.pages[nowPlaying to 1] = page(1, 1, 5)

        store.dispatch(MovieListIntent.Refresh)

        assertEquals(listOf(5), store.state.value.ids())
        store.close()
    }

    @Test
    fun anEmptyCategoryIsShownAsEmpty() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 0)

        val store = h.listStore()

        assertTrue(store.state.value.isEmpty)
        store.close()
    }

    @Test
    fun switchingCategoryLoadsThatCategory() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        h.remote.pages[topRated to 1] = page(1, 1, 9)
        val store = h.listStore()

        store.dispatch(MovieListIntent.SelectCategory(topRated))

        assertEquals(topRated, store.state.value.category)
        assertEquals(listOf(9), store.state.value.ids())
        store.close()
    }

    @Test
    fun marksUnreleasedMoviesByTheInjectedClock() = runTest {
        val h = StoreTestHarness(this)
        h.clock.today = ReleaseDate(2026, 1, 2)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 2, 3)
        val store = h.listStore()
        assertEquals(listOf(false, true), store.state.value.items.map { it.isUnreleased })

        h.clock.today = ReleaseDate(2026, 1, 3)
        store.dispatch(MovieListIntent.AppBecameActive)

        assertEquals(listOf(false, false), store.state.value.items.map { it.isUnreleased }, "re-evaluated on return")
        store.close()
    }

    @Test
    fun togglingAFavoriteUpdatesItems() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1, 2)
        val store = h.listStore()

        store.dispatch(MovieListIntent.ToggleFavorite(2))
        assertEquals(listOf(false, true), store.state.value.items.map { it.isFavorite })

        store.dispatch(MovieListIntent.ToggleFavorite(2))
        assertEquals(listOf(false, false), store.state.value.items.map { it.isFavorite })
        store.close()
    }

    @Test
    fun aFavoriteToggledRightBeforeCloseIsStillSaved() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = h.listStore()
        advanceUntilIdle()

        store.dispatch(MovieListIntent.ToggleFavorite(1))
        store.close()
        advanceUntilIdle()

        val reopened = h.listStore()
        advanceUntilIdle()
        assertEquals(listOf(true), reopened.state.value.items.map { it.isFavorite })
        reopened.close()
    }

    @Test
    fun movieWithoutVotesHasNoRating() {
        assertFalse(movie(1).copy(voteCount = 0).hasRating)
        assertTrue(movie(1).hasRating)
    }
}
