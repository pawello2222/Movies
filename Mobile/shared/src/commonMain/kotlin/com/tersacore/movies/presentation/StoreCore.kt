package com.tersacore.movies.presentation

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/**
 * The MVI loop shared by every store: side effects produce mutations, and a pure [reducer] folds each mutation into
 * new immutable state. Stores own a `StoreCore` (composition keeps their public API concrete for Swift).
 */
internal class StoreCore<State : Any, Mutation : Any, Effect : Any>(
    initialState: State,
    dispatcher: CoroutineDispatcher,
    private val reducer: (State, Mutation) -> State,
) {
    val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val mutableState = MutableStateFlow(initialState)
    val state: StateFlow<State> = mutableState.asStateFlow()

    private val effectChannel = Channel<Effect>(Channel.BUFFERED)
    val effects: Flow<Effect> = effectChannel.receiveAsFlow()

    val currentState: State get() = mutableState.value

    fun mutate(mutation: Mutation) {
        mutableState.update { reducer(it, mutation) }
    }

    fun emit(effect: Effect) {
        effectChannel.trySend(effect)
    }

    fun close() {
        scope.cancel()
        effectChannel.close()
    }
}
