package com.tersacore.movies.domain.repository

import kotlinx.coroutines.flow.StateFlow

/** Whether the Movies backend is configured and currently answering. */
internal interface BackendStatusRepository {
    val isConfigured: Boolean

    /** `false` after a backend failure until a request succeeds again. */
    val isHealthy: StateFlow<Boolean>

    /** Probes the backend on the next request and retries favorites sync ("Check Again"). */
    fun retryNow()
}
