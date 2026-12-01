package com.tersacore.movies.data.remote

import com.tersacore.movies.platform.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A circuit breaker for the backend. After an infrastructure failure the backend is skipped for a cool-down that
 * doubles with each consecutive failure (capped); the first request after the cool-down probes it again.
 */
class SourceHealthTracker internal constructor(
    private val clock: Clock,
    private val baseCooldownMillis: Long = 30_000,
    private val maxCooldownMillis: Long = 5 * 60_000,
) {
    private data class Circuit(val consecutiveFailures: Int = 0, val openUntilEpochMillis: Long = 0)

    private val circuit = MutableStateFlow(Circuit())
    private val healthy = MutableStateFlow(true)

    /** `false` from the first failure until a request to the backend succeeds again. */
    val isBackendHealthy: StateFlow<Boolean> = healthy.asStateFlow()

    /** Whether the backend should be tried now (closed circuit, or cool-down elapsed). */
    fun shouldTryBackend(): Boolean = clock.nowEpochMillis() >= circuit.value.openUntilEpochMillis

    fun recordSuccess() {
        circuit.value = Circuit()
        healthy.value = true
    }

    fun recordFailure() {
        circuit.update { current ->
            val failures = current.consecutiveFailures + 1
            val cooldown = (baseCooldownMillis shl (failures - 1).coerceAtMost(MAX_SHIFT)).coerceAtMost(maxCooldownMillis)
            Circuit(failures, clock.nowEpochMillis() + cooldown)
        }
        healthy.value = false
    }

    /** Lets the next request probe the backend immediately ("Check Again"). Health stays as is until it answers. */
    fun resetCooldown() {
        circuit.update { it.copy(openUntilEpochMillis = 0) }
    }

    private companion object {
        const val MAX_SHIFT = 10
    }
}
