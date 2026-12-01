package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieCategory.NOW_PLAYING
import com.tersacore.movies.domain.model.MovieCategory.TOP_RATED
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MovieListReducerTest {
    private val reduce = MovieListReducer::reduce

    private fun loaded(vararg ids: Int, totalPages: Int = 3) =
        reduce(MovieListState(), MovieListMutation.FirstPageLoaded(NOW_PLAYING, ids.map(::movie), 1, totalPages))

    @Test
    fun nextPageAppendsOnlyUnseenMovies() {
        val next = reduce(
            loaded(1, 2),
            MovieListMutation.NextPageLoaded(NOW_PLAYING, listOf(movie(2), movie(3), movie(3)), 2, 3),
        )

        assertEquals(listOf(1, 2, 3), next.items.map { it.movie.id })
        assertEquals(2, next.loadedPage)
        assertTrue(next.hasMorePages)
    }

    @Test
    fun resultsForAnotherCategoryAreDropped() {
        val switched = reduce(loaded(1, 2), MovieListMutation.CategorySelected(TOP_RATED))

        val stale = reduce(switched, MovieListMutation.NextPageLoaded(NOW_PLAYING, listOf(movie(9)), 2, 3))

        assertEquals(switched, stale)
    }

    @Test
    fun startingAFirstPageLoadShowsLoadingOrRefreshing() {
        assertEquals(
            ListStatus.LoadingFirstPage,
            reduce(MovieListState(status = ListStatus.Idle), MovieListMutation.FirstPageStarted(NOW_PLAYING)).status,
        )
        assertEquals(ListStatus.Refreshing, reduce(loaded(1), MovieListMutation.FirstPageStarted(NOW_PLAYING)).status)
    }

    @Test
    fun firstPageFailureWithoutItemsIsAnError() {
        val state = reduce(MovieListState(), MovieListMutation.FirstPageFailed(NOW_PLAYING, DataError.Network))

        assertEquals(ListStatus.FirstPageFailed(DataError.Network), state.status)
    }

    @Test
    fun firstPageFailureWithCachedItemsKeepsThemAndFlagsCache() {
        val cached = reduce(
            MovieListState(),
            MovieListMutation.CacheLoaded(NOW_PLAYING, listOf(movie(1)), 1, 2, isStale = true),
        )
        assertEquals(ListStatus.Refreshing, cached.status)

        val state = reduce(cached, MovieListMutation.FirstPageFailed(NOW_PLAYING, DataError.Network))

        assertEquals(ListStatus.Idle, state.status)
        assertTrue(state.isShowingCachedContent)
        assertEquals(listOf(1), state.items.map { it.movie.id })
    }

    @Test
    fun favoritesAreMarkedAndKeptAcrossCategoryChanges() {
        val withFavorites = reduce(MovieListState(), MovieListMutation.FavoritesChanged(setOf(2)))
        val loaded = reduce(
            withFavorites,
            MovieListMutation.FirstPageLoaded(NOW_PLAYING, listOf(movie(1), movie(2)), 1, 1),
        )
        assertEquals(listOf(false, true), loaded.items.map { it.isFavorite })

        val switched = reduce(loaded, MovieListMutation.CategorySelected(MovieCategory.TOP_RATED))

        assertEquals(TOP_RATED, switched.category)
        assertTrue(switched.items.isEmpty())
        assertEquals(setOf(2), switched.favoriteIds)
        assertEquals(ListStatus.LoadingFirstPage, switched.status)
    }

    @Test
    fun emptyOnlyAfterASuccessfulEmptyLoad() {
        assertFalse(MovieListState().isEmpty, "still loading")
        assertTrue(loaded(totalPages = 1).isEmpty)
    }
}
