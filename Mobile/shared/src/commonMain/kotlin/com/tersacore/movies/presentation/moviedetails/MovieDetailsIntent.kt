package com.tersacore.movies.presentation.moviedetails

/** What the user can do on the details screen. */
sealed interface MovieDetailsIntent {
    data object Retry : MovieDetailsIntent

    data object ToggleFavorite : MovieDetailsIntent
}
