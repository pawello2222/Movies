package com.tersacore.movies.presentation.mvi

import com.tersacore.movies.domain.error.DataError
import com.tersacore.movies.domain.error.DataException
import com.tersacore.movies.support.RecordingErrorReporter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

class FlowRetryTest {
    @Test
    fun reportsEachFailureAndResubscribesWithBackOff() = runTest {
        val reporter = RecordingErrorReporter()
        val failures = mutableListOf<DataError>()
        var attempts = 0
        val source = flow {
            attempts++
            if (attempts <= 2) throw DataException(DataError.Storage)
            if (attempts == 3) throw IllegalStateException("bug")
            emit(attempts)
        }

        val values = source.resubscribingOnFailure("test", reporter, initialDelayMillis = 100) { failures += it }
            .toList()

        assertEquals(listOf(4), values)
        assertEquals(listOf(DataError.Storage, DataError.Storage, DataError.Unknown("bug")), failures)
        assertEquals(3, reporter.reports.size)
        assertEquals(100L + 200 + 400, currentTime, "the delay doubles")
    }
}
