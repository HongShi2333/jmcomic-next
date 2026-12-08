package com.par9uet.jm.repository

import coil.network.HttpException
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.ResponseWrapper
import com.par9uet.jm.store.InitManager
import com.par9uet.jm.utils.logError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import retrofit2.HttpException as RetrofitHttpException

open class BaseRepository(
    private val initManager: InitManager
) {

    suspend fun <T> safeApiCall(apiCall: suspend () -> ResponseWrapper<T>): NetWorkResult<T> {
        return try {
            val response = apiCall()
            if (response.code == 200) {
                response.data?.let { NetWorkResult.Success(it) }
                    ?: NetWorkResult.Error("响应数据为空")
            } else {
                val errMsg = response.errorMsg ?: "未知错误"
                logError(this::class.java.simpleName, "API 返回错误: $errMsg")
                NetWorkResult.Error(errMsg)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleException(e)
        }
    }

    suspend fun safeStringCall(apiCall: suspend () -> String): NetWorkResult<String> {
        return try {
            val response = apiCall()
            NetWorkResult.Success(response)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleException(e)
        }
    }

    /**
     * Retry idempotent comic/data reads in one place. The first call plus three
     * retries share the same caller cancellation and end in the existing manual
     * retry state when all attempts fail.
     */
    protected suspend fun <T> retryNetworkRequest(
        operation: String,
        shouldRetry: (NetWorkResult.Error) -> Boolean = { true },
        request: suspend () -> NetWorkResult<T>,
    ): NetWorkResult<T> {
        var lastError: NetWorkResult.Error? = null
        var lastThrown: Exception? = null
        repeat(AUTO_RETRY_COUNT + 1) { attempt ->
            currentCoroutineContext().ensureActive()
            var thrownThisAttempt: Exception? = null
            val result = try {
                request()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                thrownThisAttempt = e
                NetWorkResult.Error(e.message ?: "${operation}请求失败")
            }
            lastThrown = thrownThisAttempt

            when (result) {
                is NetWorkResult.Success -> return result
                is NetWorkResult.Error -> {
                    lastError = result
                    if (attempt < AUTO_RETRY_COUNT && !shouldRetry(result)) {
                        thrownThisAttempt?.let {
                            logError(
                                this::class.java.simpleName,
                                "$operation 第${attempt + 1}次请求抛出不可重试异常",
                                it,
                            )
                        }
                        logError(
                            this::class.java.simpleName,
                            "$operation 返回不可重试错误，停止重复请求：${result.message}",
                        )
                        return NetWorkResult.Error(
                            message = "${operation}失败，已停止自动重试：${result.message}",
                            code = result.code,
                        )
                    }
                    if (attempt < AUTO_RETRY_COUNT) {
                        currentCoroutineContext().ensureActive()
                        val retryNumber = attempt + 1
                        logError(
                            this::class.java.simpleName,
                            "${operation}失败，自动重试第$retryNumber/${AUTO_RETRY_COUNT}次：${result.message}",
                        )
                        delay(RETRY_DELAYS_MS[attempt])
                    }
                }
            }
        }

        lastThrown?.let {
            logError(
                this::class.java.simpleName,
                "$operation 完成 ${AUTO_RETRY_COUNT + 1} 次尝试后仍抛出异常",
                it,
            )
        }
        val error = lastError
        return NetWorkResult.Error(
            message = "${operation}失败，已自动重试${AUTO_RETRY_COUNT}次，请手动重试" +
                (error?.message?.takeIf { it.isNotBlank() }?.let { "：$it" } ?: ""),
            code = error?.code ?: -1,
        )
    }

    private fun handleException(e: Exception): NetWorkResult.Error {
        logError(
            this::class.java.simpleName,
            "请求异常 type=${e.javaClass.name} message=${e.message ?: "<no message>"}",
            e,
        )
        return when (e) {
            is SocketTimeoutException -> NetWorkResult.Error("网络连接超时")
            is ConnectException -> NetWorkResult.Error("网络连接失败")
            is UnknownHostException -> NetWorkResult.Error("网络不可用")
            is HttpException -> {
                val errMsg = when (e.response.code) {
                    401 -> "账号或密码错误，请重新输入"
                    else -> "网络错误：${e.response.code}"
                }
                NetWorkResult.Error(errMsg)
            }
            is RetrofitHttpException -> {
                val response = e.response()
                val request = response?.raw()?.request
                val errorBody = runCatching { response?.errorBody()?.string() }
                    .getOrNull()
                    ?.replace(Regex("\\s+"), " ")
                    ?.take(600)
                val requestId = response?.headers()?.let { headers ->
                    headers["x-request-id"] ?: headers["cf-ray"]
                }
                logError(
                    this::class.java.simpleName,
                    "Retrofit HTTP failure: code=${response?.code()}, method=${request?.method}, " +
                        "path=${request?.url?.encodedPath}, contentType=${response?.headers()?.get("Content-Type")}, " +
                        "requestId=${requestId ?: "n/a"}, errorBody=${errorBody ?: "<empty>"}",
                )
                NetWorkResult.Error(
                    "网络错误：HTTP ${response?.code() ?: "unknown"}" +
                        errorBody?.takeIf { it.isNotBlank() }?.let { "：$it" }.orEmpty()
                )
            }

            else -> NetWorkResult.Error(
                e.message ?: "未知错误"
            )
        }
    }

    private companion object {
        const val AUTO_RETRY_COUNT = 3
        val RETRY_DELAYS_MS = longArrayOf(350L, 700L, 1_200L)
    }
}
