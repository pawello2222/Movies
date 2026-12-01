package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.presentation.StoreTestHarness
import com.tersacore.movies.support.details
import com.tersacore.movies.support.movie
import com.tersacore.movies.support.page
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class MovieDetailsStoreTest {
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
