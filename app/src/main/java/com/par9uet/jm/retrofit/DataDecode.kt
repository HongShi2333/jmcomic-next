package com.par9uet.jm.retrofit

import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.Strictness
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.nio.charset.Charset
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

// TODO 改为 koin 注入，改为类，并实现 koinComponent
private val g: Gson = Gson().newBuilder().setStrictness(Strictness.LENIENT).create()

data class HtmlImageParseResult(
    val imageUrls: List<String>,
    val diagnostic: String,
)

fun parseHtml(htmlStr: String): List<String> = parseHtmlDetailed(htmlStr).imageUrls

fun parseHtmlDetailed(htmlStr: String): HtmlImageParseResult {
    // The site has emitted const/let/var variants over time.
    val resultRegex = Regex("""(?:const|let|var)\s+result\s*=\s*(\{[\s\S]*?\})\s*;?""")
    val resultMatch = resultRegex.find(htmlStr)
    val originPicList = mutableListOf<String>()
    var resultError: String? = null

    if (resultMatch != null) {
        try {
            val resultJson = resultMatch.groupValues[1]
            val o = g.fromJson(
                resultJson,
                JsonObject::class.java
            )
            val list = o?.get("images")?.takeIf { it.isJsonArray }?.asJsonArray
            if (list != null) {
                for (i in 0 until list.size()) {
                    list.get(i).let {
                        if (it.isJsonPrimitive) {
                            val imageName = it.asString.trim()
                            if (imageName.isNotBlank()) originPicList.add(imageName)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            resultError = "${e.javaClass.simpleName}: ${e.message.orEmpty().take(180)}"
        }
    }

    val configRegex = Regex("""(?:const|let|var)\s+config\s*=\s*(\{[\s\S]*?\})\s*;?""")
    val configMatch = configRegex.find(htmlStr)
    var imgHost: String? = null
    var jmId: String? = null
    var cache: String? = null
    var configError: String? = null

    if (configMatch != null) {
        try {
            val resultJson = configMatch.groupValues[1]
            val o = g.fromJson(
                resultJson,
                JsonObject::class.java
            )
            imgHost = o?.get("imghost")?.takeIf { it.isJsonPrimitive }?.asString
                ?: o?.get("imgHost")?.takeIf { it.isJsonPrimitive }?.asString
            jmId = o?.get("jmid")?.takeIf { it.isJsonPrimitive }?.asString
            cache = o?.get("cache")?.takeIf { it.isJsonPrimitive }?.asString
            imgHost = imgHost?.takeIf { it.isNotBlank() }
            jmId = jmId?.takeIf { it.isNotBlank() }
            cache = cache?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            configError = "${e.javaClass.simpleName}: ${e.message.orEmpty().take(180)}"
        }
    }

    val directImageUrls = extractChapterImageElements(htmlStr, imgHost)
    if (directImageUrls.isNotEmpty()) {
        return HtmlImageParseResult(
            imageUrls = directImageUrls,
            diagnostic = "imageSource=img-elements; parsedImages=${directImageUrls.size}; " +
                "resultAssignment=${resultMatch != null}; configAssignment=${configMatch != null}",
        )
    }

    if (originPicList.isEmpty() || imgHost == null || jmId == null || cache == null) {
        val title = Regex("""(?is)<title[^>]*>(.*?)</title>""")
            .find(htmlStr)
            ?.groupValues
            ?.getOrNull(1)
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.take(100)
            .orEmpty()
        val markers = listOf(
            "cloudflare" to Regex("""(?i)cloudflare|cf-chl|challenge-platform""").containsMatchIn(htmlStr),
            "captcha" to Regex("""(?i)captcha|验证码|驗證碼""").containsMatchIn(htmlStr),
            "login" to Regex("""(?i)請先登入會員|请先登录|login""").containsMatchIn(htmlStr),
            "forbidden" to Regex("""(?i)access denied|forbidden|403""").containsMatchIn(htmlStr),
            "html_error" to Regex("""(?i)error 5\d\d|service unavailable|bad gateway""").containsMatchIn(htmlStr),
        ).filter { it.second }.joinToString(",") { it.first }.ifBlank { "none" }
        val missing = buildList {
            if (resultMatch == null) add("result_assignment")
            if (originPicList.isEmpty()) add("images")
            if (configMatch == null) add("config_assignment")
            if (imgHost == null) add("imghost")
            if (jmId == null) add("jmid")
            if (cache == null) add("cache")
        }.joinToString(",")
        val diagnostic = buildString {
            append("htmlLength=${htmlStr.length}; title=${title.ifBlank { "<none>" }}; ")
            append("missing=$missing; markers=$markers")
            resultError?.let { append("; resultError=$it") }
            configError?.let { append("; configError=$it") }
        }
        Log.e("api", "解析漫画 HTML 图片失败：$diagnostic")
        return HtmlImageParseResult(emptyList(), diagnostic)
    }

    return HtmlImageParseResult(
        imageUrls = originPicList.map { item -> "$imgHost/media/photos/$jmId/$item$cache" },
        diagnostic = "parsedImages=${originPicList.size}",
    )
}

private fun extractChapterImageElements(html: String, imageHost: String?): List<String> {
    val imageTagRegex = Regex("""(?is)<img\b[^>]*>""")
    val attributeRegex = Regex("""(?i)\b(data-original|data-src|src)\s*=\s*(?:(['"])(.*?)\2|([^\s>]+))""")
    val pageImageMarker = Regex("""(?i)(?:\bid\s*=\s*['"]album_photo_\d+['"]|\bdata-page\s*=\s*['"]?\d+)""")
    val imageTags = imageTagRegex.findAll(html).map { it.value }.toList()
    val hasPageMarkers = imageTags.any { pageImageMarker.containsMatchIn(it) }
    val urls = LinkedHashSet<String>()
    val normalizedImageHost = imageHost
        ?.trim()
        ?.takeIf { it.isNotBlank() }
        ?.let { host ->
            when {
                host.startsWith("//") -> "https:${host.trimEnd('/')}"
                host.startsWith("https://", ignoreCase = true) ||
                    host.startsWith("http://", ignoreCase = true) -> host.trimEnd('/')
                else -> "https://${host.trimEnd('/')}"
            }
        }

    imageTags.forEach { imageTag ->
        if (hasPageMarkers && !pageImageMarker.containsMatchIn(imageTag)) return@forEach
        val attributes = attributeRegex.findAll(imageTag).toList()
        val rawUrl = attributes
            .sortedBy { match ->
                when (match.groupValues[1].lowercase()) {
                    "data-original" -> 0
                    "data-src" -> 1
                    else -> 2
                }
            }
            .firstOrNull()
            ?.groupValues
            ?.let { groups -> groups.getOrNull(3)?.ifBlank { groups.getOrNull(4).orEmpty() } }
            ?.replace("&amp;", "&")
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?: return@forEach

        val candidate = when {
            rawUrl.startsWith("//") -> "https:$rawUrl"
            rawUrl.startsWith("https://", ignoreCase = true) ||
                rawUrl.startsWith("http://", ignoreCase = true) -> rawUrl
            rawUrl.startsWith("/") && normalizedImageHost != null ->
                "$normalizedImageHost$rawUrl"
            !rawUrl.startsWith("/") && normalizedImageHost != null ->
                "$normalizedImageHost/media/photos/$rawUrl"
            else -> return@forEach
        }
        val parsed = candidate.toHttpUrlOrNull() ?: return@forEach
        if (parsed.encodedPath.contains("/media/photos/")) {
            urls += candidate
        }
    }
    return urls.toList()
}

fun parseRange(htmlStr: String): Pair<Int, Int> {
    var left = 0
    var right = 0
    val r1 = Regex("""(?:var|let|const)\s+aid\s*=\s*['"]?(\d+)['"]?\s*;?""")
    val rs1 = r1.find(htmlStr)
    if (rs1 != null) {
        try {
            val str = rs1.groupValues[1]
            left = str.toInt()
        } catch (e: Exception) {
            Log.d("parse", "Error parse range, result object: ${e.stackTraceToString()}")
        }
    }

    val r2 = Regex("""(?:var|let|const)\s+scramble_id\s*=\s*['"]?(\d+)['"]?\s*;?""")
    val rs2 = r2.find(htmlStr)
    if (rs2 != null) {
        try {
            val str = rs2.groupValues[1]
            right = str.toInt()
        } catch (e: Exception) {
            Log.d("parse", "Error parse range, result object: ${e.stackTraceToString()}")
        }
    }
    return left to right
}

fun parseSpeed(htmlStr: String): String {
    val speedRegex = Regex("""(?:var|let|const)\s+speed\s*=\s*(['"])(.*?)\1\s*;?""")
    return speedRegex.find(htmlStr)?.groupValues?.getOrNull(2).orEmpty()
}

fun decryptData(str: String): String {
    val decryptKey = ApiContext.getDataDecryptKey()
    val secretKey = SecretKeySpec(decryptKey.toByteArray(Charset.forName("UTF-8")), "AES")

    // 配置 Cipher
    val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, secretKey)

    // 解密数据
    val encryptedBytes = android.util.Base64.decode(str, android.util.Base64.DEFAULT)
    val decryptedBytes = cipher.doFinal(encryptedBytes)

    return String(decryptedBytes, Charset.forName("UTF-8"))
}
