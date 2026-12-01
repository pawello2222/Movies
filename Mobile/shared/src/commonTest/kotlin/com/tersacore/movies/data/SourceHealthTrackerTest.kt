package com.tersacore.movies.data

import com.tersacore.movies.data.remote.SourceHealthTracker
import com.tersacore.movies.support.TestClock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceHealthTrackerTest {
    private val clock = TestClock()
    private val tracker = SourceHealthTracker(clock, baseCooldownMillis = 1_000, maxCooldownMillis = 3_000)

    @Test
    fun cooldownDoublesAndIsCapped() {
        tracker.recordFailure()
        clock.advance(999)
        assertFalse(tracker.shouldTryBackend())
        clock.advance(1)
        assertTrue(tracker.shouldTryBackend())

        tracker.recordFailure()
        clock.advance(1_999)
        assertFalse(tracker.shouldTryBackend())
        clock.advance(1)
        assertTrue(tracker.shouldTryBackend())

        tracker.recordFailure()
        clock.advance(3_000)
        assertTrue(tracker.shouldTryBackend(), "4s would exceed the 3s cap")
    }

    @Test
    fun successClosesCircuitAndRestoresHealth() {
        tracker.recordFailure()
        tracker.recordSuccess()

        assertTrue(tracker.shouldTryBackend())
        assertTrue(tracker.isBackendHealthy.value)
    }

    @Test
    fun resetCooldownAllowsImmediateProbeButKeepsHealthUntilProven() {
        tracker.recordFailure()
        tracker.resetCooldown()

        assertTrue(tracker.shouldTryBackend())
        assertFalse(tracker.isBackendHealthy.value)
    }
}
