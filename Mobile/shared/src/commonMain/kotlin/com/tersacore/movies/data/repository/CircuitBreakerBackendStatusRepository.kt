package com.tersacore.movies.data.repository

import com.tersacore.movies.data.remote.BackendCircuitBreaker
import com.tersacore.movies.domain.repository.BackendStatusRepository
import kotlinx.coroutines.flow.Flow

/** Backend status as seen by the [BackendCircuitBreaker] that guards every backend request. */
internal class CircuitBreakerBackendStatusRepository(
    private val circuitBreaker: BackendCircuitBreaker,
    override val isConfigured: Boolean,
) : BackendStatusRepository {

    override val isHealthy: Flow<Boolean> = circuitBreaker.isBackendHealthy

    override val isHealthyNow: Boolean get() = circuitBreaker.isHealthy

    override fun resetCooldown() = circuitBreaker.resetCooldown()
}
