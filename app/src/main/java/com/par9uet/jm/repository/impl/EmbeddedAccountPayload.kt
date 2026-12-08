package com.par9uet.jm.repository.impl

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.par9uet.jm.retrofit.APP_DATA_SECRET
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import java.io.IOException

internal class AccountApiException(val status: Int, val loginRequired: Boolean) :
    Exception("账户接口返回状态 $status")

internal class AccountPayloadException(message: String, cause: Throwable? = null) :
    IOException(message, cause)

internal class EmbeddedAccountPayload private constructor(
    private val data: JsonElement?,
    private val timestamp: String,
) {
    fun listData(field: String, emptyCount: String): JsonObject {
        val value = if (data?.isJsonObject == true) data else decoded()
        if (value?.isJsonObject == true) {
            val objectValue = value.asJsonObject
            val entries = objectValue.get(field)
            if (entries?.isJsonArray == true) return objectValue
            if (objectValue.get(emptyCount).integerValue() == 0 &&
                (entries == null || entries.isJsonNull || entries.isJsonObject && entries.asJsonObject.size() == 0)
            ) {
                return objectValue.deepCopy().apply { add(field, JsonArray()) }
            }
        }
        throw AccountPayloadException("账户响应缺少列表字段 $field")
    }

    fun trackingStatus(): Boolean {
        data?.booleanValue()?.let { return it }
        val decoded = decoded()
        return decoded?.booleanValue() ?: throw AccountPayloadException("追踪响应缺少可识别的状态")
    }

    fun historyData(): JsonObject {
        val fields = decoded()?.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw AccountPayloadException("观看历史缺少数据对象")
        val list = fields.get("list")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw AccountPayloadException("观看历史缺少有效的 list 数组")
        if (list.any {
                val id = it.takeIf { value -> value.isJsonObject }?.asJsonObject?.get("id").integerValue()
                id == null || id <= 0
            }
        ) {
            throw AccountPayloadException("观看历史含无效的作品编号")
        }
        return fields
    }

    private fun decoded(): JsonElement? {
        if (data?.isJsonPrimitive != true || !data.asJsonPrimitive.isString) return data
        val text = data.asString.trim()
        if (text.startsWith('{') || text.startsWith('[')) return parseJson(text)
        return try {
            parseJson(JmCryptoTool.decryptApiResponse(text, timestamp, APP_DATA_SECRET))
        } catch (error: RuntimeException) {
            throw AccountPayloadException("账户响应 data 无法解码", error)
        }
    }

    companion object {
        fun parse(httpStatus: Int, body: String, timestamp: String): EmbeddedAccountPayload {
            if (httpStatus == 401) throw AccountApiException(401, loginRequired = true)
            val root = parseJson(body)
            val envelope = root?.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw AccountPayloadException("账户接口 HTTP $httpStatus 未返回 JSON 对象")
            val envelopeTracking = envelope.get("data") ?: envelope.takeIf { it.booleanValue() != null }
            val code = envelope.get("code").integerValue() ?: httpStatus
            val errorText = envelope.get("errorMsg")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val loginRequired = code == 401 || listOf("尚未登入", "请先登录", "請先登入", "未登录")
                .any { it in errorText }
            if (httpStatus !in 200..299 || code != 200 || loginRequired) {
                throw AccountApiException(code, loginRequired)
            }
            return EmbeddedAccountPayload(envelopeTracking, timestamp)
        }
    }
}

internal fun JsonElement?.integerValue(): Int? =
    this?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()

private fun JsonElement.booleanValue(): Boolean? {
    if (isJsonObject) {
        return listOf("isTracking", "is_tracking", "tracking", "sertracking", "status")
            .firstNotNullOfOrNull { name -> asJsonObject.get(name)?.takeIf { it.isJsonPrimitive }?.booleanValue() }
    }
    if (!isJsonPrimitive) return null
    return when (asString.trim().lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> null
    }
}

private fun parseJson(value: String): JsonElement? =
    runCatching { JsonParser.parseString(value.trimStart('\uFEFF', ' ', '\r', '\n', '\t')) }.getOrNull()
