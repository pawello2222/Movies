package com.tersacore.movies.data.remote.tmdb

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class TmdbPageDto(
    val page: Int,
    val results: List<TmdbMovieDto> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 0,
)

@Serializable
internal data class TmdbMovieDto(
    val id: Int,
    val title: String,
    val overview: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
)

@Serializable
internal data class TmdbDetailsDto(
    val id: Int,
    val title: String,
    val overview: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("vote_average") val voteAverage: Double = 0.0,
    @SerialName("vote_count") val voteCount: Int = 0,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val runtime: Int? = null,
    val genres: List<TmdbGenreDto> = emptyList(),
    val tagline: String? = null,
    val videos: TmdbVideosDto? = null,
)

@Serializable
internal data class TmdbGenreDto(val id: Int, val name: String)

@Serializable
internal data class TmdbVideosDto(val results: List<TmdbVideoDto> = emptyList())

@Serializable
internal data class TmdbVideoDto(
    val key: String,
    val name: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false,
)
