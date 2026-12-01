package com.tersacore.movies.common

/** A single validation failure, listed in the `errors` member of a validation problem. */
data class FieldViolation(
    val field: String,
    val message: String,
)

/** Name of the problem extension member that lists [FieldViolation]s. */
const val ERRORS_PROPERTY = "errors"
