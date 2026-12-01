package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.add
import com.tersacore.movies.support.details
import com.tersacore.movies.support.movie
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class MovieDetailsStoreTest {
    private fun StoreTestHarness.detailsStore(id: Int) =
        MovieDetailsStore(id, movies, favorites, dispatcher).also { it.start() }

    @Test
    fun showsCachedSnapshotThenFullDetails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[MovieCategory.NOW_PLAYING to 1] = page(1, 1, 3)
        h.movies.fetchPage(MovieCategory.NOW_PLAYING, 1)
        h.remote.details[3] = details(3)

        val store = h.detailsStore(3)

        val state = store.state.value
        assertEquals("Movie 3", state.displayedMovie?.title)
        assertEquals("key3abc", state.details?.trailer?.youtubeKey)
        store.close()
    }

    @Test
    fun keepsSnapshotWhenDetailsFailAndRetries() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[MovieCategory.NOW_PLAYING to 1] = page(1, 1, 3)
        h.movies.fetchPage(MovieCategory.NOW_PLAYING, 1)
        h.remote.failure = DataError.Network

        val store = h.detailsStore(3)
        assertEquals(DetailsStatus.Failed(DataError.Network), store.state.value.status)
        assertEquals("Movie 3", store.state.value.displayedMovie?.title)

        h.remote.failure = null
        h.remote.details[3] = details(3)
        store.dispatch(MovieDetailsIntent.Retry)

        assertTrue(store.state.value.status is DetailsStatus.Loaded)
        store.close()
    }

    @Test
    fun unknownMovieWithoutSnapshotFails() = runTest {
        val h = StoreTestHarness(this)

        val store = h.detailsStore(42)

        assertEquals(null, store.state.value.displayedMovie)
        assertEquals(DetailsStatus.Failed(DataError.NotFound), store.state.value.status)
        store.close()
    }

    @Test
    fun togglesFavoriteFromDetails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.details[4] = details(4)
        val store = h.detailsStore(4)

        store.dispatch(MovieDetailsIntent.ToggleFavorite)

        assertTrue(store.state.value.isFavorite)
        store.close()
    }
}

class FavoritesStoreTest {
    @Test
    fun listsAndRemovesFavorites() = runTest {
        val h = StoreTestHarness(this)
        val store = FavoritesStore(h.favorites, h.dispatcher).also { it.start() }
        assertTrue(store.state.value.isEmpty)

        h.favorites.add(movie(1))
        h.clock.advance(1)
        h.favorites.add(movie(2))
        assertEquals(listOf(2, 1), store.state.value.favorites.map { it.movie.id })

        store.dispatch(FavoritesIntent.Remove(2))
        assertEquals(listOf(1), store.state.value.favorites.map { it.movie.id })
        store.close()
    }

    @Test
    fun isNotEmptyWhileLoading() {
        assertFalse(FavoritesState().isEmpty)
    }
}

class AppStatusStoreTest {
    @Test
    fun derivesHealthFromConnectivityAndBackend() = runTest {
        val connectivity = PushConnectivityMonitor()
        val backendHealthy = MutableStateFlow(true)
        var checkAgainCount = 0
        val store = AppStatusStore(
            connectivity = connectivity,
            isBackendHealthy = backendHealthy,
            hasBackend = true,
            onCheckAgain = { checkAgainCount++ },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        ).also { it.start() }
        assertEquals(AppHealth.NORMAL, store.state.value.health)

        backendHealthy.value = false
        assertEquals(AppHealth.LIMITED, store.state.value.health)

        connectivity.update(isOnline = false)
        assertEquals(AppHealth.OFFLINE, store.state.value.health)

        store.dispatch(AppStatusIntent.CheckAgain)
        assertEquals(1, checkAgainCount)
        store.close()
    }

    @Test
    fun withoutBackendTmdbIsTheNormalSource() {
        assertEquals(AppHealth.NORMAL, appHealth(isOnline = true, isBackendHealthy = false, hasBackend = false))
        assertEquals(AppHealth.OFFLINE, appHealth(isOnline = false, isBackendHealthy = true, hasBackend = false))
    }
}
