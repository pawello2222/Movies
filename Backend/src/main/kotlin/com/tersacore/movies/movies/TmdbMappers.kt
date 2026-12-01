package com.tersacore.movies.movies

import java.time.LocalDate

private const val YOUTUBE = "YouTube"

/** Trailer preference, best first: an official trailer, any trailer, then a teaser. Only YouTube videos qualify. */
private val trailerPreferences: List<(TmdbVideo) -> Boolean> = listOf(
    { it.type == "Trailer" && it.official },
    { it.type == "Trailer" },
    { it.type == "Teaser" },
)

internal fun selectTrailer(videos: List<TmdbVideo>): Trailer? {
    val candidates = videos.filter { it.site.equals(YOUTUBE, ignoreCase = true) && it.key.isNotBlank() }
    return trailerPreferences
        .firstNotNullOfOrNull { preference -> candidates.firstOrNull(preference) }
        ?.let { Trailer(name = it.name, site = YOUTUBE, key = it.key) }
}

internal fun TmdbMoviePage.toDomain(): MoviePage =
    MoviePage(
        page = page,
        totalPages = totalPages.coerceAtMost(MAX_PAGE),
        totalResults = totalResults,
        results = results.map { it.toDomain() },
    )

internal fun TmdbMovie.toDomain(): MovieSummary =
    MovieSummary(
        id = id,
        title = title,
        overview = overview.orEmpty(),
        releaseDate = parseReleaseDate(releaseDate),
        voteAverage = voteAverage,
        voteCount = voteCount,
        posterPath = posterPath.nullIfBlank(),
        backdropPath = backdropPath.nullIfBlank(),
    )

internal fun TmdbMovieDetails.toDomain(): MovieDetails =
    MovieDetails(
        summary = MovieSummary(
            id = id,
            title = title,
            overview = overview.orEmpty(),
            releaseDate = parseReleaseDate(releaseDate),
            voteAverage = voteAverage,
            voteCount = voteCount,
            posterPath = posterPath.nullIfBlank(),
            backdropPath = backdropPath.nullIfBlank(),
        ),
        runtime = runtime?.takeIf { it > 0 },
        genres = genres.map { it.name },
        tagline = tagline.nullIfBlank(),
        trailer = selectTrailer(videos?.results.orEmpty()),
    )

/** TMDB sends an empty string when a release date is unknown. */
private fun parseReleaseDate(value: String?): LocalDate? = value.nullIfBlank()?.let(LocalDate::parse)

private fun String?.nullIfBlank(): String? = this?.takeIf { it.isNotBlank() }
