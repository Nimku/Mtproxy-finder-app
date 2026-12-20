package com.nimku.proxy

import com.nimku.proxy.domain.model.SecretType
import com.nimku.proxy.domain.parser.ProxyParser
import com.nimku.proxy.data.source.UrlListProxySource
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class ScanRegressionTest {
    private val prefix = "tg://proxy?server=example.org&port=443&secret="

    @Test fun plainHexWithTransportLikePrefix() {
        for (marker in listOf("dd", "ee", "DD", "EE")) {
            val value = marker + "01".repeat(15)
            assertEquals(SecretType.PLAIN, ProxyParser.classifySecret(value))
            assertTrue(MtprotoChecker.parseProxy(prefix + value)!!.secret.plain)
        }
    }

    @Test fun preservePlusAndBase64CaseAcrossParsingAndDeduplication() {
        val raw = ByteArray(16) { 0xfb.toByte() }
        val value = Base64.getEncoder().encodeToString(raw)
        val other = value.replaceFirst('v', 'V')
        assertNotEquals(value, other)
        val links = ProxyParser.parse(prefix + value + "\n" + prefix + other + "\n" + prefix + value.replace("+", "%2B"))
        assertEquals(2, links.size)
        assertEquals(value, links.first().secret)
        assertArrayEquals(raw, MtprotoChecker.parseProxy(links.first().url)!!.secret.raw)
        assertEquals(2, ProxyManager.deduplicateProxies(links.map { it.url }).size)
    }

    @Test fun unpaddedUrlSafeSecretsWorkInPlainLists() {
        val raw = ByteArray(16) { 0xff.toByte() }
        val value = Base64.getUrlEncoder().withoutPadding().encodeToString(raw)
        val entry = ProxyParser.parse("example.org:443:$value").single()
        assertEquals(SecretType.PLAIN, entry.secretType)
        assertArrayEquals(raw, MtprotoChecker.parseProxy(entry.url)!!.secret.raw)
    }

    @Test fun rejectMalformedHostFromDecodedQuery() {
        assertNull(ProxyParser.fromUrl(prefix.replace("example.org", "example.org%26port%3D5") + "01".repeat(16)))
    }

    @Test fun publicScanRejectsLocalNetworksBeforeConnect() = runBlocking {
        for (host in listOf("127.0.0.1", "::1", "192.168.1.1", "169.254.1.1")) {
            val parsed = MtprotoChecker.parseProxy(prefix.replace("example.org", host) + "ab".repeat(16))!!
            val result = MtprotoChecker.measurePublic(parsed, 900, 900, true)
            assertFalse(result.ok)
            assertNull(result.tcpMs)
            assertEquals("non_public_address", result.error)
        }
    }

    @Test fun skipEmptySuccessfulMirror() = runBlocking {
        val attempts = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            attempts.add(request.url.host)
            val text = if (request.url.host == "a.example") "No proxies available yet. The feed is being refreshed." else prefix + "01".repeat(16)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(text.toResponseBody()).build()
        }.build()
        val source = UrlListProxySource("feed", "Feed", listOf("https://a.example", "https://b.example"))
        assertEquals("example.org", source.fetch(client).single().host)
        assertEquals(listOf("a.example", "b.example"), attempts)
    }

    @Test fun clipboardPreservesOrderAndRejectsOversizeWithoutTruncation() {
        assertEquals("one\ntwo", clipboardBatch(sequenceOf("one", "two")))
        assertNull(clipboardBatch(emptySequence()))
        assertNull(clipboardBatch(sequenceOf("a".repeat(200_000), "b")))
    }
}
