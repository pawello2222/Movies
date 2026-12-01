package com.tersacore.movies.domain.repository

import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import kotlinx.coroutines.flow.Flow

/**
 * Local-first favorites: the device is the source of truth; changes sync to the backend in the background. Writes
 * complete even if the caller is cancelled. Failures surface as [com.tersacore.movies.domain.error.DataException].
 */
internal interface FavoritesRepository {
    /** Favorites, newest first. */
    val favorites: Flow<List<FavoriteMovie>>

    val favoriteIds: Flow<Set<Int>>

    suspend fun isFavorite(movieId: Int): Boolean

    /** Saves [movie] as a favorite; saving one that already is keeps it where it is. */
    suspend fun add(movie: Movie)

    /** Unsaves a movie; unsaving one that isn't a favorite does nothing. */
    suspend fun remove(movieId: Int)

    /** Asks for local changes to be pushed to (and the backend's to be pulled from) the backend soon. */
    fun requestSync()
}
