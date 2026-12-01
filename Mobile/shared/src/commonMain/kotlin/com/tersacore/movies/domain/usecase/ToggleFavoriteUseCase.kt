package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Saves a movie that isn't a favorite and unsaves one that is. Toggles run one at a time, each deciding from the
 * stored state, so quick repeated taps alternate correctly. Once requested, a toggle completes even if the screen
 * that asked is closed. Returns `true` when the movie is now a favorite.
 */
internal class ToggleFavoriteUseCase(private val favorites: FavoritesRepository) {
    private val mutex = Mutex()

    suspend operator fun invoke(movie: Movie): Boolean = withContext(NonCancellable) {
        mutex.withLock {
            if (favorites.isFavorite(movie.id)) {
                favorites.remove(movie.id)
                false
            } else {
                favorites.add(movie)
                true
            }
        }
    }
}
