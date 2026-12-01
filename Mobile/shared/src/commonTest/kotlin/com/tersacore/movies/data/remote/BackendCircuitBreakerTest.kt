package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.support.TestClock
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackendCircuitBreakerTest {
    private val clock = TestClock()
    private val tracker = BackendCircuitBreaker(
        clock,
        baseCooldownMillis = 1_000,
        maxCooldownMillis = 3_000,
        probeWindowMillis = 500,
    )

    /** Fails the half-open probe once the current cool-down has elapsed. */
    private fun failProbeAfter(cooldown: Long) {
        clock.advance(cooldown)
        assertTrue(tracker.shouldTryBackend())
        tracker.recordFailure()
    }

    @Test
    fun cooldownDoublesAndIsCapped() {
        tracker.recordFailure()
        clock.advance(999)
        assertFalse(tracker.shouldTryBackend())

        failProbeAfter(1)
        clock.advance(1_999)
        assertFalse(tracker.shouldTryBackend())

        failProbeAfter(1)
        clock.advance(2_999)
        assertFalse(tracker.shouldTryBackend(), "the third cool-down is 3 s (4 s capped)")
        clock.advance(1)
        assertTrue(tracker.shouldTryBackend())
    }

    @Test
    fun failuresOfRequestsAlreadyInFlightDontEscalate() {
        repeat(3) { tracker.recordFailure() }

        clock.advance(1_000)

        assertTrue(tracker.shouldTryBackend(), "still the first 1 s cool-down")
    }

    @Test
    fun halfOpenAllowsOneProbeAtATime() {
        tracker.recordFailure()
        clock.advance(1_000)

        assertTrue(tracker.shouldTryBackend())
        assertFalse(tracker.shouldTryBackend(), "a second request waits for the probe")

        clock.advance(500)
        assertTrue(tracker.shouldTryBackend(), "a lapsed probe (e.g. cancelled) lets another through")
    }

    @Test
    fun successClosesCircuitAndReportsRecovery() {
        tracker.recordFailure()

        assertTrue(tracker.recordSuccess())
        assertFalse(tracker.recordSuccess(), "already healthy")
        assertTrue(tracker.shouldTryBackend())
        assertTrue(tracker.isHealthy)
    }

    @Test
    fun resetCooldownAllowsImmediateProbeButKeepsHealthUntilProven() {
        tracker.recordFailure()
        tracker.resetCooldown()

        assertTrue(tracker.shouldTryBackend())
        assertFalse(tracker.isHealthy)
    }

    @Test
    fun anAnswerToAProbeClosesTheCircuit() {
        tracker.recordFailure()
        clock.advance(1_000)
        assertTrue(tracker.shouldTryBackend())

        assertTrue(tracker.recordError(DataError.Client(429)), "the backend answered, so it recovered")
        assertTrue(tracker.isHealthy)
    }

    @Test
    fun aProbeThatNeverReachedTheBackendFreesTheSlot() {
        tracker.recordFailure()
        clock.advance(1_000)
        assertTrue(tracker.shouldTryBackend())

        assertFalse(tracker.recordError(DataError.Storage))

        assertFalse(tracker.isHealthy)
        assertTrue(tracker.shouldTryBackend(), "another request may probe right away")
    }

    @Test
    fun healthFollowsTheCircuit() {
        tracker.recordError(DataError.Timeout)
        assertFalse(tracker.isHealthy)

        tracker.recordSuccess()
        assertTrue(tracker.isHealthy)
    }
}
