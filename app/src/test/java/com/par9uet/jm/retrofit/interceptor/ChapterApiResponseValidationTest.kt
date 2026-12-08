package com.par9uet.jm.retrofit.interceptor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterApiResponseValidationTest {
    @Test
    fun chapterTemplateRequiresActualImagePayload() {
        val validTemplate = """
            <script>
              const result = {"images":["001.jpg"]};
              const config = {"imghost":"https://img.example","jmid":"123","cache":""};
            </script>
        """.trimIndent()

        assertTrue(isUsableChapterTemplatePayload(200, validTemplate))
        assertFalse(isUsableChapterTemplatePayload(500, validTemplate))
        assertFalse(
            isUsableChapterTemplatePayload(
                200,
                """<div>TPERROR:10049(403)</div>""",
            ),
        )
        assertFalse(
            isUsableChapterTemplatePayload(
                404,
                """<html><title>404 Not Found</title></html>""",
            ),
        )
    }

    @Test
    fun apiDomainMustReturnSuccessfulBusinessEnvelope() {
        assertTrue(
            isUsableApiResponsePayload(
                code = 200,
                contentType = "application/json",
                bodyPreview = """{"code":200,"data":{}}""",
            ),
        )
        assertFalse(
            isUsableApiResponsePayload(
                code = 200,
                contentType = "application/json",
                bodyPreview = """{"code":401,"errorMsg":"Not legal request."}""",
            ),
        )
        assertFalse(
            isUsableApiResponsePayload(
                code = 200,
                contentType = "text/html",
                bodyPreview = """<html><title>404 Not Found</title></html>""",
            ),
        )
    }

    @Test
    fun chapterFailureSelectionPrefersReadableRejectionOverHttp404() {
        assertTrue(
            chapterTemplateFailurePriority(200, """<div>TPERROR:10049(403)</div>""") >
                chapterTemplateFailurePriority(404, """<html><h1>404 Not Found</h1></html>"""),
        )
        assertEquals(
            4,
            chapterTemplateFailurePriority(
                200,
                """<script>const result={"images":["001.jpg"]}; const config={};</script>""",
            ),
        )
    }

    @Test
    fun chapterTemplateAlwaysAdvancesOnHttpErrorOrInvalid200Page() {
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = true,
                builtInMultiHostRouting = false,
                hasApiEnvelope = false,
                responseCode = 500,
                responseIsSuccessful = false,
            ),
        )
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = true,
                builtInMultiHostRouting = false,
                hasApiEnvelope = false,
                responseCode = 200,
                responseIsSuccessful = true,
            ),
        )
    }

    @Test
    fun automaticApiRoutingRetriesBadHostsButNotBusinessJsonErrors() {
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = true,
                hasApiEnvelope = false,
                responseCode = 200,
                responseIsSuccessful = true,
            ),
        )
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = true,
                hasApiEnvelope = false,
                responseCode = 503,
                responseIsSuccessful = false,
            ),
        )
        assertFalse(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = true,
                hasApiEnvelope = true,
                responseCode = 403,
                responseIsSuccessful = false,
            ),
        )
    }

    @Test
    fun manualApiRoutingOnlyRetriesExplicitNotFound() {
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = false,
                hasApiEnvelope = false,
                responseCode = 404,
                responseIsSuccessful = false,
            ),
        )
        assertFalse(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = false,
                hasApiEnvelope = false,
                responseCode = 500,
                responseIsSuccessful = false,
            ),
        )
        assertTrue(
            shouldTryAlternateApiHost(
                isChapterTemplate = false,
                builtInMultiHostRouting = true,
                hasApiEnvelope = false,
                responseCode = 500,
                responseIsSuccessful = false,
            ),
        )
    }
}
