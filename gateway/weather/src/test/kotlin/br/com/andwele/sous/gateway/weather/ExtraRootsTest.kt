package br.com.andwele.sous.gateway.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class ExtraRootsTest {

    @Test
    fun theBundledRootIsIsrgRootX1() {
        val cRoot = isrgRootX1()

        val sFingerprint = MessageDigest.getInstance("SHA-256").digest(cRoot.encoded)
            .joinToString(":") { "%02X".format(it) }
        assertEquals(ISRG_X1_SHA256, sFingerprint)
        assertEquals("CN=ISRG Root X1,O=Internet Security Research Group,C=US", cRoot.subjectX500Principal.name)
    }

    @Test
    fun theTrustManagerKeepsTheSystemRootsAndAddsX1() {
        val lsIssuers = extraRootsTrustManager().acceptedIssuers.toList()

        assertTrue(isrgRootX1() in lsIssuers)
        assertTrue("system roots kept", lsIssuers.size > 1)
    }
}

private const val ISRG_X1_SHA256 =
    "96:BC:EC:06:26:49:76:F3:74:60:77:9A:CF:28:C5:A7:CF:E8:A3:C0:AA:E1:1A:8F:FC:EE:05:C0:BD:DF:08:C6"
