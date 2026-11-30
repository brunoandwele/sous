package br.com.andwele.sous.gateway.gemini

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class LiveRequestTest {
    /** Built at runtime so no key-shaped literal sits in the source for the secret scanners. */
    private val sFakeKey = "AQ." + "Ab8cd0123456789-_efghijklmnop"

    @Test
    fun theKeyTravelsInTheHeaderNeverInTheUrl() {
        val cRequest = liveRequest(sFakeKey)!!

        assertEquals(sFakeKey, cRequest.header("x-goog-api-key"))
        assertFalse(cRequest.url.toString().contains(sFakeKey))
        assertNull(cRequest.url.queryParameter("key"))
    }

    @Test
    fun aKeyThatCannotBeAHeaderIsRefused() {
        assertNull(liveRequest("AQ.line\nbreak"))
    }
}
