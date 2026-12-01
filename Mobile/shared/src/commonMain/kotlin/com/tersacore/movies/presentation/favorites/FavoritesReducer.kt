package com.tersacore.movies.presentation.favorites

/** Pure state transitions for the Favorites tab. */
internal object FavoritesReducer {
    fun reduce(state: FavoritesState, mutation: FavoritesMutation): FavoritesState = when (mutation) {
        is FavoritesMutation.Loaded -> state.copy(favorites = mutation.favorites, isLoading = false, error = null)
        is FavoritesMutation.Failed -> state.copy(isLoading = false, error = mutation.error)
    }
}
