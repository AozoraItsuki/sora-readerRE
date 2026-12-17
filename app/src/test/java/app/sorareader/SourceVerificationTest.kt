package app.sorareader

import app.sorareader.domain.repository.httpsSourceUrl
import app.sorareader.domain.repository.isChallengeResponse
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceVerificationTest {
    @Test
    fun challengeResponse_requiresManualVerification() {
        assertTrue(isChallengeResponse(403, "<title>Just a moment... turnstile</title>", null))
        assertTrue(isChallengeResponse(200, "normal payload", "challenge"))
        assertFalse(isChallengeResponse(403, "normal error", null))
    }

    @Test
    fun sourceUrl_onlyAllowsHttpsWithoutUserInfo() {
        assertNotNull(httpsSourceUrl("https://example.com/source.json"))
        assertFalse(httpsSourceUrl("http://example.com/source.json") != null)
        assertFalse(httpsSourceUrl("https://user:pass@example.com/source.json") != null)
    }
}
