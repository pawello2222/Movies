package com.tersacore.movies.data.remote

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.service.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * A circuit breaker for the backend.
 *
 * - **Closed:** every request tries the backend.
 * - **Open:** after an infrastructure failure the backend is skipped for a cool-down that doubles with each
 *   consecutive failure (capped). Further failures of requests already in flight don't escalate it.
 * - **Half-open:** once the cool-down ends, exactly one request probes the backend; the rest keep using the
 *   fallback until the probe answers (or its window lapses, e.g. because the probe was cancelled).
 *
 * The backend counts as healthy exactly while the circuit is closed.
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

    /** `false` from the first failure until the backend answers again. Emits the current value first. */
    val isBackendHealthy: Flow<Boolean> = circuit.map { it.isClosed }.distinctUntilChanged()

    /** The latest value of [isBackendHealthy]. */
    val isHealthy: Boolean get() = circuit.value.isClosed

    /** When the current cool-down ends (epoch millis), or `null` while the circuit is closed. */
    val cooldownEndsAt: Flow<Long?> =
        circuit.map { if (it.isClosed) null else it.openUntilEpochMillis }.distinctUntilChanged()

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
        val previous = circuit.value
        circuit.value = Circuit()
        return !previous.isClosed
    }

    fun recordFailure() {
        val now = clock.nowEpochMillis()
        while (true) {
            val current = circuit.value
            val isProbe = current.probeDeadlineEpochMillis != null
            // A request that started before the circuit opened failing now is the same outage, not a new one.
            if (!current.isClosed && !isProbe && now < current.openUntilEpochMillis) return
            val failures = current.consecutiveFailures + 1
            val shift = (failures - 1).coerceAtMost(MAX_SHIFT)
            val cooldown = (baseCooldownMillis shl shift).coerceAtMost(maxCooldownMillis)
            if (circuit.compareAndSet(current, Circuit(failures, now + cooldown))) return
        }
    }

    /**
     * Records what a failed backend request says about the backend's health: an outage opens the circuit, any other
     * answer proves the backend is up, and a failure that never reached it (e.g. local storage) only frees the probe
     * slot. Returns `true` when this recovered a previously unhealthy backend.
     */
    fun recordError(error: DataError): Boolean = when (error.healthSignal) {
        HealthSignal.UNHEALTHY -> {
            recordFailure()
            false
        }

        HealthSignal.ALIVE -> recordSuccess()

        HealthSignal.NONE -> {
            releaseProbe()
            false
        }
    }

    /** Lets another request probe right away when the current probe ended without telling anything about health. */
    fun releaseProbe() {
        while (true) {
            val current = circuit.value
            if (current.probeDeadlineEpochMillis == null) return
            if (circuit.compareAndSet(current, current.copy(probeDeadlineEpochMillis = null))) return
        }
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

/** What a failed backend request says about the backend's health. */
private enum class HealthSignal {
    /** The backend is down or broken (no answer, a timeout, a 5xx, a garbled body). */
    UNHEALTHY,

    /** The backend answered, even if negatively (401, 403, 404, 429, other 4xx). */
    ALIVE,

    /** The request failed before or apart from the backend (local storage, configuration, an unexpected error). */
    NONE,
}

private val DataError.healthSignal: HealthSignal
    get() = when (this) {
        DataError.Network, DataError.Timeout, DataError.Serialization, is DataError.Server -> HealthSignal.UNHEALTHY
        DataError.NotFound, DataError.Unauthorized, is DataError.Client -> HealthSignal.ALIVE
        DataError.NotConfigured, DataError.Storage, is DataError.Unknown -> HealthSignal.NONE
    }

/** Errors that mean "the backend is unhealthy", as opposed to a valid (if negative) answer. */
internal val DataError.tripsCircuit: Boolean get() = healthSignal == HealthSignal.UNHEALTHY
