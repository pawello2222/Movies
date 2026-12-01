package com.tersacore.movies.presentation.movielist

import com.tersacore.movies.domain.model.Movie

/**
 * A movie in the list with everything its card needs decided: whether it is a favorite, and whether it is still
 * unreleased (then it shows its release date in place of a rating; see also [Movie.hasRating]).
 */
data class MovieListItem(val movie: Movie, val isFavorite: Boolean, val isUnreleased: Boolean)
