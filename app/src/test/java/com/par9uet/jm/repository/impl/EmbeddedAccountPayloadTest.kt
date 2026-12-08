package com.par9uet.jm.repository.impl

import com.par9uet.jm.retrofit.APP_DATA_SECRET
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbeddedAccountPayloadTest {
    @Test
    fun parsesPlainTrackingStatusIncludingFalse() {
        assertFalse(payload("""{"code":200,"data":false}""").trackingStatus())
        assertFalse(payload("""{"code":200,"data":"false"}""").trackingStatus())
        assertTrue(payload("""{"code":200,"data":{"is_tracking":1}}""").trackingStatus())
    }

    @Test
    fun parsesEncryptedHistoryAndPreservesServerPage() {
        val value = """{"page":2,"total":39,"list":[{"id":"42"}]}"""
        val key = JmCryptoTool.md5Hex(timestamp + APP_DATA_SECRET).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        val encrypted = Base64.getEncoder().encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)))
        val list = payload("""{"code":200,"data":"$encrypted"}""").historyData()
        assertEquals(2, list.get("page").asInt)
        assertEquals(39, list.get("total").asInt)
        assertEquals("42", list.getAsJsonArray("list")[0].asJsonObject.get("id").asString)
    }

    @Test
    fun acceptsExplicitlyEmptyHistory() {
        val data = payload("""{"code":200,"data":{"list":[],"total":0}}""").historyData()
        assertEquals(0, data.getAsJsonArray("list").size())
    }

    @Test(expected = AccountPayloadException::class)
    fun missingHistoryListDoesNotStandForLastPage() {
        payload("""{"code":200,"data":{"total":0}}""").historyData()
    }

    @Test(expected = AccountPayloadException::class)
    fun rejectsHistoryWithoutValidAlbumIds() {
        payload("""{"code":200,"data":{"list":[{"name":"invalid"}],"total":1}}""").historyData()
    }

    @Test
    fun recognizesBusiness401BeforeReadingEncryptedData() {
        val result = runCatching { payload("""{"code":401,"data":"unused","errorMsg":"尚未登入"}""") }
        val error = result.exceptionOrNull() as AccountApiException
        assertEquals(401, error.status)
        assertTrue(error.loginRequired)
    }

    @Test(expected = AccountPayloadException::class)
    fun unknownTrackingResponseDoesNotStandForFalse() {
        payload("""{"code":200,"data":{"message":"OK"}}""").trackingStatus()
    }

    private fun payload(body: String) = EmbeddedAccountPayload.parse(200, body, timestamp)

    private val timestamp = "1760000000"
}
