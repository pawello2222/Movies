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

    fun movie(dto: TmdbMovieDto): Movie = with(dto) {
        movieOf(id, title, overview, releaseDate, voteAverage, voteCount, posterPath, backdropPath)
    }

    fun details(dto: TmdbDetailsDto): MovieDetails = with(dto) {
        MovieDetails(
            movie = movieOf(id, title, overview, releaseDate, voteAverage, voteCount, posterPath, backdropPath),
            runtimeMinutes = runtime?.takeIf { it > 0 },
            genres = genres.map { it.name },
            tagline = tagline?.takeIf { it.isNotBlank() },
            trailer = bestTrailer(videos?.results.orEmpty()),
        )
    }

    /** Official YouTube trailer, then any YouTube trailer, then a YouTube teaser. */
    fun bestTrailer(videos: List<TmdbVideoDto>): Trailer? {
        val youtube = videos
            .filter { it.site.equals("YouTube", ignoreCase = true) }
            .mapNotNull { video -> Trailer.of(video.name, video.key)?.let { video to it } }
        return youtube.firstOrNull { (video, _) -> video.type == "Trailer" && video.official }?.second
            ?: youtube.firstOrNull { (video, _) -> video.type == "Trailer" }?.second
            ?: youtube.firstOrNull { (video, _) -> video.type == "Teaser" }?.second
    }

    private fun movieOf(
        id: Int,
        title: String,
        overview: String,
        releaseDate: String?,
        voteAverage: Double,
        voteCount: Int,
        posterPath: String?,
        backdropPath: String?,
    ) = Movie(
        id = id,
        title = title,
        overview = overview,
        releaseDate = ReleaseDate.parse(releaseDate),
        voteAverage = voteAverage,
        voteCount = voteCount,
        posterUrl = imageUrl(posterPath, "w500"),
        backdropUrl = imageUrl(backdropPath, "w1280"),
    )

    private fun imageUrl(path: String?, size: String): String? =
        path?.takeIf { it.isNotBlank() }?.let { "$IMAGE_BASE_URL$size$it" }
}
