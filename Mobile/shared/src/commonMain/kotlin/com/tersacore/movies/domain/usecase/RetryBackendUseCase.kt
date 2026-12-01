package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.repository.BackendStatusRepository
import com.tersacore.movies.domain.repository.FavoritesRepository

/** "Check Again": end the backend's cool-down so the next request probes it, and retry favorites sync right away. */
internal class RetryBackendUseCase(
    private val backend: BackendStatusRepository,
    private val favorites: FavoritesRepository,
) {
    operator fun invoke() {
        backend.resetCooldown()
        favorites.requestSync()
    }
}
