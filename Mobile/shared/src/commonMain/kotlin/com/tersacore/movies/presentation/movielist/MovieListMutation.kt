package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory

/** Every load result names its category, so a result that arrives after the user switched away is dropped. */
internal sealed interface MovieListMutation {
    data class CategorySelected(val category: MovieCategory) : MovieListMutation
    data class FirstPageStarted(val category: MovieCategory) : MovieListMutation
    data class CacheLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val lastPage: Int,
        val totalPages: Int,
        val isStale: Boolean,
    ) : MovieListMutation
    data class FirstPageLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val page: Int,
        val totalPages: Int,
    ) : MovieListMutation
    data class FirstPageFailed(val category: MovieCategory, val error: DataError) : MovieListMutation
    data class NextPageStarted(val category: MovieCategory) : MovieListMutation
    data class NextPageLoaded(
        val category: MovieCategory,
        val movies: List<Movie>,
        val page: Int,
        val totalPages: Int,
    ) : MovieListMutation
    data class NextPageFailed(val category: MovieCategory, val error: DataError) : MovieListMutation
    data class FavoritesChanged(val ids: Set<Int>) : MovieListMutation
}
