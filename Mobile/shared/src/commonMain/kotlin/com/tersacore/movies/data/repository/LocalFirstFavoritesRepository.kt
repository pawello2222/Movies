package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.FavoritesLocalDataSource
import com.tersacore.movies.data.sync.FavoritesSynchronizer
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.domain.service.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Favorites written locally first; the [synchronizer] then pushes them (`null` when no backend is configured).
 * Writes are non-cancellable: once the user taps the heart, closing the screen can't lose the change.
 */
internal class LocalFirstFavoritesRepository(
    private val local: FavoritesLocalDataSource,
    private val clock: Clock,
    private val synchronizer: FavoritesSynchronizer?,
) : FavoritesRepository {

    override val favorites: Flow<List<FavoriteMovie>> = local.favorites

    override val favoriteIds: Flow<Set<Int>> = local.favoriteIds

    override suspend fun isFavorite(movieId: Int): Boolean = local.isFavorite(movieId)

    override suspend fun add(movie: Movie) = write { local.add(movie, clock.nowEpochMillis()) }

    override suspend fun remove(movieId: Int) = write { local.remove(movieId) }

    override fun requestSync() {
        synchronizer?.requestSync()
    }

    private suspend fun write(block: suspend () -> Unit) = withContext(NonCancellable) {
        block()
        requestSync()
    }
}
