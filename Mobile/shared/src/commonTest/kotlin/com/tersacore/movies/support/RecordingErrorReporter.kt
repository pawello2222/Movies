package com.tersacore.movies.support

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.service.ErrorReporter

/** Remembers every report, so tests can assert that a failure was reported rather than swallowed. */
internal class RecordingErrorReporter : ErrorReporter {
    val reports = mutableListOf<Pair<String, DataError>>()

    override fun report(operation: String, error: DataError, cause: Throwable?) {
        reports += operation to error
    }
}
