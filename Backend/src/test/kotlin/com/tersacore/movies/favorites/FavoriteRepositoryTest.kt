package com.tersacore.movies.favorites

import com.tersacore.movies.support.TestcontainersConfiguration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatExceptionOfType
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase
import org.springframework.context.annotation.Import
import org.springframework.dao.DuplicateKeyException

@DataJdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration::class)
class FavoriteRepositoryTest(@Autowired private val repository: FavoriteRepository) {

    private val userId = UUID.randomUUID()

    @Test
    fun `inserts and reads a favorite`() {
        val favorite = favorite(movieId = 550, createdAt = Instant.parse("2026-12-01T10:15:30.123456Z"))

        repository.insert(favorite)

        assertThat(repository.findById(favorite.id)).isEqualTo(favorite)
        assertThat(repository.existsById(favorite.id)).isTrue()
        assertThat(repository.existsById(FavoriteId(UUID.randomUUID(), 550))).isFalse()
    }

    @Test
    fun `keeps nullable snapshot fields`() {
        val favorite = favorite(movieId = 1).let {
            it.copy(snapshot = it.snapshot?.copy(posterPath = null, backdropPath = null, releaseDate = null))
        }

        repository.insert(favorite)

        assertThat(repository.findById(favorite.id)).isEqualTo(favorite)
    }

    @Test
    fun `stores and reads a pending snapshot as null`() {
        val pending = favorite(movieId = 1).copy(snapshot = null)

        repository.insert(pending)

        assertThat(repository.findById(pending.id)).isEqualTo(pending)
        assertThat(repository.findAllByUserIdNewestFirst(userId)).containsExactly(pending)
    }

    @Test
    fun `lists movies with pending snapshots once each, waiting longest first, up to the limit`() {
        val otherUser = UUID.randomUUID()
        repository.insert(pending(userId, movieId = 7, Instant.parse("2026-01-03T00:00:00Z")))
        repository.insert(pending(otherUser, movieId = 7, Instant.parse("2026-01-01T00:00:00Z")))
        repository.insert(pending(userId, movieId = 8, Instant.parse("2026-01-02T00:00:00Z")))
        repository.insert(pending(userId, movieId = 9, Instant.parse("2026-01-04T00:00:00Z")))
        repository.insert(favorite(movieId = 10, createdAt = Instant.parse("2025-01-01T00:00:00Z")))

        assertThat(repository.findMovieIdsWithPendingSnapshot(10)).containsExactly(7, 8, 9)
        assertThat(repository.findMovieIdsWithPendingSnapshot(2)).containsExactly(7, 8)
    }

    @Test
    fun `fills only pending snapshots of the movie, for every user`() {
        val otherUser = UUID.randomUUID()
        val complete = favorite(movieId = 7).let { it.copy(id = FavoriteId(UUID.randomUUID(), 7)) }
        repository.insert(pending(userId, movieId = 7))
        repository.insert(pending(otherUser, movieId = 7))
        repository.insert(pending(userId, movieId = 8))
        repository.insert(complete)
        val snapshot = snapshot(7).copy(title = "Filled", posterPath = null)

        val filled = with(snapshot) {
            repository.fillPendingSnapshots(
                7,
                title,
                overview,
                posterPath,
                backdropPath,
                releaseDate,
                voteAverage,
                voteCount,
            )
        }

        assertThat(filled).isEqualTo(2)
        assertThat(repository.findById(FavoriteId(userId, 7))?.snapshot).isEqualTo(snapshot)
        assertThat(repository.findById(FavoriteId(otherUser, 7))?.snapshot).isEqualTo(snapshot)
        assertThat(repository.findById(FavoriteId(userId, 8))?.snapshot).isNull()
        assertThat(repository.findById(complete.id)).isEqualTo(complete)
    }

    @Test
    fun `deletes only pending favorites of the movie`() {
        val complete = favorite(movieId = 7).let { it.copy(id = FavoriteId(UUID.randomUUID(), 7)) }
        repository.insert(pending(userId, movieId = 7))
        repository.insert(pending(userId, movieId = 8))
        repository.insert(complete)

        assertThat(repository.deletePendingSnapshots(7)).isEqualTo(1)
        assertThat(repository.existsById(FavoriteId(userId, 7))).isFalse()
        assertThat(repository.existsById(FavoriteId(userId, 8))).isTrue()
        assertThat(repository.existsById(complete.id)).isTrue()
    }

    @Test
    fun `lists a user's favorites newest first`() {
        val older = favorite(movieId = 1, createdAt = Instant.parse("2026-01-01T00:00:00Z"))
        val newest = favorite(movieId = 2, createdAt = Instant.parse("2026-03-01T00:00:00Z"))
        val middle = favorite(movieId = 3, createdAt = Instant.parse("2026-02-01T00:00:00Z"))
        val otherUser = favorite(movieId = 4).copy(id = FavoriteId(UUID.randomUUID(), 4))
        listOf(older, newest, middle, otherUser).forEach(repository::insert)

        assertThat(repository.findAllByUserIdNewestFirst(userId)).containsExactly(newest, middle, older)
    }

    @Test
    fun `deletes only the matching favorite`() {
        repository.insert(favorite(movieId = 1))
        repository.insert(favorite(movieId = 2))

        assertThat(repository.deleteByUserIdAndMovieId(userId, 1)).isTrue()
        assertThat(repository.deleteByUserIdAndMovieId(userId, 1)).isFalse()
        assertThat(repository.findAllByUserIdNewestFirst(userId).map { it.id.movieId }).containsExactly(2)
    }

    @Test
    fun `primary key rejects a duplicate favorite`() {
        repository.insert(favorite(movieId = 550))

        assertThatExceptionOfType(DuplicateKeyException::class.java)
            .isThrownBy { repository.insert(favorite(movieId = 550).copy(snapshot = null)) }
    }

    private fun favorite(movieId: Int, createdAt: Instant = Instant.parse("2026-12-01T10:00:00Z")) =
        Favorite(id = FavoriteId(userId, movieId), snapshot = snapshot(movieId), createdAt = createdAt)

    private fun pending(user: UUID, movieId: Int, createdAt: Instant = Instant.parse("2026-12-01T10:00:00Z")) =
        Favorite(id = FavoriteId(user, movieId), snapshot = null, createdAt = createdAt)

    private fun snapshot(movieId: Int) = MovieSnapshot(
        title = "Movie $movieId",
        overview = "Overview of movie $movieId",
        posterPath = "/poster-$movieId.jpg",
        backdropPath = "/backdrop-$movieId.jpg",
        releaseDate = LocalDate.of(1999, 10, 15),
        voteAverage = 8.4,
        voteCount = 1234,
    )
}
