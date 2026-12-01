package com.tersacore.movies.data.remote.backend

import kotlinx.serialization.Serializable

@Serializable
internal data class BackendPageDto(
    val page: Int,
    val totalPages: Int = 0,
    val results: List<BackendMovieDto> = emptyList(),
)

@Serializable
internal data class BackendMovieDto(
    val id: Int,
    val title: String,
    val overview: String = "",
    val releaseDate: String? = null,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
)

@Serializable
internal data class BackendDetailsDto(
    val id: Int,
    val title: String,
    val overview: String = "",
    val releaseDate: String? = null,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val runtime: Int? = null,
    val genres: List<String> = emptyList(),
    val tagline: String? = null,
    val trailer: BackendTrailerDto? = null,
)

@Serializable
internal data class BackendTrailerDto(val name: String = "", val site: String = "", val key: String)

@Serializable
internal data class BackendFavoriteDto(
    val movieId: Int,
    val title: String,
    val overview: String = "",
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val releaseDate: String? = null,
    val voteAverage: Double = 0.0,
    val voteCount: Int = 0,
    val addedAt: String? = null,
    /** `true` while the backend waits for TMDB to fill in the movie; the movie fields are placeholders until then. */
    val snapshotPending: Boolean = false,
)

@Serializable
internal data class AddFavoriteRequest(val movieId: Int)
