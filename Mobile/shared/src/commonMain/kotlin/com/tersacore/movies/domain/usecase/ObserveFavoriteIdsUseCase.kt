package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.Flow

/** Ids of the user's favorites, for marking hearts in lists and details. */
internal class ObserveFavoriteIdsUseCase(private val favorites: FavoritesRepository) {
    operator fun invoke(): Flow<Set<Int>> = favorites.favoriteIds
}
