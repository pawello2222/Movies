package com.tersacore.movies.presentation.favorites

/** What the user can do on the Favorites tab. */
sealed interface FavoritesIntent {
    data class Remove(val movieId: Int) : FavoritesIntent
}
