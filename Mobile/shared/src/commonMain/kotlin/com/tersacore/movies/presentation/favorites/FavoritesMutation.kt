package com.tersacore.movies.presentation.favorites

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.FavoriteMovie

internal sealed interface FavoritesMutation {
    data class Loaded(val favorites: List<FavoriteMovie>) : FavoritesMutation
    data class Failed(val error: DataError) : FavoritesMutation
}
