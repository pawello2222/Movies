package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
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
    fun nextPageIsIgnoredWhileRefreshing() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1)
        val store = h.listStore()
        advanceUntilIdle()

        store.dispatch(MovieListIntent.Refresh)
        store.dispatch(MovieListIntent.LoadNextPage)
        advanceUntilIdle()

        assertEquals(listOf(nowPlaying to 1, nowPlaying to 1), h.remote.pageRequests)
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
        store.close()
    }

    @Test
    fun refreshIsMarkedSynchronouslyUntilTheReloadFinished() = runTest {
        val h = StoreTestHarness(this, queued = true)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = h.listStore()
        advanceUntilIdle()
        h.remote.pages[nowPlaying to 1] = page(1, 1, 5)
        val gate = CompletableDeferred<Unit>()
        h.remote.gate = gate

        store.dispatch(MovieListIntent.Refresh)
        assertTrue(store.state.value.isReloading, "set before dispatch returns")
        runCurrent()
        assertTrue(store.state.value.isReloading, "still loading while the request is held")

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(store.state.value.isReloading)
        assertEquals(listOf(5), store.state.value.ids())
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
    fun everySourceFailingWithoutCacheShowsTheError() = runTest {
        val h = StoreTestHarness(this)
        h.remote.failure = DataError.Network

        val store = h.listStore()

        assertEquals(ListStatus.FirstPageFailed(DataError.Network), store.state.value.status)
        assertTrue(store.state.value.items.isEmpty())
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
        store.dispatch(MovieListIntent.Retry)

        assertEquals(listOf(1, 2), store.state.value.ids())
        store.close()
    }

    @Test
    fun servesStaleCacheWhenOffline() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1, 2)
        h.listStore().close()

        h.clock.advance(120_000)
        h.remote.failure = DataError.Network
        val store = h.listStore()

        val state = store.state.value
        assertEquals(listOf(1, 2), state.ids())
        assertTrue(state.isShowingCachedContent)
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
}
