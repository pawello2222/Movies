package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository

/** Saves or unsaves a movie. Returns `true` when it is now a favorite. */
internal class ToggleFavoriteUseCase(private val favorites: FavoritesRepository) {
    suspend operator fun invoke(movie: Movie): Boolean = favorites.toggle(movie)
}
