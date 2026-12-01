package com.tersacore.movies.presentation.mvi

import com.tersacore.movies.domain.error.DataException

/**
 * Runs a fire-and-forget write whose result shows up through observed flows. A failed write needs no extra state:
 * the flows keep showing the last committed data, which is the truth after a failure.
 */
internal suspend fun ignoringDataErrors(block: suspend () -> Unit) {
    try {
        block()
    } catch (e: DataException) {
        // See the function documentation: the observed state already reflects the outcome.
    }
}
