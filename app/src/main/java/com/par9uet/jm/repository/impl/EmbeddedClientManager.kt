package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.apiDomainsForRouting
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.retrofit.BUILTIN_TOKEN_SECRET
import com.par9uet.jm.retrofit.interceptor.isUsableChapterTemplatePayload
import com.par9uet.jm.storage.CookieStorage
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.log
import io.github.jukomu.jmcomic.api.enums.ClientType
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration
import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import io.github.jukomu.jmcomic.core.net.OkHttpBuilder
import io.github.jukomu.jmcomic.core.net.interceptor.RetryAndDomainRedirectInterceptor
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Shares the SDK session and cookie state while routing API requests in the app. */
class EmbeddedClientManager(
    private val cookieStorage: CookieStorage,
    private val dohManager: DohManager,
    private val localSettingManager: LocalSettingManager,
) {
    private val favoriteOrder = ThreadLocal<String>()
    private val backgroundTraffic = ThreadLocal<Boolean>()
    private val lastApiRequestDomain = ThreadLocal<String>()
    private val trackingHostOverride = ThreadLocal<String>()
    @Volatile private var authenticatedHost: String? = null

    fun <T> withTrackingHost(host: String, action: () -> T): T {
        val previous = trackingHostOverride.get()
        trackingHostOverride.set(host)
        return try {
            action()
        } finally {
            if (previous == null) trackingHostOverride.remove() else trackingHostOverride.set(previous)
        }
    }

    fun trackingHosts(endpoint: String): List<String> =
        orderedHosts(endpoint, authenticatedHost).take(3)

    fun historyHosts(): List<String> {
        val endpoint = JmConstants.API_HISTORY_LIST
        val configured = configuredApiHosts()
        val primary = orderedHosts(endpoint, authenticatedHost, configured).take(3)
        if (!localSettingManager.localSettingState.value.apiAutoRoutingEnabled) return primary
        val sdkFallback = JmConstants.DEFAULT_API_DOMAINS.filterNot { it in configured }
        return primary + orderedHosts(endpoint, authenticatedHost, sdkFallback).take(3)
    }

    fun rememberAuthenticatedHost() {
        authenticatedHost = lastApiRequestDomain.get()
    }
    private val transportCooldowns = ConcurrentHashMap<String, Long>()
    private val endpointCooldowns = ConcurrentHashMap<Pair<String, String>, Long>()
    private val lastSuccessfulEndpoints = ConcurrentHashMap<String, String>()
    private val routeLogTimes = ConcurrentHashMap<Pair<String, String>, Long>()
    private data class Clients(val sdk: JmApiClient, val accountHttp: OkHttpClient)
    private val clients by lazy { createClients() }

    fun getClient(): JmApiClient = clients.sdk

    internal fun accountRequest(
        endpoint: String,
        query: Pair<String, String>? = null,
        form: FormBody? = null,
    ): EmbeddedAccountPayload {
        val host = checkNotNull(trackingHostOverride.get())
        val url = HttpUrl.Builder().scheme("https").host(host).addPathSegment(endpoint).apply {
            query?.let { addQueryParameter(it.first, it.second) }
        }.build()
        val timestamp = (System.currentTimeMillis() / 1_000).toString()
        val token = JmCryptoTool.generateToken(
            timestamp, BUILTIN_TOKEN_SECRET, if (form == null) "" else JmConstants.APP_VERSION,
        )
        val request = Request.Builder().url(url)
            .header("token", token[0])
            .header("tokenparam", token[1])
            .header("Cache-Control", "no-cache, no-store")
            .apply { if (form != null) post(form) }
            .build()
        return clients.accountHttp.newCall(request).execute().use { response ->
            EmbeddedAccountPayload.parse(response.code, response.body?.string().orEmpty(), timestamp)
        }
    }

    fun lastApiRequestDomain(): String? = lastApiRequestDomain.get()

    fun clearLastApiRequestDomain() = lastApiRequestDomain.remove()

    fun reportTrackingDecodeFailure(domain: String, endpoint: String) =
        markUnavailable(domain, endpoint, transportFailure = false)

    fun <T> withFavoriteOrder(order: String, block: () -> T): T {
        val previous = favoriteOrder.get()
        favoriteOrder.set(order)
        return try {
            block()
        } finally {
            if (previous == null) favoriteOrder.remove() else favoriteOrder.set(previous)
        }
    }

    fun <T> withBackgroundTraffic(block: () -> T): T {
        val previous = backgroundTraffic.get()
        backgroundTraffic.set(true)
        return try {
            block()
        } finally {
            if (previous == null) backgroundTraffic.remove() else backgroundTraffic.set(previous)
        }
    }

    private fun createClients(): Clients {
        val config = JmConfiguration.Builder()
            .clientType(ClientType.API)
            .timeout(Duration.ofSeconds(8))
            .imageTimeout(Duration.ofSeconds(60))
            .downloadThreadPoolSize(2)
            .retryTimes(0)
            .apiDomains(configuredApiHosts())
            .build()
        val context = OkHttpBuilder.build(config)
        val http = context.client.newBuilder()
            .dns(dohManager)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .callTimeout(11, TimeUnit.SECONDS)
            .applyTlsCompat()
            .apply { interceptors().removeAll { it is RetryAndDomainRedirectInterceptor } }
            .addInterceptor(::routeRequest)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                if (trackingHostOverride.get() == request.url.host) {
                    // Apply the persisted session after the SDK cookie jar. A stale
                    // SDK cookie must not replace the valid, host-scoped session.
                    val now = System.currentTimeMillis()
                    val cookies = cookieStorage.get().filter { it.expiresAt > now && it.matches(request.url) }
                        .sortedByDescending { it.path.length }.distinctBy { it.name }
                    chain.proceed(request.newBuilder().removeHeader("Cookie").apply {
                        if (cookies.isNotEmpty()) header("Cookie", cookies.joinToString("; ") { "${it.name}=${it.value}" })
                    }.build())
                } else {
                    chain.proceed(request)
                }
            }
            .build()
        // The SDK owns signing, parsers and cookies. Our interceptor handles
        // its bootstrap requests locally and selects hosts for live requests.
        val sdk = JmApiClient(config, http, context.cookieManager, context.domainManager)
            .also { context.domainManager.setInitialized(true) }
        // Scope redirects and retries away from account mutations. A toggle
        // with an ambiguous response must be verified before another write.
        return Clients(sdk, http.newBuilder().followRedirects(false).build())
    }

    private fun configuredApiHosts(): List<String> =
        apiDomainsForRouting(localSettingManager.localSettingState.value)
            .mapNotNull { it.toHttpUrlOrNull()?.host }
            .distinct()

    private fun orderedHosts(
        endpoint: String,
        sessionHost: String? = null,
        hosts: List<String> = configuredApiHosts(),
    ): List<String> {
        val now = System.nanoTime()
        val available = hosts.filter {
            now >= (transportCooldowns[it] ?: now) &&
                now >= (endpointCooldowns[it to endpoint] ?: now)
        }
        if (available.isEmpty()) return hosts.minByOrNull {
            maxOf(transportCooldowns[it] ?: now, endpointCooldowns[it to endpoint] ?: now)
        }?.let(::listOf).orEmpty()
        val recent = lastSuccessfulEndpoints[endpoint]
        return (listOfNotNull(sessionHost, recent).filter { it in available } + available).distinct()
    }

    private fun routeRequest(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val endpoint = original.url.encodedPath.trim('/')
        if (original.method == "HEAD" && endpoint == JmConstants.API_SETTING) {
            // This SDK probe only updates SDK counters, which our router does
            // not use. Keep initialization local while preserving its lifecycle.
            return Response.Builder()
                .request(original)
                .protocol(Protocol.HTTP_1_1)
                .code(204)
                .message("No Content")
                .body(ByteArray(0).toResponseBody())
                .build()
        }
        if (JmConstants.API_URL_DOMAIN_SERVER_LIST.any { it.toHttpUrlOrNull() == original.url }) {
            throw IOException("地址由应用管理，跳过 SDK 域名列表更新")
        }
        val canRetry = original.method == "GET"
        val background = backgroundTraffic.get() == true || endpoint == JmConstants.API_SETTING
        val historyRead = canRetry && endpoint == JmConstants.API_HISTORY_LIST
        val requestedPage = original.url.queryParameter("page").takeIf { historyRead }
        val requestContext = if (historyRead) " page=${requestedPage ?: "-"}" else ""
        // A logged-in SDK request may have a fixed login host. Prefer it on
        // account reads and writes as long as it is still selected and healthy.
        val sessionHost = original.url.host.takeIf { !canRetry || endpoint !in PUBLIC_READS }
        val trackingHost = trackingHostOverride.get()
        val hosts = (trackingHost?.let(::listOf) ?: orderedHosts(endpoint, sessionHost))
            .take(if (!canRetry) 1 else if (background) 2 else 3)
        var lastError: IOException? = null
        val failures = mutableListOf<String>()
        for (host in hosts) {
            val base = original.url.newBuilder().host(host)
            if (endpoint == JmConstants.API_FAVORITE && canRetry) {
                base.setQueryParameter("o", favoriteOrder.get() ?: "mr")
            }
            val request = original.newBuilder()
                .url(base.build())
                // The SDK sets gzip, deflate explicitly, which disables
                // OkHttp's transparent decompression. Inspect decoded bytes.
                .removeHeader("Accept-Encoding")
                .header("Host", host)
                .header("Authority", host)
                .header("Origin", "https://$host")
                .header("Referer", "https://$host")
                .apply {
                    if (historyRead) header("Cache-Control", "no-cache, no-store")
                    val cookies = cookieStorage.get()
                    if (cookies.isNotEmpty()) header("Cookie", cookies.joinToString("; ") { "${it.name}=${it.value}" })
                }
                .build()
            lastApiRequestDomain.set(host)
            val startedAt = System.nanoTime()
            val response = try {
                chain.withConnectTimeout(2_500, TimeUnit.MILLISECONDS)
                    .withReadTimeout(if (background) 3_000 else 4_000, TimeUnit.MILLISECONDS)
                    .proceed(request)
            } catch (error: IOException) {
                if (chain.call().isCanceled()) throw error
                lastError = error
                val reason = error.javaClass.simpleName
                markUnavailable(host, endpoint, transportFailure = true)
                failures += "$host=$reason"
                logRouteFailure(host, endpoint, requestContext, reason, startedAt)
                continue
            }
            val finalUrl = response.request.url
            val finalPage = finalUrl.queryParameter("page").takeIf { historyRead }
            val reason = try {
                if (historyRead && response.isSuccessful &&
                    (finalPage != requestedPage || finalUrl.encodedPath != original.url.encodedPath)
                ) {
                    "HTTP ${response.code} 历史请求重定向后丢失目标页 finalHost=${finalUrl.host} " +
                        "finalPage=${finalPage?.toIntOrNull() ?: "-"}"
                } else {
                    response.routeFailure(endpoint)
                }
            } catch (error: IOException) {
                response.close()
                if (chain.call().isCanceled()) throw error
                lastError = error
                error.javaClass.simpleName
            }
            if (reason != null) {
                response.close()
                markUnavailable(host, endpoint, transportFailure = response.code in setOf(429, 502, 503, 504))
                failures += "$host=$reason"
                logRouteFailure(host, endpoint, requestContext, reason, startedAt)
                continue
            }
            saveResponseCookies(response)
            if (response.isSuccessful) {
                endpointCooldowns.remove(host to endpoint)
                val previous = lastSuccessfulEndpoints.put(endpoint, host)
                if (previous != host || historyRead) {
                    val historyResponse = if (historyRead) {
                        " HTTP ${response.code} finalHost=${finalUrl.host}" +
                            " finalPage=${finalPage?.toIntOrNull() ?: "-"}" +
                            " age=${response.header("Age")?.toLongOrNull() ?: "-"}" +
                            " cache=${response.header("CF-Cache-Status")?.take(24) ?: "-"}"
                    } else ""
                    log(TAG, "API /$endpoint$requestContext → $host (${elapsedMillis(startedAt)}ms)$historyResponse")
                }
                if (trackingHost == null && !background && endpoint != JmConstants.API_CHAPTER_VIEW_TEMPLATE &&
                    host != localSettingManager.localSettingState.value.api.toHttpUrlOrNull()?.host
                ) {
                    localSettingManager.recordSuccessfulApiRoute("https://$host")
                }
            }
            return response
        }
        throw IOException(
            "/$endpoint$requestContext 线路请求失败：${failures.joinToString().ifEmpty { "没有可用地址" }}",
            lastError,
        )
    }

    private fun saveResponseCookies(response: Response) {
        val cookies = response.headers("Set-Cookie").mapNotNull { Cookie.parse(response.request.url, it) }
        if (cookies.isEmpty()) return
        synchronized(cookieStorage) {
            cookieStorage.set((cookieStorage.get() + cookies).associateBy {
                Triple(it.domain, it.path, it.name)
            }.values.toList())
        }
    }

    private fun markUnavailable(host: String, endpoint: String, transportFailure: Boolean) {
        val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(40)
        if (transportFailure) transportCooldowns[host] = until else endpointCooldowns[host to endpoint] = until
        lastSuccessfulEndpoints.remove(endpoint, host)
    }

    private fun logRouteFailure(
        host: String,
        endpoint: String,
        requestContext: String,
        reason: String,
        startedAt: Long,
    ) {
        val key = host to endpoint
        val now = System.nanoTime()
        val last = routeLogTimes[key]
        if (last != null && now - last < TimeUnit.SECONDS.toNanos(10)) return
        routeLogTimes[key] = now
        log(
            TAG,
            "API /$endpoint$requestContext 请求失败 host=$host reason=$reason elapsed=${elapsedMillis(startedAt)}ms",
        )
    }

    private companion object {
        const val TAG = "EmbeddedClientManager"
        val PUBLIC_READS = setOf("setting", "album", "chapter", "chapter_view_template", "comic_read", "promote", "latest", "search", "categories/filter", "serialization")
    }
}

