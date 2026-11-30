package br.com.andwele.sous.gateway.gemini

import br.com.andwele.sous.core.domain.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CloseReasonTest {
    @Test
    fun normalCloseHasNoFailure() {
        assertNull(closeReason(1000))
    }

    @Test
    fun protocolClosesNeverBlameTheKey() {
        listOf(1007, 1008, 1011).forEach { iCode -> assertEquals(FailureReason.UNAVAILABLE, closeReason(iCode)) }
    }

    @Test
    fun onlyHttp401Or403OnTheHandshakeIsUnauthorized() {
        assertEquals(FailureReason.UNAUTHORIZED, handshakeReason(401))
        assertEquals(FailureReason.UNAUTHORIZED, handshakeReason(403))
        assertEquals(FailureReason.UNAVAILABLE, handshakeReason(404))
        assertEquals(FailureReason.UNAVAILABLE, handshakeReason(null))
    }
}
