package com.tersacore.movies.data.local.mapper

import com.tersacore.movies.data.local.SyncState
import com.tersacore.movies.data.local.db.Favorite
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate

internal val Favorite.syncState: SyncState get() = SyncState.from(sync_state)

internal fun Favorite.toDomainMovie(): Movie = Movie(
    id = movie_id.toInt(),
    title = title,
    overview = overview,
    releaseDate = ReleaseDate.parse(release_date),
    voteAverage = vote_average,
    voteCount = vote_count.toInt(),
    posterUrl = poster_url,
    backdropUrl = backdrop_url,
)

internal fun Favorite.toDomain(): FavoriteMovie = FavoriteMovie(movie = toDomainMovie(), addedAtEpochMillis = added_at)

internal fun Movie.toFavorite(addedAtEpochMillis: Long, syncState: SyncState): Favorite = Favorite(
    movie_id = id.toLong(),
    title = title,
    overview = overview,
    release_date = releaseDate?.isoString,
    vote_average = voteAverage,
    vote_count = voteCount.toLong(),
    poster_url = posterUrl,
    backdrop_url = backdropUrl,
    added_at = addedAtEpochMillis,
    sync_state = syncState.dbValue,
)
