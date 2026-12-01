package com.tersacore.movies.presentation.appstatus

import com.tersacore.movies.domain.service.ErrorReporter
import com.tersacore.movies.domain.usecase.ObserveAppHealthUseCase
import com.tersacore.movies.domain.usecase.RetryBackendUseCase
import com.tersacore.movies.presentation.mvi.StoreCore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/** MVI store for the app-wide, non-blocking offline / limited-mode indicator. */
class AppStatusStore internal constructor(
    private val observeAppHealth: ObserveAppHealthUseCase,
    private val retryBackend: RetryBackendUseCase,
    errorReporter: ErrorReporter,
    dispatcher: CoroutineDispatcher,
) {
    private val core = StoreCore(
        initialState = AppStatusState(observeAppHealth.current),
        dispatcher = dispatcher,
        errorReporter = errorReporter,
        reducer = AppStatusReducer::reduce,
    )

    val state: StateFlow<AppStatusState> = core.state

    /** Starts observing connectivity and backend health. Idempotent. */
    fun start() = core.startOnce {
        observeAppHealth()
            .onEach { core.mutate(AppStatusMutation.HealthChanged(it)) }
            .launchIn(core.scope)
    }

    fun dispatch(intent: AppStatusIntent) {
        when (intent) {
            AppStatusIntent.CheckAgain -> retryBackend()
        }
    }

    fun close() = core.close()
}
