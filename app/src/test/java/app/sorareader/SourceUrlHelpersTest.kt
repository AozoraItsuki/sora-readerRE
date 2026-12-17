package app.sorareader

import app.sorareader.data.source.json.SourceUrlHelpers
import app.sorareader.domain.repository.httpsSourceUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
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
        val resolved = SourceUrlHelpers.resolveSourceUrl(
            "https://example.com/manifest.json", "/api/browse?q={q}&page={page}"
        )
        assertEquals("https://example.com/api/browse?q={q}&page={page}", resolved)
    }

    @Test
    fun resolveSourceUrl_rejectsNonHttps() {
        assertNull(SourceUrlHelpers.resolveSourceUrl("http://example.com/m.json", "/api/x"))
        assertNull(SourceUrlHelpers.resolveSourceUrl("https://example.com/m.json", "http://evil.com/x"))
    }

    @Test
    fun fillEndpoint_encodesQuery() {
        val filled = SourceUrlHelpers.fillEndpoint(
            "/search?q={q}&page={page}", "naruto", 2
        )
        assertEquals("/search?q=naruto&page=2", filled)
    }

    @Test
    fun fillEndpoint_blankTemplate_isNull() {
        assertNull(SourceUrlHelpers.fillEndpoint(null, "q", 1))
        assertNull(SourceUrlHelpers.fillEndpoint("", "q", 1))
    }
}
