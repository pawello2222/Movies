package com.tersacore.movies.data.local

import com.tersacore.movies.data.local.db.Cached_movie
import com.tersacore.movies.data.local.db.Favorite
import com.tersacore.movies.domain.model.FavoriteMovie
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.ReleaseDate

internal enum class SyncState(val dbValue: String) {
    SYNCED("synced"),
    PENDING_ADD("pending_add"),
    PENDING_DELETE("pending_delete"),

    /** The backend rejected it permanently (e.g. unknown movie); kept on device and never re-sent. */
    LOCAL_ONLY("local_only"),
    ;

    companion object {
        /** The schema's CHECK constraint rules out other values; an unknown one is treated as never-to-sync. */
        fun from(dbValue: String): SyncState = entries.firstOrNull { it.dbValue == dbValue } ?: LOCAL_ONLY
    }
}

internal fun Cached_movie.toDomain(): Movie =
    movieOf(id, title, overview, release_date, vote_average, vote_count, poster_url, backdrop_url)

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

internal fun Favorite.toDomainMovie(): Movie =
    movieOf(movie_id, title, overview, release_date, vote_average, vote_count, poster_url, backdrop_url)

internal fun Favorite.toDomain(): FavoriteMovie = FavoriteMovie(movie = toDomainMovie(), addedAtEpochMillis = added_at)

internal val Favorite.syncState: SyncState get() = SyncState.from(sync_state)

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

private fun movieOf(
    id: Long,
    title: String,
    overview: String,
    releaseDate: String?,
    voteAverage: Double,
    voteCount: Long,
    posterUrl: String?,
    backdropUrl: String?,
) = Movie(
    id = id.toInt(),
    title = title,
    overview = overview,
    releaseDate = ReleaseDate.parse(releaseDate),
    voteAverage = voteAverage,
    voteCount = voteCount.toInt(),
    posterUrl = posterUrl,
    backdropUrl = backdropUrl,
)
