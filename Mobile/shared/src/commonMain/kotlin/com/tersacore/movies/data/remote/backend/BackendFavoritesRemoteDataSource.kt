package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.remote.requireSuccess
import com.tersacore.movies.data.remote.safeApiCall
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

/** Favorites stored by the Movies backend; 409 on add and 404 on remove count as success (idempotent sync). */
internal class BackendFavoritesRemoteDataSource(private val client: HttpClient, baseUrl: String) :
    FavoritesRemoteDataSource {
    private val apiUrl = "${baseUrl.trimEnd('/')}/api/v1"

    override suspend fun favorites(userId: String): List<RemoteFavorite> = safeApiCall {
        client.get("$apiUrl/users/$userId/favorites")
            .requireSuccess()
            .body<List<BackendFavoriteDto>>()
            .map(BackendMapper::favorite)
    }

    override suspend fun add(userId: String, movieId: Int): Unit = safeApiCall {
        val response = client.post("$apiUrl/users/$userId/favorites") {
            contentType(ContentType.Application.Json)
            setBody(AddFavoriteRequest(movieId))
        }
        if (response.status != HttpStatusCode.Conflict) response.requireSuccess()
    }

    override suspend fun remove(userId: String, movieId: Int): Unit = safeApiCall {
        val response = client.delete("$apiUrl/users/$userId/favorites/$movieId")
        if (response.status != HttpStatusCode.NotFound) response.requireSuccess()
    }
}
