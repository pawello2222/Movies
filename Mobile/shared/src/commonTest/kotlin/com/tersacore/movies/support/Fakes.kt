package com.tersacore.movies.support

import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.model.DataError
import com.tersacore.movies.domain.model.DataException
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage

/** A scriptable catalog source; unknown requests fail with [defaultError]. */
class FakeMovieRemote(
    var defaultError: DataError = DataError.NotFound,
) : MovieRemoteDataSource {
    val pages = mutableMapOf<Pair<MovieCategory, Int>, MoviePage>()
    val details = mutableMapOf<Int, MovieDetails>()
    var failure: DataError? = null
    val pageRequests = mutableListOf<Pair<MovieCategory, Int>>()
    var detailRequests = 0

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage {
        pageRequests += category to page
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
class FakeFavoritesRemote : FavoritesRemoteDataSource {
    val stored = linkedMapOf<Int, RemoteFavorite>()
    var failure: DataError? = null
    var rejectAddWith: DataError? = null
    val calls = mutableListOf<String>()

    override suspend fun favorites(userId: String): List<RemoteFavorite> {
        calls += "list"
        failure?.let { throw DataException(it) }
        return stored.values.toList()
    }

    override suspend fun add(userId: String, movieId: Int) {
        calls += "add:$movieId"
        failure?.let { throw DataException(it) }
        rejectAddWith?.let { throw DataException(it) }
        stored.getOrPut(movieId) { RemoteFavorite(movieId, "Movie $movieId", null, "2026-01-01", 7.0, null) }
    }

    override suspend fun remove(userId: String, movieId: Int) {
        calls += "remove:$movieId"
        failure?.let { throw DataException(it) }
        stored.remove(movieId)
    }
}
