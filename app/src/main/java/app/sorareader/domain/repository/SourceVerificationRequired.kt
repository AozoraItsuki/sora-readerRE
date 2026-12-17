package app.sorareader.domain.repository

import java.net.URI

class SourceVerificationRequired(val url: String) : Exception("Source verification is required")

fun isChallengeResponse(statusCode: Int, body: String, mitigatedHeader: String?): Boolean {
    if (mitigatedHeader.equals("challenge", ignoreCase = true)) return true
    if (statusCode !in setOf(403, 429, 503)) return false
    val lower = body.lowercase()
    return listOf("challenges.cloudflare.com", "cf-chl-", "challenge-platform", "turnstile")
        .any(lower::contains)
}

internal fun httpsSourceUrl(url: String): URI? = runCatching { URI(url) }.getOrNull()?.takeIf {
    it.scheme.equals("https", ignoreCase = true) && it.host != null && it.rawUserInfo == null
}
