package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.repository.BackendStatusRepository

/** "Check Again": probe the backend right away and retry favorites sync. */
internal class RetryBackendUseCase(private val backend: BackendStatusRepository) {
    operator fun invoke() = backend.retryNow()
}
