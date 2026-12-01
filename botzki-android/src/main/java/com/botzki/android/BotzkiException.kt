package com.botzki.android

/**
 * Base exception thrown by the Botzki Android SDK.
 */
open class BotzkiException(
    message: String,
    val statusCode: Int? = null,
    val code: String? = null,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Thrown when a high-privilege secret key (`botz_sk_...`) is accidentally passed
 * into a client-side Android application instead of a publishable key (`botz_pk_...`).
 */
class BotzkiSecurityException(
    message: String
) : BotzkiException(message = message, code = "SECURITY_ERROR")

/**
 * Thrown when required SDK configuration (`botId`, `publishableKey`, etc.) is missing or invalid.
 */
class BotzkiConfigException(
    message: String
) : BotzkiException(message = message, code = "CONFIG_ERROR")

/**
 * Thrown when a network connectivity issue, DNS failure, or request timeout occurs.
 */
class BotzkiNetworkException(
    message: String,
    cause: Throwable? = null
) : BotzkiException(message = message, code = "NETWORK_ERROR", cause = cause)

/**
 * Thrown when the backend requires the visitor's email address before escalating to human support.
 */
class BotzkiEmailRequiredException(
    message: String = "Please provide your email address before connecting with our live team."
) : BotzkiException(message = message, statusCode = 400, code = "EMAIL_REQUIRED")

/**
 * Thrown when the visitor session has been restricted by the support team.
 */
class BotzkiVisitorBlockedException(
    message: String = "Your session has been restricted by the support team."
) : BotzkiException(message = message, statusCode = 403, code = "VISITOR_BLOCKED")
