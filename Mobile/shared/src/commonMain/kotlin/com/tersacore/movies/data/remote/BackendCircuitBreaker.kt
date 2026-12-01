package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * A circuit breaker for the backend.
 *
 * - **Closed:** every request tries the backend.
 * - **Open:** after an infrastructure failure the backend is skipped for a cool-down that doubles with each
 *   consecutive failure (capped). Further failures of requests already in flight don't escalate it.
 * - **Half-open:** once the cool-down ends, exactly one request probes the backend; the rest keep using the
 *   fallback until the probe answers (or its window lapses, e.g. because the probe was cancelled).
 */
internal class BackendCircuitBreaker(
    private val clock: Clock,
    private val baseCooldownMillis: Long = 30_000,
    private val maxCooldownMillis: Long = 5 * 60_000,
    private val probeWindowMillis: Long = 30_000,
) {
    private data class Circuit(
        val consecutiveFailures: Int = 0,
        val openUntilEpochMillis: Long = 0,
        val probeDeadlineEpochMillis: Long? = null,
    ) {
        val isClosed: Boolean get() = consecutiveFailures == 0
    }

    private val circuit = MutableStateFlow(Circuit())
    private val healthy = MutableStateFlow(true)

    /** `false` from the first failure until a request to the backend succeeds again. */
    val isBackendHealthy: StateFlow<Boolean> = healthy.asStateFlow()

    /** When the current cool-down ends (epoch millis), or `null` while the circuit is closed. */
    val cooldownEndsAt: Flow<Long?> =
        circuit.map { if (it.isClosed) null else it.openUntilEpochMillis }

    /** Whether this request may use the backend. In the half-open state only the first caller gets `true`. */
    fun shouldTryBackend(): Boolean {
        while (true) {
            val current = circuit.value
            if (current.isClosed) return true
            val now = clock.nowEpochMillis()
            if (now < current.openUntilEpochMillis) return false
            val probeInFlight = current.probeDeadlineEpochMillis?.let { now < it } ?: false
            if (probeInFlight) return false
            val probing = current.copy(probeDeadlineEpochMillis = now + probeWindowMillis)
            if (circuit.compareAndSet(current, probing)) return true
        }
    }

    /** Records a backend answer. Returns `true` when this recovered a previously unhealthy backend. */
    fun recordSuccess(): Boolean {
        circuit.value = Circuit()
        val wasHealthy = healthy.value
        healthy.value = true
        return !wasHealthy
    }

    fun recordFailure() {
        val now = clock.nowEpochMillis()
        while (true) {
            val current = circuit.value
            val isProbe = current.probeDeadlineEpochMillis != null
            // A request that started before the circuit opened failing now is the same outage, not a new one.
            if (!current.isClosed && !isProbe && now < current.openUntilEpochMillis) break
            val failures = current.consecutiveFailures + 1
            val shift = (failures - 1).coerceAtMost(MAX_SHIFT)
            val cooldown = (baseCooldownMillis shl shift).coerceAtMost(maxCooldownMillis)
            if (circuit.compareAndSet(current, Circuit(failures, now + cooldown))) break
        }
        healthy.value = false
    }

    /** Lets the next request probe the backend immediately ("Check Again", connectivity regained). */
    fun resetCooldown() {
        while (true) {
            val current = circuit.value
            if (current.isClosed) return
            val reset = current.copy(openUntilEpochMillis = 0, probeDeadlineEpochMillis = null)
            if (circuit.compareAndSet(current, reset)) return
        }
    }

    private companion object {
        const val MAX_SHIFT = 10
    }
}

/** Errors that mean "the backend is unhealthy", as opposed to a valid (if negative) answer. */
internal val DataError.tripsCircuit: Boolean
    get() = when (this) {
        DataError.Network, DataError.Timeout, DataError.Serialization, is DataError.Server -> true

        DataError.NotFound,
        DataError.Unauthorized,
        DataError.NotConfigured,
        DataError.Storage,
        is DataError.Client,
        is DataError.Unknown,
        -> false
    }
