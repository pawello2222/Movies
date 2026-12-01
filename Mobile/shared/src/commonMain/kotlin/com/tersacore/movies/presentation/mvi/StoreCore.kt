package com.tersacore.movies.presentation.mvi

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.domain.service.ErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The MVI loop shared by every store: side effects produce mutations, and a pure [reducer] folds each mutation into
 * new immutable state. Stores own a `StoreCore` (composition keeps their public API concrete for Swift).
 *
 * Work starts only in [startOnce], not at construction, so a store that SwiftUI creates and discards during a
 * re-render costs nothing.
 */
internal class StoreCore<State : Any, Mutation : Any>(
    initialState: State,
    dispatcher: CoroutineDispatcher,
    val errorReporter: ErrorReporter,
    private val reducer: (State, Mutation) -> State,
) {
    // Stores turn failures into state (see `attempt`), so this is only the last line of defence: on Kotlin/Native an
    // exception escaping a coroutine would otherwise terminate the app. It still gets reported.
    private val lastResort = CoroutineExceptionHandler { _, throwable ->
        errorReporter.report("store.uncaught", DataError.Unknown(throwable.message), throwable)
    }

    val scope = CoroutineScope(SupervisorJob() + dispatcher + lastResort)

    private val mutableState = MutableStateFlow(initialState)
    val state: StateFlow<State> = mutableState.asStateFlow()

    val currentState: State get() = mutableState.value

    private var isStarted = false

    fun startOnce(block: () -> Unit) {
        if (isStarted) return
        isStarted = true
        block()
    }

    fun mutate(mutation: Mutation) {
        mutableState.update { reducer(it, mutation) }
    }

    /**
     * Runs [block], handing any failure to [onFailure] as a [DataError] so it becomes state. A [DataException] keeps
     * its error; any other exception is a bug, so it is reported and surfaces as [DataError.Unknown] rather than
     * leaving the screen stuck. Cancellation propagates.
     */
    suspend fun attempt(operation: String, onFailure: suspend (DataError) -> Unit, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: DataException) {
            onFailure(e.error)
        } catch (e: Exception) {
            val error = DataError.Unknown(e.message)
            errorReporter.report(operation, error, e)
            onFailure(error)
        }
    }

    /**
     * Starts a write whose result shows up through observed flows, so a failed write needs no state of its own: the
     * flows keep showing the last committed data, which is the truth after a failure. The failure is reported.
     * Undispatched: the write begins before this returns, so closing the screen right after can't drop it.
     */
    fun launchWrite(operation: String, block: suspend () -> Unit): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            attempt(operation, onFailure = { errorReporter.report(operation, it, null) }, block = block)
        }

    fun close() {
        scope.cancel()
    }
}
