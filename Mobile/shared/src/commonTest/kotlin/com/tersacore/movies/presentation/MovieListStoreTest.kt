package com.tersacore.movies.presentation

import app.cash.turbine.test
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.support.page
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MovieListStoreTest {
    private val nowPlaying = MovieCategory.NOW_PLAYING

    @Test
    fun loadsFirstPageAndPagesThroughToTheEnd() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 2, 1, 2)
        h.remote.pages[nowPlaying to 2] = page(2, 2, 3)
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        assertEquals(listOf(1, 2), store.state.value.items.map { it.movie.id })
        store.dispatch(MovieListIntent.LoadNextPage)
        store.dispatch(MovieListIntent.LoadNextPage)

        assertEquals(listOf(1, 2, 3), store.state.value.items.map { it.movie.id })
        assertFalse(store.state.value.hasMorePages)
        assertEquals(listOf(nowPlaying to 1, nowPlaying to 2), h.remote.pageRequests, "no request past the last page")
        store.close()
    }

    @Test
    fun showsErrorThenRecoversOnRetry() = runTest {
        val h = StoreTestHarness(this)
        h.remote.failure = DataError.Timeout
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)
        assertEquals(ListStatus.FirstPageFailed(DataError.Timeout), store.state.value.status)

        h.remote.failure = null
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        store.dispatch(MovieListIntent.Retry)

        assertEquals(ListStatus.Idle, store.state.value.status)
        assertEquals(listOf(1), store.state.value.items.map { it.movie.id })
        store.close()
    }

    @Test
    fun nextPageFailureIsInlineAndRetryable() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 2, 1)
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        h.remote.failure = DataError.Network
        store.dispatch(MovieListIntent.LoadNextPage)
        assertEquals(ListStatus.NextPageFailed(DataError.Network), store.state.value.status)
        assertEquals(listOf(1), store.state.value.items.map { it.movie.id }, "loaded items stay")

        h.remote.failure = null
        h.remote.pages[nowPlaying to 2] = page(2, 2, 2)
        store.dispatch(MovieListIntent.Retry)

        assertEquals(listOf(1, 2), store.state.value.items.map { it.movie.id })
        store.close()
    }

    @Test
    fun servesStaleCacheWhenOffline() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 3, 1, 2)
        MovieListStore(h.movies, h.favorites, h.dispatcher).close()

        h.clock.advance(120_000)
        h.remote.failure = DataError.Network
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        val state = store.state.value
        assertEquals(listOf(1, 2), state.items.map { it.movie.id })
        assertTrue(state.isShowingCachedContent)
        assertEquals(ListStatus.Idle, state.status)
        store.close()
    }

    @Test
    fun freshCacheSkipsTheNetwork() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        MovieListStore(h.movies, h.favorites, h.dispatcher).close()
        h.remote.pageRequests.clear()

        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        assertEquals(listOf(1), store.state.value.items.map { it.movie.id })
        assertTrue(h.remote.pageRequests.isEmpty())
        store.close()
    }

    @Test
    fun refreshForcesTheNetworkEvenWhenFresh() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 5)

        store.dispatch(MovieListIntent.Refresh)

        assertEquals(listOf(5), store.state.value.items.map { it.movie.id })
        store.close()
    }

    @Test
    fun switchingCategoryLoadsThatCategory() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1)
        h.remote.pages[MovieCategory.TOP_RATED to 1] = page(1, 1, 9)
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        store.dispatch(MovieListIntent.SelectCategory(MovieCategory.TOP_RATED))

        assertEquals(MovieCategory.TOP_RATED, store.state.value.category)
        assertEquals(listOf(9), store.state.value.items.map { it.movie.id })
        store.close()
    }

    @Test
    fun togglingAFavoriteUpdatesItemsAndEmitsEffect() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[nowPlaying to 1] = page(1, 1, 1, 2)
        val store = MovieListStore(h.movies, h.favorites, h.dispatcher)

        store.effects.test {
            store.dispatch(MovieListIntent.ToggleFavorite(2))
            assertEquals(MovieListEffect.FavoriteChanged(2, isFavorite = true), awaitItem())
        }
        assertEquals(listOf(false, true), store.state.value.items.map { it.isFavorite })
        store.close()
    }
}
