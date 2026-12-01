package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory

/** Pure state transitions for the movie list. */
internal object MovieListReducer {
    fun reduce(state: MovieListState, mutation: MovieListMutation): MovieListState = when (mutation) {
        is MovieListMutation.CategorySelected ->
            MovieListState(category = mutation.category, favoriteIds = state.favoriteIds)

        is MovieListMutation.FavoritesChanged -> state.copy(
            favoriteIds = mutation.ids,
            items = state.items.map { it.copy(isFavorite = it.movie.id in mutation.ids) },
        )

        else -> if (mutation.category == state.category) reduceLoad(state, mutation) else state
    }

    private fun reduceLoad(state: MovieListState, mutation: MovieListMutation): MovieListState = when (mutation) {
        is MovieListMutation.FirstPageStarted -> state.copy(
            status = if (state.items.isEmpty()) ListStatus.LoadingFirstPage else ListStatus.Refreshing,
        )

        is MovieListMutation.CacheLoaded -> state.copy(
            items = mutation.movies.distinctById().toItems(state.favoriteIds),
            loadedPage = mutation.lastPage,
            totalPages = mutation.totalPages,
            status = if (mutation.isStale) ListStatus.Refreshing else ListStatus.Idle,
        )

        is MovieListMutation.FirstPageLoaded -> state.copy(
            items = mutation.movies.distinctById().toItems(state.favoriteIds),
            loadedPage = mutation.page,
            totalPages = mutation.totalPages,
            status = ListStatus.Idle,
            isShowingCachedContent = false,
        )

        is MovieListMutation.FirstPageFailed -> if (state.items.isEmpty()) {
            state.copy(status = ListStatus.FirstPageFailed(mutation.error))
        } else {
            state.copy(status = ListStatus.Idle, isShowingCachedContent = true)
        }

        is MovieListMutation.NextPageStarted -> state.copy(status = ListStatus.LoadingNextPage)

        is MovieListMutation.NextPageLoaded -> {
            val knownIds = state.items.mapTo(HashSet()) { it.movie.id }
            val newMovies = mutation.movies.distinctById().filter { it.id !in knownIds }
            state.copy(
                items = state.items + newMovies.toItems(state.favoriteIds),
                loadedPage = mutation.page,
                totalPages = mutation.totalPages,
                status = ListStatus.Idle,
            )
        }

        is MovieListMutation.NextPageFailed -> state.copy(status = ListStatus.NextPageFailed(mutation.error))

        is MovieListMutation.CategorySelected, is MovieListMutation.FavoritesChanged -> state
    }

    private val MovieListMutation.category: MovieCategory?
        get() = when (this) {
            is MovieListMutation.FirstPageStarted -> category
            is MovieListMutation.CacheLoaded -> category
            is MovieListMutation.FirstPageLoaded -> category
            is MovieListMutation.FirstPageFailed -> category
            is MovieListMutation.NextPageStarted -> category
            is MovieListMutation.NextPageLoaded -> category
            is MovieListMutation.NextPageFailed -> category
            is MovieListMutation.CategorySelected, is MovieListMutation.FavoritesChanged -> null
        }

    private fun List<Movie>.distinctById(): List<Movie> = distinctBy { it.id }

    private fun List<Movie>.toItems(favoriteIds: Set<Int>): List<MovieListItem> =
        map { MovieListItem(it, isFavorite = it.id in favoriteIds) }
}
