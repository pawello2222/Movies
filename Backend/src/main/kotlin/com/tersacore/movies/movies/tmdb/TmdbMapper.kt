package com.tersacore.movies.movies.tmdb

import com.tersacore.movies.movies.MAX_PAGE
import com.tersacore.movies.movies.MAX_RESULTS
import com.tersacore.movies.movies.MovieDetails
import com.tersacore.movies.movies.MoviePage
import com.tersacore.movies.movies.MovieSummary
import com.tersacore.movies.movies.Trailer
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.slf4j.LoggerFactory

private const val YOUTUBE = "YouTube"

private val log = LoggerFactory.getLogger("com.tersacore.movies.movies.tmdb.TmdbMapper")

/** A YouTube video with everything needed to play it. */
private data class PlayableVideo(val name: String, val key: String, val type: String, val official: Boolean)

/** Trailer preference, best first: an official trailer, any trailer, then a teaser. */
private val trailerPreferences: List<(PlayableVideo) -> Boolean> = listOf(
    { it.type == "Trailer" && it.official },
    { it.type == "Trailer" },
    { it.type == "Teaser" },
)

/** Picks the best YouTube trailer. Videos without a key or type are skipped, so one bad entry can't fail details. */
internal fun selectTrailer(videos: List<TmdbVideo>): Trailer? {
    val candidates = videos.mapNotNull { it.toPlayable() }
    return trailerPreferences
        .firstNotNullOfOrNull { preference -> candidates.firstOrNull(preference) }
        ?.let { Trailer(name = it.name, site = YOUTUBE, key = it.key) }
}

private fun TmdbVideo.toPlayable(): PlayableVideo? {
    if (!site.equals(YOUTUBE, ignoreCase = true)) return null
    val key = key.nullIfBlank() ?: return null
    val type = type.nullIfBlank() ?: return null
    return PlayableVideo(name = name.nullIfBlank() ?: type, key = key, type = type, official = official == true)
}

/** TMDB stops at [MAX_PAGE] pages, so both totals are capped to what a client can actually page through. */
internal fun TmdbMoviePage.toDomain(): MoviePage = MoviePage(
    page = page,
    totalPages = (totalPages ?: 0).coerceIn(0, MAX_PAGE),
    totalResults = (totalResults ?: 0).coerceIn(0, MAX_RESULTS),
    results = results.map { it.toSummary() },
)

internal fun TmdbMovieFields.toSummary(): MovieSummary = MovieSummary(
    id = id,
    title = title,
    overview = overview.orEmpty(),
    releaseDate = parseReleaseDate(id, releaseDate),
    voteAverage = voteAverage ?: 0.0,
    voteCount = voteCount ?: 0,
    posterPath = posterPath.nullIfBlank(),
    backdropPath = backdropPath.nullIfBlank(),
)

internal fun TmdbMovieDetails.toDomain(): MovieDetails = MovieDetails(
    summary = toSummary(),
    runtime = runtime?.takeIf { it > 0 },
    genres = genres.mapNotNull { it.name.nullIfBlank() },
    tagline = tagline.nullIfBlank(),
    trailer = selectTrailer(videos?.results.orEmpty()),
)

/**
 * TMDB sends an empty string when a release date is unknown. A malformed date is treated as unknown too (and
 * logged), so one bad entry doesn't fail a whole list.
 */
private fun parseReleaseDate(movieId: Int, value: String?): LocalDate? {
    val date = value.nullIfBlank() ?: return null
    return try {
        LocalDate.parse(date)
    } catch (ex: DateTimeParseException) {
        log.warn("TMDB sent an invalid release date '{}' for movie {}: {}", date, movieId, ex.message)
        null
    }
}

private fun String?.nullIfBlank(): String? = this?.takeIf { it.isNotBlank() }
