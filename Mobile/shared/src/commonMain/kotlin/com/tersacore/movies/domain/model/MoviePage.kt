package com.tersacore.movies.domain.model

/** One page of a category listing. */
data class MoviePage(val page: Int, val totalPages: Int, val movies: List<Movie>)
