package com.tersacore.movies.data.local.mapper

import com.tersacore.movies.data.local.db.Cached_movie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate

internal fun Cached_movie.toDomain(): Movie = Movie(
    id = id.toInt(),
    title = title,
    overview = overview,
    releaseDate = ReleaseDate.parse(release_date),
    voteAverage = vote_average,
    voteCount = vote_count.toInt(),
    posterUrl = poster_url,
    backdropUrl = backdrop_url,
)

internal fun Movie.toCachedMovie(): Cached_movie = Cached_movie(
    id = id.toLong(),
    title = title,
    overview = overview,
    release_date = releaseDate?.isoString,
    vote_average = voteAverage,
    vote_count = voteCount.toLong(),
    poster_url = posterUrl,
    backdrop_url = backdropUrl,
)
