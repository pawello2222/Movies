package com.tersacore.movies.data.remote

/**
 * The backend's favorites API. Writes are idempotent from the caller's view: adding an existing favorite (409) and
 * removing a missing one (404) both succeed.
 */
internal interface FavoritesRemoteDataSource {
    suspend fun favorites(userId: String): List<RemoteFavorite>

    suspend fun add(userId: String, movieId: Int)

    suspend fun remove(userId: String, movieId: Int)
}
