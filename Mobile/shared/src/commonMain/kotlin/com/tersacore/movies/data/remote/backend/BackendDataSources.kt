package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.FavoritesRemoteDataSource
import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.data.remote.remoteCall
import com.tersacore.movies.data.remote.requireSuccess
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType

/** Catalog data from the Movies backend (`/api/v1`). */
internal class BackendMovieDataSource(
    private val client: HttpClient,
    baseUrl: String,
    private val language: String,
) : MovieRemoteDataSource {
    private val apiUrl = "${baseUrl.trimEnd('/')}/api/v1"

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage = remoteCall {
        val dto = client.get("$apiUrl/movies") {
            parameter("category", category.name.lowercase())
            parameter("page", page)
            parameter("language", language)
        }.requireSuccess().body<BackendPageDto>()
        BackendMapper.page(dto)
    }

    override suspend fun movieDetails(id: Int): MovieDetails = remoteCall {
        val dto = client.get("$apiUrl/movies/$id") {
            parameter("language", language)
        }.requireSuccess().body<BackendDetailsDto>()
        BackendMapper.details(dto)
    }
}

/** Favorites stored by the Movies backend; 409 on add and 404 on remove count as success (idempotent sync). */
internal class BackendFavoritesDataSource(
    private val client: HttpClient,
    baseUrl: String,
) : FavoritesRemoteDataSource {
    private val apiUrl = "${baseUrl.trimEnd('/')}/api/v1"

    override suspend fun favorites(userId: String): List<RemoteFavorite> = remoteCall {
        client.get("$apiUrl/users/$userId/favorites")
            .requireSuccess()
            .body<List<BackendFavoriteDto>>()
            .map(BackendMapper::favorite)
    }

    override suspend fun add(userId: String, movieId: Int): Unit = remoteCall {
        val response = client.post("$apiUrl/users/$userId/favorites") {
            contentType(ContentType.Application.Json)
            setBody(AddFavoriteRequest(movieId))
        }
        if (response.status != HttpStatusCode.Conflict) response.requireSuccess()
    }

    override suspend fun remove(userId: String, movieId: Int): Unit = remoteCall {
        val response = client.delete("$apiUrl/users/$userId/favorites/$movieId")
        if (response.status != HttpStatusCode.NotFound) response.requireSuccess()
    }
}
