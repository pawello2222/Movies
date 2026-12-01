package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.repository.FavoritesRepository

/** Unsaves a movie (from the Favorites tab, where the user can only remove). */
internal class RemoveFavoriteUseCase(private val favorites: FavoritesRepository) {
    suspend operator fun invoke(movieId: Int) = favorites.remove(movieId)
}
