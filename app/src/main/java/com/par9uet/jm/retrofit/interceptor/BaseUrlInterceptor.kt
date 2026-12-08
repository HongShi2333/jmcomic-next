package com.par9uet.jm.retrofit.interceptor

import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.PREVIOUS_RELEASE_COMIC_API_DOMAINS
import com.par9uet.jm.data.models.apiDomainsForRouting
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.utils.log
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class BaseUrlInterceptor(
    private val localSettingManager: LocalSettingManager,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val setting = localSettingManager.localSettingState.value
        val originalRequest = chain.request()
        val isBuiltinApi = setting.comicApiSource == COMIC_API_SOURCE_BUILTIN
        val isChapterTemplate = originalRequest.url.encodedPath.endsWith("/chapter_view_template")
        val candidateDomains = if (isBuiltinApi || (isChapterTemplate && setting.comicApiSource == COMIC_API_SOURCE_MIXED)) {
            apiDomainsForRouting(setting)
        } else {
            (listOf(setting.api) + setting.apiList + PREVIOUS_RELEASE_COMIC_API_DOMAINS)
                .map { it.trim().removeSuffix("/") }
                .filter(String::isNotBlank)
                .distinct()
        }
        val canFailOver = originalRequest.method == "GET" || originalRequest.method == "HEAD"
        if (!canFailOver || candidateDomains.size <= 1) {
            val domain = candidateDomains.firstOrNull() ?: setting.api
            return chain.proceed(originalRequest.withApiDomain(domain, suppressFailureLog = false))
        }

        val builtInMultiHostRouting = isBuiltinApi && candidateDomains.size > 1
        var bestFailure: Response? = null
        var bestFailurePriority = Int.MIN_VALUE
        var lastIoError: IOException? = null
        val attemptSummary = mutableListOf<String>()

        val domainsToTry = if (isChapterTemplate) candidateDomains.take(3) else candidateDomains
        val requestChain = if (isChapterTemplate) {
            chain.withConnectTimeout(2_500, TimeUnit.MILLISECONDS)
                .withReadTimeout(4_000, TimeUnit.MILLISECONDS)
        } else {
            chain
        }
        for (domain in domainsToTry) {
            val request = originalRequest.withApiDomain(domain, suppressFailureLog = true)
            val response = try {
                requestChain.proceed(request)
            } catch (error: IOException) {
                if (chain.call().isCanceled()) throw error
                lastIoError = error
                attemptSummary += "$domain:${error.javaClass.simpleName}(${error.message.orEmpty().take(100)})"
                log(
                    "BaseUrlInterceptor",
                    "API 域名连接失败，尝试下一线路：host=$domain, " +
                        "path=${originalRequest.url.encodedPath}, reason=${error.message}",
                )
                continue
            }

            val apiEnvelope = !isChapterTemplate && response.hasApiEnvelope()
            val usable = if (isChapterTemplate) {
                response.isUsableChapterTemplate()
            } else {
                response.isUsableApiResponse() || (response.isSuccessful && apiEnvelope)
            }
            if (usable) {
                bestFailure?.close()
                if (!isChapterTemplate && domain != setting.api) {
                    localSettingManager.recordSuccessfulApiRoute(domain)
                    log(
                        "BaseUrlInterceptor",
                        "API 请求切换到可用线路：host=$domain; path=${originalRequest.url.encodedPath}",
                    )
                }
                return response
            }

            val shouldTryNext = shouldTryAlternateApiHost(
                isChapterTemplate = isChapterTemplate,
                builtInMultiHostRouting = builtInMultiHostRouting,
                hasApiEnvelope = apiEnvelope,
                responseCode = response.code,
                responseIsSuccessful = response.isSuccessful,
            )
            if (!shouldTryNext) {
                bestFailure?.close()
                return response
            }

            attemptSummary += "$domain:HTTP${response.code}"
            val failurePriority = response.failurePriority(isChapterTemplate)
            val snapshot = response.detachedSnapshot()
            response.close()
            if (failurePriority > bestFailurePriority) {
                bestFailure?.close()
                bestFailure = snapshot
                bestFailurePriority = failurePriority
            } else {
                snapshot.close()
            }
        }

        log(
            "BaseUrlInterceptor",
            "API 线路均未返回可用响应：path=${originalRequest.url.encodedPath}; " +
                "attempts=${attemptSummary.joinToString().take(MAX_ATTEMPT_LOG_CHARS)}",
        )
        bestFailure?.let { return it }

        val failure = IOException(
            "所有 API 地址均连接失败：${attemptSummary.joinToString().take(MAX_ATTEMPT_LOG_CHARS)}",
            lastIoError,
        )
        attemptSummary.dropLast(1).forEach { failure.addSuppressed(IOException(it)) }
        throw failure
    }

    private fun Response.isUsableApiResponse(): Boolean =
        isUsableApiResponsePayload(
            code = code,
            contentType = header("Content-Type"),
            bodyPreview = peekText(API_RESPONSE_PREVIEW_BYTES),
        )

    private fun Response.hasApiEnvelope(): Boolean {
        val preview = peekText(API_RESPONSE_PREVIEW_BYTES)
        val jsonLike = header("Content-Type").orEmpty().contains("json", ignoreCase = true) ||
            preview.trimStart().startsWith("{")
        return jsonLike && API_ENVELOPE_CODE.containsMatchIn(preview)
    }

    private fun Response.isUsableChapterTemplate(): Boolean =
        isUsableChapterTemplatePayload(code, peekText(CHAPTER_TEMPLATE_PREVIEW_BYTES))

    private fun Response.peekText(byteCount: Long): String =
        runCatching { peekBody(byteCount).string() }.getOrDefault("")

    /**
     * Snapshot the small error/challenge response before closing it. OkHttp
     * forbids proceeding to another host while the preceding response body is
     * still open; keeping a detached copy lets us return the most informative
     * failure if every candidate is unavailable.
     */
    private fun Response.detachedSnapshot(): Response {
        val originalBody = body
        val copiedBytes = runCatching {
            peekBody(MAX_FAILURE_BODY_BYTES).bytes()
        }.getOrDefault(ByteArray(0))
        val copiedBody = copiedBytes.toResponseBody(originalBody?.contentType())
        return newBuilder()
            .removeHeader("Content-Length")
            .removeHeader("Transfer-Encoding")
            .body(copiedBody)
            .build()
    }

    private fun Response.failurePriority(chapterTemplate: Boolean): Int {
        val preview = peekText(
            if (chapterTemplate) CHAPTER_TEMPLATE_PREVIEW_BYTES else API_RESPONSE_PREVIEW_BYTES,
        )
        if (chapterTemplate) return chapterTemplateFailurePriority(code, preview)
        return when {
            !isSuccessful && code in setOf(401, 403, 429, 451) -> 4
            !isSuccessful && code >= 500 -> 3
            !isSuccessful && code == 404 -> 2
            isSuccessful && API_REJECTION_MARKERS.containsMatchIn(preview) -> 4
            isSuccessful -> 3
            else -> 1
        }
    }

    private fun Request.withApiDomain(
        baseUrl: String,
        suppressFailureLog: Boolean,
    ): Request {
        val parsedBaseUrl = "${baseUrl.trimEnd('/')}/".toHttpUrlOrNull() ?: return this
        return newBuilder()
            .url(
                url.newBuilder()
                    .scheme(parsedBaseUrl.scheme)
                    .host(parsedBaseUrl.host)
                    .port(parsedBaseUrl.port)
                    .build(),
            )
            .apply {
                if (suppressFailureLog) {
                    tag(SuppressApiFailureLogTag::class.java, SuppressApiFailureLogTag())
                    tag(SilentApi404Tag::class.java, SilentApi404Tag())
                }
            }
            .build()
    }

    private companion object {
        const val API_RESPONSE_PREVIEW_BYTES = 16_384L
        const val CHAPTER_TEMPLATE_PREVIEW_BYTES = 32_768L
        const val MAX_FAILURE_BODY_BYTES = 1_048_576L
        const val MAX_ATTEMPT_LOG_CHARS = 1_200
        val API_ENVELOPE_CODE = Regex("""["']?code["']?\s*:\s*\d+\b""")
    }
}

