package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.CachedListing
import com.tersacore.movies.support.TestClock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CheckListingFreshnessUseCaseTest {
    private val clock = TestClock()
    private val isFresh = CheckListingFreshnessUseCase(clock, maxAgeMillis = 1_000)
    private val listing = CachedListing(emptyList(), lastPage = 1, totalPages = 1, fetchedAtEpochMillis = clock.now)

    @Test
    fun freshUntilTheMaxAgeFollowingTheClock() {
        assertTrue(isFresh(listing))
        clock.advance(999)
        assertTrue(isFresh(listing))
        clock.advance(1)
        assertFalse(isFresh(listing))
    }

    @Test
    fun nothingCachedIsNeverFresh() {
        assertFalse(isFresh(null))
    }
}
