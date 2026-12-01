package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError

internal sealed interface FavoritesMutation {
    data object LoadStarted : FavoritesMutation

    data class Loaded(val items: List<FavoriteItem>) : FavoritesMutation

    data class Failed(val error: DataError) : FavoritesMutation
}
