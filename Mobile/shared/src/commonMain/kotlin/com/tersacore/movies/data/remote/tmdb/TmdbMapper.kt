package com.tersacore.movies.data.remote.tmdb

import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.MoviePage
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer

internal object TmdbMapper {
    /** TMDB refuses pages above 500 even when `total_pages` is larger. */
    const val MAX_PAGE = 500

    private const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p/"

    fun page(dto: TmdbPageDto): MoviePage = MoviePage(
        page = dto.page,
        totalPages = dto.totalPages.coerceAtMost(MAX_PAGE),
        movies = dto.results.map(::movie),
    )

    fun movie(dto: TmdbMovieDto): Movie = Movie(
        id = dto.id,
        title = dto.title,
        overview = dto.overview,
        releaseDate = ReleaseDate.parse(dto.releaseDate),
        voteAverage = dto.voteAverage,
        voteCount = dto.voteCount,
        posterUrl = imageUrl(dto.posterPath, "w500"),
        backdropUrl = imageUrl(dto.backdropPath, "w1280"),
    )

    fun details(dto: TmdbDetailsDto): MovieDetails = MovieDetails(
        movie = Movie(
            id = dto.id,
            title = dto.title,
            overview = dto.overview,
            releaseDate = ReleaseDate.parse(dto.releaseDate),
            voteAverage = dto.voteAverage,
            voteCount = dto.voteCount,
            posterUrl = imageUrl(dto.posterPath, "w500"),
            backdropUrl = imageUrl(dto.backdropPath, "w1280"),
        ),
        runtimeMinutes = dto.runtime?.takeIf { it > 0 },
        genres = dto.genres.map { it.name },
        tagline = dto.tagline?.takeIf { it.isNotBlank() },
        trailer = bestTrailer(dto.videos?.results.orEmpty()),
    )

    /** Official YouTube trailer, then any YouTube trailer, then a YouTube teaser. */
    fun bestTrailer(videos: List<TmdbVideoDto>): Trailer? {
        val youtube = videos.filter { it.site.equals("YouTube", ignoreCase = true) && it.key.isNotBlank() }
        val pick = youtube.firstOrNull { it.type == "Trailer" && it.official }
            ?: youtube.firstOrNull { it.type == "Trailer" }
            ?: youtube.firstOrNull { it.type == "Teaser" }
        return pick?.let { Trailer(name = it.name, youtubeKey = it.key) }
    }

    private fun imageUrl(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_URL$size$it" }
}
