package com.tersacore.movies.presentation.mvi

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    private val reducer: (State, Mutation) -> State,
) {
    // Repositories turn every failure into a DataException that stores handle. This handler is only the last line
    // of defence: on Kotlin/Native an exception escaping a coroutine would otherwise terminate the app.
    private val lastResort = CoroutineExceptionHandler { _, _ -> }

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

    fun close() {
        scope.cancel()
    }
}
