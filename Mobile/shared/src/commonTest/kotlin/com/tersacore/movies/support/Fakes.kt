package com.tersacore.movies.support

import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.repository.LocalFirstFavoritesRepository
import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first

/** A scriptable catalog source; unknown requests fail with [defaultError]. Page requests can be held with [gate]. */
internal class FakeMovieRemote(var defaultError: DataError = DataError.NotFound) : MovieRemoteDataSource {
    val pages = mutableMapOf<Pair<MovieCategory, Int>, MoviePage>()
    val details = mutableMapOf<Int, MovieDetails>()
    var failure: DataError? = null
    val pageRequests = mutableListOf<Pair<MovieCategory, Int>>()
    var detailRequests = 0

    /** When set, page requests suspend until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage {
        pageRequests += category to page
        gate?.await()
        failure?.let { throw DataException(it) }
        return pages[category to page] ?: throw DataException(defaultError)
    }

    override suspend fun movieDetails(id: Int): MovieDetails {
        detailRequests++
        failure?.let { throw DataException(it) }
        return details[id] ?: throw DataException(defaultError)
    }
}

/** An in-memory backend favorites API that mimics 201/409/204/404 semantics (409 and 404 surface as success). */
internal class FakeFavoritesRemote : FavoritesRemoteDataSource {
    val stored = linkedMapOf<Int, RemoteFavorite>()
    var failure: DataError? = null
    var rejectAddWith: DataError? = null
    val calls = mutableListOf<String>()

    /** Runs right after an add was stored, before the response "returns" (to simulate concurrent local edits). */
    var afterAddStored: suspend () -> Unit = {}

    override suspend fun favorites(userId: String): List<RemoteFavorite> {
        calls += "list"
        failure?.let { throw DataException(it) }
        return stored.values.toList()
    }

    override suspend fun add(userId: String, movieId: Int) {
        calls += "add:$movieId"
        failure?.let { throw DataException(it) }
        rejectAddWith?.let { throw DataException(it) }
        stored.getOrPut(movieId) { remoteFavorite(movieId) }
        afterAddStored()
    }

    override suspend fun remove(userId: String, movieId: Int) {
        calls += "remove:$movieId"
        failure?.let { throw DataException(it) }
        stored.remove(movieId)
    }
}

internal fun remoteFavorite(
    movieId: Int,
    overview: String = "Remote overview $movieId",
    addedAtEpochMillis: Long? = null,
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
)

/** Makes [movie] a favorite (no-op if it already is). */
internal suspend fun LocalFirstFavoritesRepository.add(movie: Movie) {
    if (movie.id !in favoriteIds.first()) toggle(movie)
}
