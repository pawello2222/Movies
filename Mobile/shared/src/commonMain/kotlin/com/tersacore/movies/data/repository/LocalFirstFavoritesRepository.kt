package com.tersacore.movies.data.repository

import com.tersacore.movies.data.local.FavoritesLocalDataSource
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.repository.FavoritesRepository
import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Favorites written locally first; [onLocalChange] then asks the synchronizer to push them. Writes are
 * non-cancellable: once the user taps the heart, closing the screen can't lose the change.
 */
internal class LocalFirstFavoritesRepository(
    private val local: FavoritesLocalDataSource,
    private val clock: Clock,
    private val onLocalChange: () -> Unit,
) : FavoritesRepository {

    override val favorites: Flow<List<FavoriteMovie>> = local.favorites

    override val favoriteIds: Flow<Set<Int>> = local.favoriteIds

    override suspend fun remove(movieId: Int) = write { local.remove(movieId) }

    override suspend fun toggle(movie: Movie): Boolean = write { local.toggle(movie, clock.nowEpochMillis()) }

    private suspend fun <T> write(block: suspend () -> T): T = withContext(NonCancellable) {
        block().also { onLocalChange() }
    }
}
