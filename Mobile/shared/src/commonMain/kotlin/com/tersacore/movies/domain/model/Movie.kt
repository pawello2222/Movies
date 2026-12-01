package com.tersacore.movies.domain.model

/** A movie as shown in lists and as the instant (offline-capable) part of the details screen. */
data class Movie(
    val id: Int,
    val title: String,
    val overview: String,
    val releaseDate: ReleaseDate?,
    val voteAverage: Double,
    val voteCount: Int,
    val posterUrl: String?,
    val backdropUrl: String?,
)
