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
    val baseUri = httpsSourceUrl(base) ?: return null
    val resolved = baseUri.resolve(path)
    return httpsSourceUrl(resolved.toASCIIString())?.toASCIIString()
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
