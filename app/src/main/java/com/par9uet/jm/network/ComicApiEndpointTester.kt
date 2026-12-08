package com.par9uet.jm.network

import android.os.Build
import com.par9uet.jm.retrofit.BUILTIN_APP_VERSION
import com.par9uet.jm.retrofit.BUILTIN_TOKEN_SECRET
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.md5
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.TimeUnit

data class ComicApiEndpointTestResult(
    val domain: String,
    val available: Boolean,
    val latencyMs: Long?,
    val detail: String,
)

/**
 * Explicit, user-triggered endpoint checks. The test uses the same signed
 * `/promote` API envelope as the app, not HEAD or a bare TCP connection, so a
 * CDN 404/challenge page is not reported as a healthy API.
 */
class ComicApiEndpointTester(
    private val dohManager: DohManager,
) {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .dns(dohManager)
            .applyTlsCompat()
            .build()
    }

    suspend fun test(domains: List<String>): List<ComicApiEndpointTestResult> {
        val concurrency = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.M) 2 else 3
        val slots = Semaphore(concurrency)
        return coroutineScope {
            domains.map { rawDomain ->
                val domain = rawDomain.trim().removeSuffix("/")
                async(Dispatchers.IO) {
                    slots.withPermit {
                        checkEndpoint(domain)
                    }
                }
            }.awaitAll().sortedWith(
                compareBy<ComicApiEndpointTestResult> { if (it.available) 0 else 1 }
                    .thenBy { it.latencyMs ?: Long.MAX_VALUE }
                    .thenBy { it.domain },
            )
        }
    }

    private suspend fun checkEndpoint(domain: String): ComicApiEndpointTestResult =
        withContext(Dispatchers.IO) {
            val base = "$domain/".toHttpUrlOrNull()
                ?: return@withContext ComicApiEndpointTestResult(
                    domain = domain,
                    available = false,
                    latencyMs = null,
                    detail = "地址格式无效",
                )
            val timestamp = System.currentTimeMillis() / 1000
            val url = base.newBuilder().addPathSegment("promote").build()
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) " +
                        "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36",
                )
                .header("tokenparam", "$timestamp,$BUILTIN_APP_VERSION")
                .header("token", md5("$timestamp$BUILTIN_TOKEN_SECRET"))
                .build()
            try {
                val startedAt = System.nanoTime()
                client.newCall(request).execute().use { response ->
                    val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                    val body = runCatching { response.peekBody(MAX_PREVIEW_BYTES).string() }
                        .getOrDefault("")
                    val validEnvelope = response.isSuccessful &&
                        body.trimStart().startsWith("{") &&
                        SUCCESS_CODE.containsMatchIn(body) &&
                        !HTML_ERROR_MARKERS.containsMatchIn(body)
                    if (validEnvelope) {
                        ComicApiEndpointTestResult(
                            domain = domain,
                            available = true,
                            latencyMs = elapsedMs,
                            detail = "可用",
                        )
                    } else {
                        val detail = when {
                            response.code == 404 -> "HTTP 404"
                            !response.isSuccessful -> "HTTP ${response.code}"
                            HTML_ERROR_MARKERS.containsMatchIn(body) -> "返回了拦截/错误页面"
                            !body.trimStart().startsWith("{") -> "未返回 API JSON"
                            else -> "API 响应格式无效"
                        }
                        ComicApiEndpointTestResult(
                            domain = domain,
                            available = false,
                            latencyMs = null,
                            detail = detail,
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                ComicApiEndpointTestResult(
                    domain = domain,
                    available = false,
                    latencyMs = null,
                    detail = error.message?.take(100)?.ifBlank { null } ?: "连接失败",
                )
            }
        }

    private companion object {
        const val MAX_PREVIEW_BYTES = 16_384L
        val SUCCESS_CODE = Regex("""["']?code["']?\s*:\s*200\b""")
        val HTML_ERROR_MARKERS = Regex(
            """(?i)<html|<!doctype|cloudflare|cf-chl|captcha|access denied|forbidden|not found""",
        )
    }
}
