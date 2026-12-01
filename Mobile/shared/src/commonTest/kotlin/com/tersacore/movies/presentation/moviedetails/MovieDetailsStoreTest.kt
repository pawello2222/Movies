package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.details
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class MovieDetailsStoreTest {
    private suspend fun StoreTestHarness.cacheListWith(id: Int) {
        remote.pages[MovieCategory.NOW_PLAYING to 1] = page(1, 1, id)
        movies.refresh(MovieCategory.NOW_PLAYING, pageCount = 1)
    }

    @Test
    fun showsCachedSnapshotThenFullDetails() = runTest {
        val h = StoreTestHarness(this)
        h.cacheListWith(3)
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
        h.cacheListWith(3)
        h.remote.failure = DataError.Network

        val store = h.detailsStore(3)
        assertEquals(DetailsStatus.Failed(DataError.Network), store.state.value.status)
        assertEquals("Movie 3", store.state.value.displayedMovie?.title)

        h.remote.failure = null
        h.remote.details[3] = details(3)
        store.dispatch(MovieDetailsIntent.Retry)

        assertIs<DetailsStatus.Loaded>(store.state.value.status)
        store.close()
    }

    @Test
    fun failedDetailsLoadAgainWhenTheConnectionReturns() = runTest {
        val h = StoreTestHarness(this)
        h.connectivity.update(isOnline = false)
        h.remote.failure = DataError.Network
        val store = h.detailsStore(3)
        assertIs<DetailsStatus.Failed>(store.state.value.status)

        h.remote.failure = null
        h.remote.details[3] = details(3)
        h.connectivity.update(isOnline = true)

        assertIs<DetailsStatus.Loaded>(store.state.value.status)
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
    fun decidesReleaseStatusAndGenresForEveryPlatform() = runTest {
        val h = StoreTestHarness(this)
        h.clock.today = ReleaseDate(2026, 1, 3)
        h.remote.details[4] = details(4).copy(genres = listOf("Drama", "Thriller", "Crime"))

        val store = h.detailsStore(4)

        assertTrue(store.state.value.isUnreleased, "released on 2026-01-04")
        assertEquals(listOf("Drama", "Thriller"), store.state.value.genres)
        store.close()
    }

    @Test
    fun togglesFavoriteFromDetails() = runTest {
        val h = StoreTestHarness(this)
        h.remote.details[4] = details(4)
        val store = h.detailsStore(4)

        store.dispatch(MovieDetailsIntent.ToggleFavorite)
        assertTrue(store.state.value.isFavorite)

        store.dispatch(MovieDetailsIntent.ToggleFavorite)
        assertFalse(store.state.value.isFavorite)
        store.close()
    }
}
