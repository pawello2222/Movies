package com.tersacore.movies.domain.repository

import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import kotlinx.coroutines.flow.Flow

/** Local-first favorites: the device is the source of truth; changes sync to the backend in the background. */
interface FavoritesRepository {
    /** Favorites, newest first. */
    val favorites: Flow<List<FavoriteMovie>>

    val favoriteIds: Flow<Set<Int>>

    suspend fun add(movie: Movie)

    suspend fun remove(movieId: Int)

    /** Adds [movie] if it is not a favorite, removes it otherwise. Returns `true` when it is now a favorite. */
    suspend fun toggle(movie: Movie): Boolean
}
