package com.tersacore.movies.data.remote.backend

import com.tersacore.movies.data.remote.RemoteFavorite
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer
import kotlin.time.Instant

internal object BackendMapper {
    fun page(dto: BackendPageDto): MoviePage = MoviePage(
        page = dto.page,
        totalPages = dto.totalPages,
        movies = dto.results.map(::movie),
    )

    fun movie(dto: BackendMovieDto): Movie = with(dto) {
        movieOf(id, title, overview, releaseDate, voteAverage, voteCount, posterUrl, backdropUrl)
    }

    fun details(dto: BackendDetailsDto): MovieDetails = with(dto) {
        MovieDetails(
            movie = movieOf(id, title, overview, releaseDate, voteAverage, voteCount, posterUrl, backdropUrl),
            runtimeMinutes = runtime?.takeIf { it > 0 },
            genres = genres,
            tagline = tagline?.takeIf { it.isNotBlank() },
            trailer = trailer
                ?.takeIf { it.site.equals("YouTube", ignoreCase = true) }
                ?.let { Trailer.of(name = it.name, key = it.key) },
        )
    }

    fun favorite(dto: BackendFavoriteDto): RemoteFavorite = RemoteFavorite(
        movieId = dto.movieId,
        title = dto.title,
        overview = dto.overview,
        posterUrl = dto.posterUrl,
        backdropUrl = dto.backdropUrl,
        releaseDate = dto.releaseDate,
        voteAverage = dto.voteAverage,
        voteCount = dto.voteCount,
        addedAtEpochMillis = dto.addedAt?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() },
        snapshotPending = dto.snapshotPending,
    )

    private fun movieOf(
        id: Int,
        title: String,
        overview: String,
        releaseDate: String?,
        voteAverage: Double,
        voteCount: Int,
        posterUrl: String?,
        backdropUrl: String?,
    ) = Movie(
        id = id,
        title = title,
        overview = overview,
        releaseDate = ReleaseDate.parse(releaseDate),
        voteAverage = voteAverage,
        voteCount = voteCount,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
    )
}