private val scrambleId = Regex("""\bvar\s+scramble_id\s*=\s*\d+\s*;""")

internal fun isEmbeddedChapterTemplate(bodyPreview: String): Boolean =
    scrambleId.containsMatchIn(bodyPreview) || isUsableChapterTemplatePayload(200, bodyPreview)

private fun Response.routeFailure(endpoint: String): String? {
    if (code in setOf(404, 429, 451) || code >= 500) {
        val requestId = header("x-request-id") ?: header("cf-ray")
        return "HTTP $code contentType=${header("Content-Type") ?: "-"} requestId=${requestId ?: "-"}"
    }
    // A signed JSON 403/401 can report application authorization failures.
    if (!isSuccessful && code != 403) return null
    val preview = peekBody(if (endpoint == JmConstants.API_CHAPTER_VIEW_TEMPLATE) 32_768 else 256).string()
    if (isSuccessful && endpoint == JmConstants.API_CHAPTER_VIEW_TEMPLATE) {
        return if (isEmbeddedChapterTemplate(preview)) null else "HTTP $code 模板缺少章节解码参数"
    }
    // The SDK parses the entire JSON envelope, including business errors.
    // `code` may follow a `data` field larger than the preview window.
    if (preview.trimStart('\uFEFF', ' ', '\r', '\n', '\t').startsWith('{')) return null
    return "HTTP $code 非 API 响应 type=${header("Content-Type") ?: "-"} " +
        "encoding=${header("Content-Encoding") ?: "identity"}"
}

private fun elapsedMillis(startedAt: Long): Long =
    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
