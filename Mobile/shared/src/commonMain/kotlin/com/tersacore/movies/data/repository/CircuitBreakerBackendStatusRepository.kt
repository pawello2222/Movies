package com.tersacore.movies.data.repository

import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.domain.repository.BackendStatusRepository
import kotlinx.coroutines.flow.StateFlow

/** Backend status as seen by the [BackendCircuitBreaker] that guards every backend request. */
internal class CircuitBreakerBackendStatusRepository(
    private val circuitBreaker: BackendCircuitBreaker,
    override val isConfigured: Boolean,
    private val requestSync: () -> Unit,
) : BackendStatusRepository {

    override val isHealthy: StateFlow<Boolean> = circuitBreaker.isBackendHealthy

    override fun retryNow() {
        circuitBreaker.resetCooldown()
        requestSync()
    }
}
