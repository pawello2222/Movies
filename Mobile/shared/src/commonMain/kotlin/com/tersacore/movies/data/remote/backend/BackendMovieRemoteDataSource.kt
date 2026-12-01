package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.requireSuccess
import com.tersacore.movies.data.remote.safeApiCall
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** Catalog data from the Movies backend (`/api/v1`). */
internal class BackendMovieRemoteDataSource(
    private val client: HttpClient,
    baseUrl: String,
    private val language: String,
) : MovieRemoteDataSource {
    private val apiUrl = "${baseUrl.trimEnd('/')}/api/v1"

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage = safeApiCall {
        val dto = client.get("$apiUrl/movies") {
            parameter("category", category.name.lowercase())
            parameter("page", page)
            parameter("language", language)
        }.requireSuccess().body<BackendPageDto>()
        BackendMapper.page(dto)
    }

    override suspend fun movieDetails(id: Int): MovieDetails = safeApiCall {
        val dto = client.get("$apiUrl/movies/$id") {
            parameter("language", language)
        }.requireSuccess().body<BackendDetailsDto>()
        BackendMapper.details(dto)
    }
}
