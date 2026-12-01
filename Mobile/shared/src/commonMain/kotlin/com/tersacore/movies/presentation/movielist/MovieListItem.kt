package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.Movie

/** A movie in the list together with whether it is a favorite. */
data class MovieListItem(val movie: Movie, val isFavorite: Boolean)
