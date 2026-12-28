package dev.jdtech.jellyfin.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LogSanitizerTest {
    @Test
    fun `sanitizeUrl redacts api_key, token, and userinfo while preserving safe params`() {
        val url =
            "https://alice:s3cr3t@jellyfin.local/Videos/123/stream.mkv?static=true&api_key=abc123&Token=xyz987&MediaSourceId=ms1"
        val sanitized = LogSanitizer.sanitizeUrl(url)

        assertFalse(sanitized.contains("alice:s3cr3t"))
        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("xyz987"))
        assertTrue(sanitized.contains("https://${LogSanitizer.REDACTED}@jellyfin.local/"))
        assertTrue(sanitized.contains("static=true"))
        assertTrue(sanitized.contains("api_key=${LogSanitizer.REDACTED}"))
        assertTrue(sanitized.contains("Token=${LogSanitizer.REDACTED}"))
        assertTrue(sanitized.contains("MediaSourceId=ms1"))
    }

    @Test
    fun `sanitizeUrl leaves clean urls unchanged`() {
        val url = "https://jellyfin.example.com/Items/42/Images/Primary?maxWidth=480&quality=90"
        assertEquals(url, LogSanitizer.sanitizeUrl(url))
    }

    @Test
    fun `sanitizeMessage redacts auth headers, bearer tokens, json secrets, and pins`() {
        val message =
            """Authorization: MediaBrowser Client="Findroid", Token="tok_secret_123" | """ +
                """Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig | """ +
                """{"Password":"myPassword1","AccessToken":"acc_tok_9","QuickConnectSecret":"qc_secret_77","Pin":"4321"} | """ +
                """pin=9876 password=hunter2"""

        val sanitized = LogSanitizer.sanitizeMessage(message)

        assertFalse(sanitized.contains("tok_secret_123"))
        assertFalse(sanitized.contains("eyJhbGciOiJIUzI1NiJ9.payload.sig"))
        assertFalse(sanitized.contains("myPassword1"))
        assertFalse(sanitized.contains("acc_tok_9"))
        assertFalse(sanitized.contains("qc_secret_77"))
        assertFalse(sanitized.contains("4321"))
        assertFalse(sanitized.contains("9876"))
        assertFalse(sanitized.contains("hunter2"))
        assertTrue(sanitized.contains(LogSanitizer.REDACTED))
    }

    @Test
    fun `sanitizeThrowable preserves clean throwables and redacts sensitive messages`() {
        val clean = IllegalStateException("Network timeout")
        assertSame(clean, LogSanitizer.sanitizeThrowable(clean))

        val sensitive =
            IllegalStateException("Request failed for https://host/stream?api_key=superSecretKey")
        val sanitized = LogSanitizer.sanitizeThrowable(sensitive)
        assertTrue(sanitized?.message?.contains("superSecretKey") == false)
        assertTrue(sanitized?.message?.contains(LogSanitizer.REDACTED) == true)
        assertEquals(sensitive.stackTrace.size, sanitized?.stackTrace?.size)
    }
}
