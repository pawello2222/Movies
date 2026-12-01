package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.AddFavoriteOutcome
import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.remote.requireSuccess
import com.tersacore.movies.data.remote.safeApiCall
import com.tersacore.movies.data.remote.toDataError
import com.tersacore.movies.domain.error.DataException
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Favorites stored by the Movies backend; 409 on add and 404 on remove count as success (idempotent sync). The
 * endpoint tells 404s apart: on add it can only mean an unknown movie, on remove only a favorite that is already gone.
 */
internal class BackendFavoritesRemoteDataSource(private val client: HttpClient, baseUrl: String) :
    FavoritesRemoteDataSource {
    private val apiUrl = "${baseUrl.trimEnd('/')}/api/v1"

    override suspend fun favorites(userId: String): List<RemoteFavorite> = safeApiCall {
        client.get("$apiUrl/users/$userId/favorites")
            .requireSuccess()
            .body<List<BackendFavoriteDto>>()
            .map(BackendMapper::favorite)
    }

    override suspend fun add(userId: String, movieId: Int): AddFavoriteOutcome = safeApiCall {
        val response = client.post("$apiUrl/users/$userId/favorites") {
            contentType(ContentType.Application.Json)
            setBody(AddFavoriteRequest(movieId))
        }
        when (response.status.value) {
            in 200..299, CONFLICT -> AddFavoriteOutcome.ADDED
            BAD_REQUEST, NOT_FOUND, UNPROCESSABLE_CONTENT -> AddFavoriteOutcome.REJECTED
            else -> throw DataException(response.status.toDataError())
        }
    }

    override suspend fun remove(userId: String, movieId: Int): Unit = safeApiCall {
        val response = client.delete("$apiUrl/users/$userId/favorites/$movieId")
        if (response.status.value != NOT_FOUND) response.requireSuccess()
    }

    private companion object {
        const val BAD_REQUEST = 400
        const val NOT_FOUND = 404
        const val CONFLICT = 409
        const val UNPROCESSABLE_CONTENT = 422
    }
}
