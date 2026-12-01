package com.tersacore.movies.domain.usecase

import com.tersacore.movies.domain.model.AppHealth
import com.tersacore.movies.domain.repository.BackendStatusRepository
import com.tersacore.movies.domain.service.ConnectivityMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The app-wide status shown as a non-blocking indicator. Without a configured backend, TMDB is the intended source
 * rather than a degraded one, so the app reports [AppHealth.NORMAL] while online.
 */
internal class ObserveAppHealthUseCase(
    private val connectivity: ConnectivityMonitor,
    private val backend: BackendStatusRepository,
) {
    val current: AppHealth get() = health(connectivity.isOnline.value, backend.isHealthyNow)

    operator fun invoke(): Flow<AppHealth> =
        combine(connectivity.isOnline, backend.isHealthy, ::health).distinctUntilChanged()

    private fun health(isOnline: Boolean, isBackendHealthy: Boolean): AppHealth = when {
        !isOnline -> AppHealth.OFFLINE
        backend.isConfigured && !isBackendHealthy -> AppHealth.LIMITED
        else -> AppHealth.NORMAL
    }
}
