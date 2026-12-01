package com.tersacore.movies.presentation.moviedetails

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.MovieDetails

/** Progress of loading the full details. */
sealed interface DetailsStatus {
    data object Loading : DetailsStatus

    data class Loaded(val details: MovieDetails) : DetailsStatus

    data class Failed(val error: DataError) : DetailsStatus
}
