package com.tersacore.movies.presentation.preview

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.model.Movie
import com.tersacore.movies.domain.model.MovieCategory
import com.tersacore.movies.domain.model.MovieDetails
import com.tersacore.movies.domain.model.ReleaseDate
import com.tersacore.movies.domain.model.Trailer
import com.tersacore.movies.presentation.favorites.FavoriteItem
import com.tersacore.movies.presentation.favorites.FavoritesState
import com.tersacore.movies.presentation.favorites.FavoritesStatus
import com.tersacore.movies.presentation.moviedetails.DetailsStatus
import com.tersacore.movies.presentation.moviedetails.MovieDetailsState
import com.tersacore.movies.presentation.movielist.ListStatus
import com.tersacore.movies.presentation.movielist.MovieListItem
import com.tersacore.movies.presentation.movielist.MovieListState

/**
 * Deterministic screen states for previews and snapshot tests on every platform, built from one set of movies so
 * iOS and Android render exactly the same cases. Snapshot tests pass the recorded demo movies
 * (`MoviesTests/Fixtures/demo-movies.json`); [placeholder] needs no data.
 *
 * It lives in `commonMain` (not a test source set) on purpose: SwiftUI previews run inside the app target and the
 * iOS snapshot tests link the app's `Shared` framework, so both can only reach what the shipping framework exports.
 * It holds no logic and no dependencies, so the cost is a few kilobytes of code. Release status is computed against
 * the fixed [REFERENCE_DAY] rather than today's date, so the rendered states never change with the calendar.
 */
class PreviewFixtures(
    /** At least six released movies; the second and fifth are favorites. */
    private val nowPlaying: List<Movie>,
    /** The Upcoming category; most have release dates after [REFERENCE_DAY]. */
    private val upcoming: List<Movie>,
    private val details: MovieDetails,
) {
    init {
        require(nowPlaying.size >= MIN_NOW_PLAYING) { "PreviewFixtures needs at least $MIN_NOW_PLAYING movies" }
        require(upcoming.isNotEmpty()) { "PreviewFixtures needs at least one upcoming movie" }
    }

    private val favoriteIds = setOf(nowPlaying[1].id, nowPlaying[4].id)

    private fun isUnreleased(movie: Movie) = movie.isUnreleased(REFERENCE_DAY)

    private fun items(movies: List<Movie>) =
        movies.map { MovieListItem(it, isFavorite = it.id in favoriteIds, isUnreleased = isUnreleased(it)) }

    // MARK: Movie list

    fun listLoading(): MovieListState = MovieListState(status = ListStatus.LoadingFirstPage)

    fun listLoaded(): MovieListState = MovieListState(
        category = MovieCategory.NOW_PLAYING,
        items = items(nowPlaying),
        status = ListStatus.Idle,
        loadedPage = 1,
        totalPages = 5,
    )

    fun listUpcoming(): MovieListState = listLoaded().copy(category = MovieCategory.UPCOMING, items = items(upcoming))

    fun listLoadingNextPage(): MovieListState = listLoaded().copy(status = ListStatus.LoadingNextPage)

    fun listNextPageFailed(): MovieListState = listLoaded().copy(status = ListStatus.NextPageFailed(DataError.Timeout))

    /** Cached items after a failed refresh; [isOffline] says whether the device is offline as well. */
    fun listShowingCachedContent(isOffline: Boolean = false): MovieListState = listLoaded().copy(
        refreshError = if (isOffline) DataError.Network else DataError.Timeout,
        isOffline = isOffline,
    )

    fun listEmpty(category: MovieCategory = MovieCategory.UPCOMING): MovieListState =
        MovieListState(category = category, status = ListStatus.Idle, loadedPage = 1, totalPages = 1)

    fun listFailed(error: DataError = DataError.Network, isOffline: Boolean = false): MovieListState =
        MovieListState(status = ListStatus.FirstPageFailed(error), isOffline = isOffline)

    // MARK: Details

    fun detailsLoading(): MovieDetailsState = MovieDetailsState(
        movieId = details.movie.id,
        snapshot = details.movie,
        isUnreleased = isUnreleased(details.movie),
    )

    fun detailsLoaded(): MovieDetailsState =
        detailsLoading().copy(status = DetailsStatus.Loaded(details), isFavorite = true)

    fun detailsFailed(): MovieDetailsState = detailsLoading().copy(status = DetailsStatus.Failed(DataError.Network))

    // MARK: Favorites

    fun favoritesEmpty(): FavoritesState = FavoritesState(FavoritesStatus.Loaded(emptyList()))

    fun favoritesList(): FavoritesState = FavoritesState(
        FavoritesStatus.Loaded(
            listOf(nowPlaying[1], nowPlaying[4], upcoming.first()).mapIndexed { index, movie ->
                FavoriteItem(movie, addedAtEpochMillis = 1_000L - index, isUnreleased = isUnreleased(movie))
            },
        ),
    )

    fun favoritesFailed(): FavoritesState = FavoritesState(FavoritesStatus.Failed(DataError.Storage))

    companion object {
        private const val MIN_NOW_PLAYING = 6

        /** The "today" release status is computed against: the day the demo data was recorded. */
        private val REFERENCE_DAY = ReleaseDate(2026, 12, 1)

        /** Generated movies with `preview://poster/<id>` art, for previews that have no recorded data at hand. */
        val placeholder: PreviewFixtures by lazy {
            val released = (0 until MIN_NOW_PLAYING).map {
                placeholderMovie(
                    it,
                    ReleaseDate(
                        2024 + it % 3,
                        3 + it,
                        1 + it,
                    ),
                )
            }
            val upcoming = (0 until 4).map { placeholderMovie(MIN_NOW_PLAYING + it, ReleaseDate(2031, 2 + it, 12)) }
            PreviewFixtures(
                nowPlaying = released,
                upcoming = upcoming,
                details = MovieDetails(
                    movie = released.first(),
                    runtimeMinutes = 128,
                    genres = listOf("Drama", "Mystery"),
                    tagline = null,
                    trailer = Trailer.of("Official Trailer", "previewKey01"),
                ),
            )
        }

        private val placeholderTitles = listOf(
            "The Long Tide", "Ember & Ash", "Northlight", "Saltwater Kings", "A Quiet Orbit",
            "Copper Valley", "Paper Lanterns", "The Last Ferry", "Glass Harbour", "Night Train",
        )

        private fun placeholderMovie(index: Int, releaseDate: ReleaseDate) = Movie(
            id = index + 1,
            title = placeholderTitles[index % placeholderTitles.size],
            overview = "A lighthouse keeper's daughter returns to the island she fled, only to find the tide " +
                "has been keeping her secrets.",
            releaseDate = releaseDate,
            voteAverage = 6.4 + (index % 6) * 0.3,
            voteCount = 1200 + index * 211,
            posterUrl = "preview://poster/${index + 1}",
            backdropUrl = null,
        )
    }
}
