package com.par9uet.jm.utils

import android.util.Log

private const val MAX_ERROR_DIAGNOSTIC_CHARS = 16_000
private val sensitiveValuePattern = Regex(
    """(?i)\b(cookie|set-cookie|authorization|tokenparam|token|password|passwd)\s*[:=]\s*(?:bearer\s+)?[^\s&,;]+"""
)
private val urlQueryPattern = Regex("""(https?://[^\s?#]+)\?[^\s)\]}]+""")

inline fun <reified T> T.log(msg: String) {
    val tag = T::class.java.simpleName
    try {
        Log.d("[JM-MOBILE] $tag", msg)
        LogBuffer.append(tag, msg)
    } catch (e: Throwable) {
        // LogBuffer 失败不应影响业务逻辑，尝试仅输出到 logcat
        try { Log.e("[JM-MOBILE] $tag", "LogBuffer.append failed: ${e.message}") } catch (_: Throwable) {}
    }
}

fun log(tag: String, msg: String) {
    try {
        Log.d("[JM-MOBILE] $tag", msg)
        LogBuffer.append(tag, msg)
    } catch (e: Throwable) {
        try { Log.e("[JM-MOBILE] $tag", "LogBuffer.append failed: ${e.message}") } catch (_: Throwable) {}
    }
}

fun logError(tag: String, msg: String) {
    try {
        Log.e("[JM-MOBILE] $tag", msg)
        LogBuffer.appendError(tag, msg)
    } catch (e: Throwable) {
        try { Log.e("[JM-MOBILE] $tag", "LogBuffer.appendError failed: ${e.message}") } catch (_: Throwable) {}
    }
}

/** Logs the exception chain and bounded stack trace, while redacting request secrets/queries. */
fun logError(tag: String, msg: String, error: Throwable) {
    val causes = generateSequence(error) { it.cause }
        .take(8)
        .joinToString(" <- ") { cause ->
            "${cause.javaClass.name}: ${cause.message ?: "<no message>"}"
        }
    val safeMessage = redactDiagnostic(msg)
    val details = redactDiagnostic(
        "exceptionChain=$causes\n${error.stackTraceToString()}"
    ).take(MAX_ERROR_DIAGNOSTIC_CHARS)
    val logTag = "[JM-MOBILE] $tag"
    try {
        Log.e(logTag, safeMessage)
        details.lineSequence().forEach { line ->
            line.chunked(3_000).forEach { Log.e(logTag, it) }
        }
        LogBuffer.appendError(tag, "$safeMessage\n$details")
    } catch (loggingError: Throwable) {
        try {
            Log.e(logTag, "Detailed error logging failed: ${loggingError.message}")
        } catch (_: Throwable) {}
    }
}

private fun redactDiagnostic(value: String): String =
    value
        .replace(sensitiveValuePattern) { match -> "${match.groupValues[1]}=<redacted>" }
        .replace(urlQueryPattern) { match -> "${match.groupValues[1]}?<query redacted>" }
