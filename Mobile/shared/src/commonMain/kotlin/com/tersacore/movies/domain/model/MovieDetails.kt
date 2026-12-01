package com.tersacore.movies.domain.model

/** Extra details that only a network fetch provides. */
data class MovieDetails(
    val movie: Movie,
    val runtimeMinutes: Int?,
    val genres: List<String>,
    val tagline: String?,
    val trailer: Trailer?,
)
