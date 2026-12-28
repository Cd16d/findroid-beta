package dev.jdtech.jellyfin.platform

/**
 * Reusable log redaction utility shared across Android and Desktop targets to ensure passwords,
 * PINs, access tokens, Quick Connect secrets, authorization headers, and sensitive query parameters
 * are never written to console or disk logs.
 */
object LogSanitizer {
    const val REDACTED = "[REDACTED]"

    private val sensitiveParamNames =
        "api_key|apikey|token|access_token|accesstoken|password|passwd|pwd|pin|secret|authorization|x-emby-token|x-mediabrowser-token|signature|sig"

    // Matches userinfo credentials in URLs like https://user:pass@host/path
    private val urlUserInfoRegex = Regex("""(://)([^/@\s]+)@""")

    // Matches query parameters like ?api_key=abc or &Token=xyz
    private val queryParamRegex =
        Regex(
            pattern = """([?&](?:$sensitiveParamNames)=)([^&#\s"'\\]+)""",
            option = RegexOption.IGNORE_CASE,
        )

    // Matches HTTP Authorization header values (Bearer, Basic, MediaBrowser, etc.)
    private val authHeaderRegex =
        Regex(
            pattern =
                """(\b(?:authorization|x-emby-token|x-mediabrowser-token)\s*[:=]\s*)([^\r\n,;]+)""",
            option = RegexOption.IGNORE_CASE,
        )

    // Matches standalone Bearer tokens even without an Authorization header prefix
    private val bearerTokenRegex =
        Regex(
            pattern = """(\bBearer\s+)([A-Za-z0-9._~+/=-]+)""",
            option = RegexOption.IGNORE_CASE,
        )

    // Matches MediaBrowser / Jellyfin Token="..." pairs inside headers or strings
    private val quotedTokenAttrRegex =
        Regex(
            pattern =
                """(\b(?:token|access_token|accesstoken|api_key|apikey|password|passwd|pwd|pin|secret)\s*=\s*")([^"]*)(")""",
            option = RegexOption.IGNORE_CASE,
        )

    // Matches JSON string fields like "Password":"secret", "AccessToken":"abc", "Pin":"1234"
    private val jsonStringFieldRegex =
        Regex(
            pattern =
                """("(?:password|passwd|pwd|pin|token|access_token|accesstoken|api_key|apikey|secret|authorization|quickconnectsecret|quick_connect_secret)"\s*:\s*")([^"]*)(")""",
            option = RegexOption.IGNORE_CASE,
        )

    // Matches plain key=value or key: value tokens outside query strings
    private val keyValueRegex =
        Regex(
            pattern =
                """(\b(?:password|passwd|pwd|pin|api_key|apikey|access_token|accesstoken|quickconnectsecret|quick_connect_secret|secret|token)\s*[:=]\s*)([^\s,;'"&}\]]+)""",
            option = RegexOption.IGNORE_CASE,
        )

    /** Redacts credentials and sensitive query parameters from a URL string. */
    fun sanitizeUrl(url: String): String {
        if (url.isBlank()) return url
        var result = urlUserInfoRegex.replace(url) { "${it.groupValues[1]}$REDACTED@" }
        result = queryParamRegex.replace(result) { "${it.groupValues[1]}$REDACTED" }
        return result
    }

    /** Redacts headers, credentials, JSON secrets, key/value tokens, and URL query secrets. */
    fun sanitizeMessage(message: String): String {
        if (message.isBlank()) return message
        var result = sanitizeUrl(message)
        result =
            jsonStringFieldRegex.replace(result) {
                "${it.groupValues[1]}$REDACTED${it.groupValues[3]}"
            }
        result =
            quotedTokenAttrRegex.replace(result) {
                "${it.groupValues[1]}$REDACTED${it.groupValues[3]}"
            }
        result = authHeaderRegex.replace(result) { "${it.groupValues[1]}$REDACTED" }
        result = bearerTokenRegex.replace(result) { "${it.groupValues[1]}$REDACTED" }
        result =
            keyValueRegex.replace(result) { match ->
                val value = match.groupValues[2]
                if (value == REDACTED) match.value else "${match.groupValues[1]}$REDACTED"
            }
        return result
    }

    /**
     * Returns a throwable whose message has been sanitized while preserving the original stack
     * trace when redaction is needed; otherwise returns [throwable] unchanged.
     */
    fun sanitizeThrowable(throwable: Throwable?): Throwable? {
        if (throwable == null) return null
        val originalMessage = throwable.message ?: return throwable
        val sanitizedMessage = sanitizeMessage(originalMessage)
        if (sanitizedMessage == originalMessage) return throwable
        return SanitizedLogThrowable(
            originalType = throwable::class.simpleName ?: "Throwable",
            sanitizedMessage = sanitizedMessage,
            original = throwable,
        )
    }

    private class SanitizedLogThrowable(
        originalType: String,
        sanitizedMessage: String,
        original: Throwable,
    ) : Throwable("$originalType: $sanitizedMessage") {
        init {
            stackTrace = original.stackTrace
        }
    }
}
