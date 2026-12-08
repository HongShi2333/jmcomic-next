package com.par9uet.jm.retrofit.interceptor

import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.retrofit.API_TOKEN_HASH
import com.par9uet.jm.retrofit.API_TS
import com.par9uet.jm.retrofit.API_VERSION
import com.par9uet.jm.retrofit.ApiContext
import com.par9uet.jm.retrofit.BUILTIN_APP_VERSION
import com.par9uet.jm.retrofit.BUILTIN_TOKEN_SECRET
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.utils.md5
import io.github.jukomu.jmcomic.core.constant.JmConstants
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

class TokenInterceptor(
    private val localSettingManager: LocalSettingManager
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest: Request = chain.request()
        val source = localSettingManager.localSettingState.value.comicApiSource
        val isChapterTemplate = originalRequest.url.encodedPath.endsWith("/chapter_view_template")
        val isBuiltin = source == "builtin" || (isChapterTemplate && source != COMIC_API_SOURCE_NETWORK)

        val timestamp: Long
        val token: String
        val tokenParam: String

        if (isBuiltin) {
            timestamp = System.currentTimeMillis() / 1000
            val secret = if (isChapterTemplate) JmConstants.APP_TOKEN_SECRET_2 else BUILTIN_TOKEN_SECRET
            token = md5("$timestamp$secret")
            val version = if (isChapterTemplate) JmConstants.APP_VERSION else BUILTIN_APP_VERSION
            tokenParam = "$timestamp,$version"
        } else {
            timestamp = API_TS
            token = API_TOKEN_HASH
            tokenParam = "${API_TS},${API_VERSION}"
        }

        // 设置 ThreadLocal 供 ResponseConverterFactory 解密使用
        ApiContext.setTimestamp(timestamp)

        val newRequest = originalRequest.newBuilder()
            .addHeader("tokenparam", tokenParam)
            .addHeader("token", token)
            .build()
        return chain.proceed(newRequest)
    }
}
