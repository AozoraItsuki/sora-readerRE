package app.sorareader.data.source.json

import app.sorareader.domain.repository.httpsSourceUrl
import java.net.URLEncoder
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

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
    // Absolute templates are allowed only when they are valid HTTPS URLs.
    if (ABSOLUTE_URL.matches(path)) return httpsSourceUrl(path)?.toASCIIString()
    val baseUri = httpsSourceUrl(base) ?: return null
    val authority = buildString {
        append(baseUri.scheme).append("://").append(baseUri.host)
        if (baseUri.port > 0) append(':').append(baseUri.port)
    }
    val target = when {
        path.startsWith("/") -> path
        baseUri.path.isEmpty() -> "/" + path
        else -> baseUri.path.substringBeforeLast('/', "") + "/" + path
    }
    return httpsSourceUrl(authority + normalizePath(target))?.toASCIIString()
}

private val ABSOLUTE_URL = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")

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
    if (template.isNullOrBlank()) return null
    val encoded = URLEncoder.encode(query, "UTF-8")
    return template
        .replace("{q}", encoded)
        .replace("{page}", page.toString())
}

internal fun fillSingleUrl(template: String?, target: String): String? {
    if (template.isNullOrBlank()) return null
    return template.replace("{url}", target)
}

internal object EndpointCache {
    private val lock = Any()
    private var cached: Pair<TimeMark, Any?>? = null
    fun <T> getOrCompute(maxAge: Int = 1, compute: () -> T): T {
        synchronized(lock) {
            cached?.let { (loadedAt, payload) ->
                if (loadedAt.elapsedNow() < maxAge.minutes) return payload as T
            }
            val result = compute()
            cached = TimeSource.Monotonic.markNow() to result
            return result
        }
    }
    fun clear() = synchronized(lock) { cached = null }
}
