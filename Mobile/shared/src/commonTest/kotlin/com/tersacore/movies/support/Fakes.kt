package com.tersacore.movies.support

import com.tersacore.movies.data.remote.AddFavoriteOutcome
import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import kotlinx.coroutines.CompletableDeferred

/** A scriptable catalog source; unknown requests fail with [defaultError]. Page requests can be held with [gate]. */
internal class FakeMovieRemote(var defaultError: DataError = DataError.NotFound) : MovieRemoteDataSource {
    val pages = mutableMapOf<Pair<MovieCategory, Int>, MoviePage>()
    val details = mutableMapOf<Int, MovieDetails>()
    var failure: DataError? = null

    /** Thrown as is, like a bug below the repository would be. */
    var unexpectedFailure: Exception? = null
    val pageRequests = mutableListOf<Pair<MovieCategory, Int>>()
    var detailRequests = 0

    /** When set, page requests suspend until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage {
        pageRequests += category to page
        gate?.await()
        unexpectedFailure?.let { throw it }
        failure?.let { throw DataException(it) }
        return pages[category to page] ?: throw DataException(defaultError)
    }

    override suspend fun movieDetails(id: Int): MovieDetails {
        detailRequests++
        failure?.let { throw DataException(it) }
        return details[id] ?: throw DataException(defaultError)
    }
}

/**
 * An in-memory backend favorites API with the real data source's semantics: 201/409 add, 204/404 remove, [rejectAdds]
 * answers adds with a definitive rejection (400/404/422), and [failure] / [addFailure] / [removeFailure] throw.
 */
internal class FakeFavoritesRemote : FavoritesRemoteDataSource {
    val stored = linkedMapOf<Int, RemoteFavorite>()
    var failure: DataError? = null
    var addFailure: DataError? = null
    var removeFailure: DataError? = null
    var rejectAdds = false
    val calls = mutableListOf<String>()

    /** Runs right after an add was stored, before the response "returns" (to simulate concurrent local edits). */
    var afterAddStored: suspend () -> Unit = {}

    override suspend fun favorites(userId: String): List<RemoteFavorite> {
        calls += "list"
        failure?.let { throw DataException(it) }
        return stored.values.toList()
    }

    override suspend fun add(userId: String, movieId: Int): AddFavoriteOutcome {
        calls += "add:$movieId"
        (failure ?: addFailure)?.let { throw DataException(it) }
        if (rejectAdds) return AddFavoriteOutcome.REJECTED
        stored.getOrPut(movieId) { remoteFavorite(movieId) }
        afterAddStored()
        return AddFavoriteOutcome.ADDED
    }

    override suspend fun remove(userId: String, movieId: Int) {
        calls += "remove:$movieId"
        (failure ?: removeFailure)?.let { throw DataException(it) }
        stored.remove(movieId)
    }
}

internal fun remoteFavorite(
    movieId: Int,
    overview: String = "Remote overview $movieId",
    addedAtEpochMillis: Long? = null,
    snapshotPending: Boolean = false,
) = RemoteFavorite(
    movieId = movieId,
    title = "Movie $movieId",
    overview = overview,
    posterUrl = null,
    backdropUrl = null,
    releaseDate = "2026-01-01",
    voteAverage = 7.0,
    voteCount = 10,
    addedAtEpochMillis = addedAtEpochMillis,
    snapshotPending = snapshotPending,
)

/** A favorite the backend stored while TMDB was down: placeholders only, as the backend sends them. */
internal fun pendingRemoteFavorite(movieId: Int) = RemoteFavorite(
    movieId = movieId,
    title = "",
    overview = "",
    posterUrl = null,
    backdropUrl = null,
    releaseDate = null,
    voteAverage = 0.0,
    voteCount = 0,
    addedAtEpochMillis = 5,
    snapshotPending = true,
)
