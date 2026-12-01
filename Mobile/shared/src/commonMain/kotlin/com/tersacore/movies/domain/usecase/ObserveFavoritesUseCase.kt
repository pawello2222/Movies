package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.Flow

/** The user's favorites, newest first, updated live. */
internal class ObserveFavoritesUseCase(private val favorites: FavoritesRepository) {
    operator fun invoke(): Flow<List<FavoriteMovie>> = favorites.favorites
}
