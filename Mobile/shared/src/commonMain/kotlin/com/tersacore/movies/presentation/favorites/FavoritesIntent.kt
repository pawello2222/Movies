package com.tersacore.movies.presentation.favorites

/** What the user can do on the Favorites tab. */
sealed interface FavoritesIntent {
    data class Remove(val movieId: Int) : FavoritesIntent

    /** Reads the favorites again after [FavoritesStatus.Failed]. */
    data object Retry : FavoritesIntent
}
