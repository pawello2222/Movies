package com.tersacore.movies.common

/** A single validation failure, listed in the `errors` member of a validation problem. */
data class FieldViolation(val field: String, val message: String)

/** Name of the problem extension member that lists [FieldViolation]s. */
const val ERRORS_PROPERTY = "errors"

/** [FieldViolation.message] for a missing or `null` value. */
const val REQUIRED_MESSAGE = "is required"

/**
 * The validation message for a request parameter type whose conversion failed, so the problem handler can explain
 * types that are bound by a custom converter without depending on them.
 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class InvalidValueMessage(val value: String)