private val API_REJECTION_MARKERS = Regex(
    """(?i)TPERROR\s*:\s*\d+|access denied|forbidden|\b403\b|cf-chl|challenge-platform|captcha|window\.location\.href.{0,100}lander""",
)

internal class SilentApi404Tag
internal class SuppressApiFailureLogTag

internal fun shouldTryAlternateApiHost(
    isChapterTemplate: Boolean,
    builtInMultiHostRouting: Boolean,
    hasApiEnvelope: Boolean,
    responseCode: Int,
    responseIsSuccessful: Boolean,
): Boolean {
    if (isChapterTemplate) return true
    if (responseCode == 404) return true
    if (!builtInMultiHostRouting) return false
    return responseCode == 429 ||
        responseCode >= 500 ||
        (responseCode == 403 && !hasApiEnvelope) ||
        (responseIsSuccessful && !hasApiEnvelope)
}

private val API_SUCCESS_CODE = Regex("""["']?code["']?\s*:\s*200\b""")
private val RESULT_ASSIGNMENT = Regex("""(?i)(?:const|let|var)\s+result\s*=\s*\{""")
private val RESULT_IMAGES = Regex("""(?i)["']?images["']?\s*:\s*\[""")
private val CONFIG_ASSIGNMENT = Regex("""(?i)(?:const|let|var)\s+config\s*=\s*\{""")
private val DIRECT_CHAPTER_IMAGE = Regex("""(?i)/media/photos/[^"'\s<>]+""")
private val CHAPTER_REJECTION_MARKERS = Regex(
    """(?i)TPERROR\s*:\s*\d+|10049\s*\(\s*403\s*\)|access denied|forbidden|\b403\b|cf-chl|challenge-platform|captcha|window\.location\.href.{0,100}lander""",
)

