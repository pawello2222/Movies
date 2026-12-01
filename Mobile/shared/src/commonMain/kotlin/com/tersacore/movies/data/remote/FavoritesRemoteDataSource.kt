package com.tersacore.movies.data.remote

/** The backend's definitive answer to adding a favorite. */
internal enum class AddFavoriteOutcome {
    /** Stored, now or earlier (201, or 409 for an existing favorite). */
    ADDED,

    /** Refused for good: an unknown movie (404) or an invalid request (400, 422). Retrying the same add won't help. */
    REJECTED,
}

/**
 * The backend's favorites API. Writes are idempotent from the caller's view: adding an existing favorite (409) and
 * removing a missing one (404) both succeed. Any answer that isn't definitive (an outage, 401, 403, 429, a missing
 * route, …) throws a [com.tersacore.movies.domain.error.DataException], so the change stays pending.
 */
internal interface FavoritesRemoteDataSource {
    suspend fun favorites(userId: String): List<RemoteFavorite>

    suspend fun add(userId: String, movieId: Int): AddFavoriteOutcome

    suspend fun remove(userId: String, movieId: Int)
}
