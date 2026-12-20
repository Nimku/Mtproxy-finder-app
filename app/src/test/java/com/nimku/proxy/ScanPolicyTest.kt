package com.nimku.proxy

import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

class ScanPolicyTest {
    @Test fun previewLinks() {
        val raw = "tg%3a%2f%2fproxy%3fserver%3dexample.org&#x26;port=443%26amp;secret=abc"
        assertEquals("tg://proxy?server=example.org&port=443&secret=abc",
            com.nimku.proxy.data.source.normalizePreview(raw))
    }
    @Test fun weakDevice() {
        assertEquals(4, ScanPolicy.choose(8, true, false, 50, false).workers)
    }

    @Test fun slowLink() {
        val fast = ScanPolicy.choose(8, false, false, 60, false)
        val slow = ScanPolicy.choose(8, false, true, 600, true)
        assertTrue(slow.workers < fast.workers)
        assertTrue(slow.connectMs > fast.connectMs)
        assertTrue(slow.responseMs <= 3500)
    }

    @Test fun secrets() {
        val key = "ab".repeat(16)
        assertTrue(MtprotoChecker.decodeSecret("ee" + key.drop(2))!!.plain)
        assertTrue(MtprotoChecker.decodeSecret("dd" + key.drop(2))!!.plain)
        assertFalse(MtprotoChecker.decodeSecret("dd$key")!!.plain)
        assertTrue(MtprotoChecker.decodeSecret("ee" + key + "616263")!!.isFakeTls)
    }

    private fun local(tcp: Boolean, prefix: String = "") = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1")).use { server ->
        server.soTimeout = 3000
        val peer = thread { server.accept().close() }
        val secret = MtprotoChecker.decodeSecret(prefix + "01".repeat(16))!!
        val result = MtprotoChecker.measure(MtprotoChecker.ParsedProxy("127.0.0.1", server.localPort, secret), 900, 900, tcp)
        peer.join(3500)
        result
    }

    @Test fun tcpOnly() {
        val result = local(true)
        assertTrue(result.ok)
        assertEquals(result.tcpMs, result.rttMs)
        assertNull(result.transport)
    }

    @Test fun tcpIsNotTelegram() {
        val result = local(false)
        assertFalse(result.ok)
        assertNotNull(result.tcpMs)
        assertEquals(MtprotoChecker.Mode.ABRIDGED, result.transport)
        assertEquals(MtprotoChecker.Mode.SECURE, local(false, "dd").transport)
        assertEquals(MtprotoChecker.Mode.FAKETLS, local(false, "ee").transport)
    }
}
