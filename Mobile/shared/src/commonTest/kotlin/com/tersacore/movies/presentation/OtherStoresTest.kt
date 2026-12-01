package com.tersacore.movies.presentation

import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.platform.PushConnectivityMonitor
import com.tersacore.movies.support.TestClock
import com.tersacore.movies.support.details
import com.tersacore.movies.support.movie
import com.tersacore.movies.support.page
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MovieDetailsStoreTest {
    @Test
    fun showsCachedSnapshotThenFullDetails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[MovieCategory.NOW_PLAYING to 1] = page(1, 1, 3)
        h.movies.fetchPage(MovieCategory.NOW_PLAYING, 1)
        h.remote.details[3] = details(3)

        val store = MovieDetailsStore(3, h.movies, h.favorites, h.dispatcher)

        val state = store.state.value
        assertEquals("Movie 3", state.displayedMovie?.title)
        assertEquals("key3", state.details?.trailer?.youtubeKey)
        store.close()
    }

    @Test
    fun keepsSnapshotWhenDetailsFailAndRetries() = runTest {
        val h = StoreTestHarness(this)
        h.remote.pages[MovieCategory.NOW_PLAYING to 1] = page(1, 1, 3)
        h.movies.fetchPage(MovieCategory.NOW_PLAYING, 1)
        h.remote.failure = DataError.Network

        val store = MovieDetailsStore(3, h.movies, h.favorites, h.dispatcher)
        assertEquals(DetailsStatus.Failed(DataError.Network), store.state.value.status)
        assertEquals("Movie 3", store.state.value.displayedMovie?.title)

        h.remote.failure = null
        h.remote.details[3] = details(3)
        store.dispatch(MovieDetailsIntent.Retry)

        assertTrue(store.state.value.status is DetailsStatus.Loaded)
        store.close()
    }

    @Test
    fun togglesFavoriteFromDetails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.details[4] = details(4)
        val store = MovieDetailsStore(4, h.movies, h.favorites, h.dispatcher)

        store.dispatch(MovieDetailsIntent.ToggleFavorite)

        assertTrue(store.state.value.isFavorite)
        store.close()
    }
}

class FavoritesStoreTest {
    @Test
    fun listsAndRemovesFavorites() = runTest {
        val h = StoreTestHarness(this)
        val store = FavoritesStore(h.favorites, h.dispatcher)
        assertTrue(store.state.value.isEmpty)

        h.favorites.add(movie(1))
        h.clock.advance(1)
        h.favorites.add(movie(2))
        assertEquals(listOf(2, 1), store.state.value.favorites.map { it.movie.id })

        store.dispatch(FavoritesIntent.Remove(2))
        assertEquals(listOf(1), store.state.value.favorites.map { it.movie.id })
        store.close()
    }
}

class AppStatusStoreTest {
    @Test
    fun derivesHealthFromConnectivityAndBackend() = runTest {
        val connectivity = PushConnectivityMonitor()
        val health = SourceHealthTracker(TestClock())
        var checkAgainCount = 0
        val store = AppStatusStore(
            connectivity = connectivity,
            health = health,
            hasBackend = true,
            onCheckAgain = { checkAgainCount++ },
            dispatcher = UnconfinedTestDispatcher(testScheduler),
        )
        assertEquals(AppHealth.NORMAL, store.state.value.health)

        health.recordFailure()
        assertEquals(AppHealth.LIMITED, store.state.value.health)

        connectivity.update(isOnline = false)
        assertEquals(AppHealth.OFFLINE, store.state.value.health)

        store.dispatch(AppStatusIntent.CheckAgain)
        assertEquals(1, checkAgainCount)
        assertTrue(health.shouldTryBackend())
        store.close()
    }

    @Test
    fun withoutBackendTheAppIsAlwaysLimitedWhenOnline() {
        assertEquals(AppHealth.LIMITED, AppStatusReducer.health(isOnline = true, isBackendHealthy = true, hasBackend = false))
        assertEquals(AppHealth.OFFLINE, AppStatusReducer.health(isOnline = false, isBackendHealthy = true, hasBackend = false))
    }
}
