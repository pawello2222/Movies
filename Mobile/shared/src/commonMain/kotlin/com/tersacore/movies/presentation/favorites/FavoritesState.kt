package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.FavoriteMovie

/** Everything the Favorites tab renders. */
data class FavoritesState(
    val favorites: List<FavoriteMovie> = emptyList(),
    val isLoading: Boolean = true,
    /** The local database couldn't be read. */
    val error: DataError? = null,
) {
    val isEmpty: Boolean get() = !isLoading && error == null && favorites.isEmpty()
}
