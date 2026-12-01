package com.tersacore.movies.presentation

import kotlinx.coroutines.CoroutineDispatcher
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
 */
internal class StoreCore<State : Any, Mutation : Any>(
    initialState: State,
    dispatcher: CoroutineDispatcher,
    private val reducer: (State, Mutation) -> State,
) {
    val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val mutableState = MutableStateFlow(initialState)
    val state: StateFlow<State> = mutableState.asStateFlow()

    val currentState: State get() = mutableState.value

    fun mutate(mutation: Mutation) {
        mutableState.update { reducer(it, mutation) }
    }

    fun close() {
        scope.cancel()
    }
}
