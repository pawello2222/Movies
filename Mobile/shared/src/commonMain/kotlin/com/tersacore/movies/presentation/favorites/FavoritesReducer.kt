package com.tersacore.movies.presentation.favorites

/** Pure state transitions for the Favorites tab. */
internal object FavoritesReducer {
    fun reduce(state: FavoritesState, mutation: FavoritesMutation): FavoritesState = when (mutation) {
        FavoritesMutation.LoadStarted -> state.copy(status = FavoritesStatus.Loading)
        is FavoritesMutation.Loaded -> state.copy(status = FavoritesStatus.Loaded(mutation.items))
        is FavoritesMutation.Failed -> state.copy(status = FavoritesStatus.Failed(mutation.error))
    }
}
