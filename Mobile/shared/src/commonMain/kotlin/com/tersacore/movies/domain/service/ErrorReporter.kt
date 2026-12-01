package com.tersacore.movies.domain.service

import com.tersacore.movies.domain.error.DataError

/**
 * Receives failures that the app handles without showing them (a favorite write that didn't stick, a background
 * favorites sync that stopped early) and unexpected exceptions, so the host app can log them. The host provides the
 * implementation (on iOS, backed by `os.Logger`).
 *
 * Implementations are called from any thread, must return quickly and must not throw.
 */
fun interface ErrorReporter {
    /**
     * @param operation what was being done, e.g. `favorites.toggle` or `favorites.sync`.
     * @param error the typed failure; an unexpected exception arrives as [DataError.Unknown].
     * @param cause the underlying exception, when there is one.
     */
    fun report(operation: String, error: DataError, cause: Throwable?)
}
