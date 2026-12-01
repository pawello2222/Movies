package com.tersacore.movies.data.remote.tmdb

import com.tersacore.movies.data.remote.MovieRemoteDataSource
import com.tersacore.movies.data.remote.requireSuccess
import com.tersacore.movies.data.remote.safeApiCall
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.parameter

/** Talks to TMDB directly; used as the fallback when the backend is unavailable. */
internal class TmdbMovieRemoteDataSource(
    private val client: HttpClient,
    private val accessToken: String,
    private val language: String,
    private val baseUrl: String = DEFAULT_BASE_URL,
) : MovieRemoteDataSource {

    override suspend fun moviePage(category: MovieCategory, page: Int): MoviePage = safeApiCall {
        val dto = client.get("$baseUrl/3/movie/${category.tmdbPath}") {
            bearerAuth(accessToken)
            parameter("language", language)
            parameter("page", page)
        }.requireSuccess().body<TmdbPageDto>()
        TmdbMapper.page(dto)
    }

    override suspend fun movieDetails(id: Int): MovieDetails = safeApiCall {
        val dto = client.get("$baseUrl/3/movie/$id") {
            bearerAuth(accessToken)
            parameter("language", language)
            parameter("append_to_response", "videos")
        }.requireSuccess().body<TmdbDetailsDto>()
        TmdbMapper.details(dto)
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.themoviedb.org"
    }
}

private val MovieCategory.tmdbPath: String
    get() = when (this) {
        MovieCategory.NOW_PLAYING -> "now_playing"
        MovieCategory.UPCOMING -> "upcoming"
        MovieCategory.TOP_RATED -> "top_rated"
    }
