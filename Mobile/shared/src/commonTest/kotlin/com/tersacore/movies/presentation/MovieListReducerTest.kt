package com.tersacore.movies.presentation

import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.support.movie
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MovieListReducerTest {
    private val reduce = MovieListReducer::reduce

    @Test
    fun nextPageAppendsOnlyUnseenMovies() {
        val state = reduce(MovieListState(), MovieListMutation.FirstPageLoaded(listOf(movie(1), movie(2)), 1, 3))

        val next = reduce(state, MovieListMutation.NextPageLoaded(listOf(movie(2), movie(3), movie(3)), 2, 3))

        assertEquals(listOf(1, 2, 3), next.items.map { it.movie.id })
        assertEquals(2, next.loadedPage)
        assertTrue(next.hasMorePages)
    }

    @Test
    fun firstPageFailureWithoutItemsIsAnError() {
        val state = reduce(MovieListState(), MovieListMutation.FirstPageFailed(DataError.Network))

        assertEquals(ListStatus.FirstPageFailed(DataError.Network), state.status)
    }

    @Test
    fun firstPageFailureWithCachedItemsKeepsThemAndFlagsCache() {
        val cached = reduce(MovieListState(), MovieListMutation.CacheLoaded(listOf(movie(1)), 1, 2, isStale = true))
        assertEquals(ListStatus.Refreshing, cached.status)

        val state = reduce(cached, MovieListMutation.FirstPageFailed(DataError.Network))

        assertEquals(ListStatus.Idle, state.status)
        assertTrue(state.isShowingCachedContent)
        assertEquals(listOf(1), state.items.map { it.movie.id })
    }

    @Test
    fun favoritesAreMarkedAndKeptAcrossCategoryChanges() {
        val withFavorites = reduce(MovieListState(), MovieListMutation.FavoritesChanged(setOf(2)))
        val loaded = reduce(withFavorites, MovieListMutation.FirstPageLoaded(listOf(movie(1), movie(2)), 1, 1))
        assertEquals(listOf(false, true), loaded.items.map { it.isFavorite })

        val switched = reduce(loaded, MovieListMutation.CategorySelected(MovieCategory.TOP_RATED))

        assertEquals(MovieCategory.TOP_RATED, switched.category)
        assertTrue(switched.items.isEmpty())
        assertEquals(setOf(2), switched.favoriteIds)
        assertEquals(ListStatus.LoadingFirstPage, switched.status)
    }

    @Test
    fun emptyOnlyAfterASuccessfulEmptyLoad() {
        assertFalse(MovieListState().isEmpty, "still loading")
        assertTrue(reduce(MovieListState(), MovieListMutation.FirstPageLoaded(emptyList(), 1, 1)).isEmpty)
    }
}
