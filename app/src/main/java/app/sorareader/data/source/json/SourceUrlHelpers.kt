package app.sorareader.data.source.json

import app.sorareader.domain.repository.httpsSourceUrl
import java.net.URLEncoder

/**
 * Pure URL helpers for declarative JSON source endpoints.
 *
 * These functions have no Android or Ktor dependency so they can be unit-tested
 * directly on the JVM.
 *
 * Security rules:
 * - Only HTTPS base URLs are accepted.
 * - Relative endpoint templates are resolved against the manifest base URI.
 * - Results that escape HTTPS (http, userinfo, missing host) are rejected.
 * - Query/page substitution uses URL encoding; no script execution is involved.
 */
fun resolveSourceUrl(base: String, path: String): String? {
    // Any absolute URL template (with scheme) must itself be a valid HTTPS URL.
    if (path.matches(Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.*"))) return httpsSourceUrl(path)?.toASCIIString()
    val baseUri = httpsSourceUrl(base) ?: return null
    val authority = "${baseUri.scheme}://${baseUri.host}${if (baseUri.port > 0) ":" + baseUri.port else ""}"
    val target = when {
        path.startsWith("/") -> path
        baseUri.path.isEmpty() -> "/" + path
        else -> baseUri.path.substringBeforeLast('/', "") + "/" + path
    }
    val normalized = normalizePath(target)
    val result = "$authority$normalized"
    // Keep {q}/{page} braces raw (URI would reject them); only enforce HTTPS host.
    return result.takeIf { it.startsWith("https://") }
}

private val ABSOLUTE_URL = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")

/**
 * Joins and normalizes dot segments without percent-encoding placeholders such
 * as {q}/{page}, which kotlinx and URI.resolve would otherwise corrupt.
 */
private fun normalizePath(path: String): String {
    val queryIndex = path.indexOf('?')
    val rawPath = if (queryIndex >= 0) path.substring(0, queryIndex) else path
    val suffix = if (queryIndex >= 0) path.substring(queryIndex) else ""
    val segments = mutableListOf<String>()
    for (segment in rawPath.split("/")) {
        when (segment) {
            "", "." -> Unit
            ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
            else -> segments.add(segment)
        }
    }
    return buildString {
        append('/')
        segments.forEachIndexed { index, segment -> if (index > 0) append('/'); append(segment) }
        append(suffix)
    }
}

fun fillEndpoint(template: String?, query: String, page: Int): String? {
    if (template == null || template.isBlank()) return null
    val encoded = encodeQuery(query)
    return template
        .replace("{q}", encoded)
        .replace("{page}", page.toString())
}

internal fun fillSingleUrl(template: String?, target: String): String? {
    if (template == null || template.isBlank()) return null
    return template.replace("{url}", target)
}

private fun encodeQuery(value: String): String {
    val sb = StringBuilder()
    for (ch in value) {
        when {
            ch.isLetterOrDigit() -> sb.append(ch)
            ch == ' ' -> sb.append("%20")
            else -> sb.append(URLEncoder.encode(ch.toString(), "UTF-8"))
        }
    }
    return sb.toString()
}
