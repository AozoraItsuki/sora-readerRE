package app.sorareader

import app.sorareader.data.source.json.fillEndpoint
import app.sorareader.data.source.json.resolveSourceUrl
import app.sorareader.domain.repository.httpsSourceUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SourceUrlHelpersTest {
    @Test
    fun httpsSourceUrl_onlyAllowsHttpsWithoutUserInfo() {
        assertNotNull(httpsSourceUrl("https://example.com/source.json"))
        assertNull(httpsSourceUrl("http://example.com/source.json"))
        assertNull(httpsSourceUrl("https://user:pass@example.com/source.json"))
    }

    @Test
    fun resolveSourceUrl_resolvesRelativeAgainstBase() {
        val resolved = resolveSourceUrl(
            "https://example.com/manifest.json",
            "/api/browse?q={q}&page={page}",
        )
        assertEquals("https://example.com/api/browse?q={q}&page={page}", resolved)
    }

    @Test
    fun resolveSourceUrl_keepsBracesUnencoded() {
        val resolved = resolveSourceUrl("https://example.com/manifest.json", "api/novel?url={url}")
        assertEquals("https://example.com/api/novel?url={url}", resolved)
    }

    @Test
    fun resolveSourceUrl_normalizesDotSegments() {
        val resolved = resolveSourceUrl("https://example.com/manifest.json", "../api/browse")
        assertEquals("https://example.com/api/browse", resolved)
    }

    @Test
    fun resolveSourceUrl_rejectsNonHttps() {
        assertNull(resolveSourceUrl("http://example.com/m.json", "/api/x"))
        assertNull(resolveSourceUrl("https://example.com/m.json", "http://evil.com/x"))
        assertNull(resolveSourceUrl("https://example.com/m.json", "javascript:alert(1)"))
    }

    @Test
    fun fillEndpoint_encodesQuery() {
        val filled = fillEndpoint("/search?q={q}&page={page}", "naruto", 2)
        assertEquals("/search?q=naruto&page=2", filled)
    }

    @Test
    fun fillEndpoint_blankTemplate_isNull() {
        assertNull(fillEndpoint(null, "q", 1))
        assertNull(fillEndpoint("", "q", 1))
    }

    @Test
    fun fillEndpoint_encodesReservedCharacters() {
        val filled = fillEndpoint("/search?q={q}", "a b&c", 1)
        assertEquals("/search?q=a%20b%26c", filled)
    }
}
