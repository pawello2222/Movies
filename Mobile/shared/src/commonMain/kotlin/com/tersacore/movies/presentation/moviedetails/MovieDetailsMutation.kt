package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails

internal sealed interface MovieDetailsMutation {
    data class SnapshotLoaded(val movie: Movie, val isUnreleased: Boolean) : MovieDetailsMutation

    data object LoadStarted : MovieDetailsMutation

    data class Loaded(val details: MovieDetails, val isUnreleased: Boolean) : MovieDetailsMutation

    data class Failed(val error: DataError) : MovieDetailsMutation

    data class FavoriteStatusChanged(val isFavorite: Boolean) : MovieDetailsMutation
}
