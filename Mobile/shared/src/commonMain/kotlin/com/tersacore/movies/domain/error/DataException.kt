package com.tersacore.movies.domain.error

/**
 * Carries a [DataError] through suspend call chains. Repositories guarantee this is the only exception they throw
 * (besides cancellation); stores catch it and turn it into state.
 */
internal class DataException(val error: DataError, cause: Throwable? = null) : Exception(error.toString(), cause)
