package com.par9uet.jm.retrofit.interceptor

import com.par9uet.jm.utils.logError
import okhttp3.Interceptor
import okhttp3.Response

class ToastInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = try {
            chain.proceed(request)
        } catch (error: java.io.IOException) {
            if (request.tag(SuppressApiFailureLogTag::class.java) == null) throw error
            throw java.io.IOException("API 线路 ${request.url.host} 连接失败：${error.message}", error)
        }

        val silentlyHandled404 = response.code == 404 &&
            request.tag(SilentApi404Tag::class.java) != null
        val silentlyHandledFailover =
            request.tag(SuppressApiFailureLogTag::class.java) != null
        if (!response.isSuccessful && !silentlyHandled404 && !silentlyHandledFailover) {
            logError(
                "ToastInterceptor",
                "HTTP request failed: code=${response.code}, method=${request.method}, path=${request.url.encodedPath}",
            )
        }
        return response
    }
}