internal fun isUsableApiResponsePayload(
    code: Int,
    contentType: String?,
    bodyPreview: String,
): Boolean {
    if (code == 204) return true
    if (code !in 200..299 || bodyPreview.isBlank() ||
        API_REJECTION_MARKERS.containsMatchIn(bodyPreview)
    ) {
        return false
    }
    val jsonLike = contentType.orEmpty().contains("json", ignoreCase = true) ||
        bodyPreview.trimStart().startsWith("{")
    return jsonLike && API_SUCCESS_CODE.containsMatchIn(bodyPreview)
}

internal fun isUsableChapterTemplatePayload(code: Int, bodyPreview: String): Boolean {
    if (code !in 200..299 || bodyPreview.isBlank() ||
        CHAPTER_REJECTION_MARKERS.containsMatchIn(bodyPreview)
    ) {
        return false
    }
    val hasResultImages = RESULT_ASSIGNMENT.containsMatchIn(bodyPreview) &&
        RESULT_IMAGES.containsMatchIn(bodyPreview)
    val hasConfig = CONFIG_ASSIGNMENT.containsMatchIn(bodyPreview)
    return DIRECT_CHAPTER_IMAGE.containsMatchIn(bodyPreview) || (hasResultImages && hasConfig)
}

internal fun chapterTemplateFailurePriority(code: Int, bodyPreview: String): Int =
    when {
        code in 200..299 && CHAPTER_REJECTION_MARKERS.containsMatchIn(bodyPreview) -> 5
        code in 200..299 -> 4
        code in setOf(401, 403, 429, 451) -> 3
        code >= 500 -> 2
        code == 404 -> 1
        else -> 2
    }
