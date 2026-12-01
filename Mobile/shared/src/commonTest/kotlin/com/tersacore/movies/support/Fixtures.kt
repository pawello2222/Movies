package com.tersacore.movies.support

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer
import com.tersacore.movies.domain.service.Clock

fun movie(id: Int, title: String = "Movie $id") = Movie(
    id = id,
    title = title,
    overview = "Overview $id",
    releaseDate = ReleaseDate(2026, 1, id.coerceIn(1, 28)),
    voteAverage = 7.5,
    voteCount = 100,
    posterUrl = "https://image.tmdb.org/t/p/w500/$id.jpg",
    backdropUrl = null,
)

fun page(page: Int, totalPages: Int, vararg ids: Int) = MoviePage(page, totalPages, ids.map { movie(it) })

fun details(id: Int) = MovieDetails(
    movie = movie(id),
    runtimeMinutes = 120,
    genres = listOf("Drama"),
    tagline = "Tagline $id",
    trailer = Trailer.of("Official Trailer", "key${id}abc"),
)

internal class TestClock(var now: Long = 1_000_000L, var today: ReleaseDate = ReleaseDate(2026, 6, 1)) : Clock {
    override fun nowEpochMillis(): Long = now

    override fun today(): ReleaseDate = today

    fun advance(millis: Long) {
        now += millis
    }
}
