package com.nimku.proxy

import com.nimku.proxy.MtprotoChecker.CheckResult
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class TimeoutRecoveryTest {
    private val timeout = CheckResult(false, -1, tcpMs = 1030, timedOut = true)

    @Test fun realReadTimeoutIsRecognizedWithoutMatchingErrorText() {
        val loopback = java.net.InetAddress.getByName("127.0.0.1")
        java.net.ServerSocket(0, 1, loopback).use { server ->
            // The kernel accepts the TCP connection, but no application data is sent back.
            val proxy = MtprotoChecker.ParsedProxy("127.0.0.1", server.localPort,
                MtprotoChecker.decodeSecret("01".repeat(16))!!)
            val result = MtprotoChecker.measure(proxy, 1000, 800, false)
            assertFalse(result.ok)
            assertNotNull(result.tcpMs)
            assertTrue(result.timedOut)
        }
    }

    @Test fun dnsFailureDuringRetryDoesNotReuseTcpTimingOrCountAsDead() = runTest {
        var calls = 0
        val result = TimeoutRecovery.probe(900, 1500) { _, _ ->
            if (++calls == 1) timeout else CheckResult(false, -1, networkUnavailable = true)
        }
        assertTrue(result.inconclusive && result.retried)
        assertNull(result.tcpMs)
        assertFalse(ProxyObservation("test", result.ok, result.rttMs, result.inconclusive).confirmedFailure)
    }

    @Test fun definitiveFailureAfterTimeoutUsesOnlySecondAttempt() = runTest {
        var calls = 0
        val result = TimeoutRecovery.probe(900, 1500) { _, _ ->
            if (++calls == 1) timeout else CheckResult(false, -1, "refused")
        }
        assertFalse(result.inconclusive)
        assertNull(result.tcpMs)
        assertTrue(ProxyObservation("test", result.ok, result.rttMs, result.inconclusive).confirmedFailure)
    }

    @Test fun highLatencyDoesNotTriggerRetry() = runTest {
        for (ms in listOf(1000, 6000, 8000, 9999)) {
            var calls = 0
            val result = TimeoutRecovery.probe(1200, 1800) { _, _ ->
                calls++
                CheckResult(true, ms)
            }
            assertEquals(1, calls)
            assertTrue(result.ok)
            assertEquals(ms, result.rttMs)
        }
    }

    @Test fun secondChanceUsesLongerTimeoutAndOnlySuccessfulRtt() = runTest {
        val calls = mutableListOf<Pair<Int, Int>>()
        val result = TimeoutRecovery.probe(1200, 1800) { connect, read ->
            calls.add(connect to read)
            if (calls.size == 1) timeout else {
                delay(9500)
                CheckResult(true, 9500, tcpMs = 4100)
            }
        }
        assertEquals(listOf(1200 to 1800, 10000 to 10000), calls)
        assertTrue(result.ok && result.retried && !result.timedOut)
        assertEquals(9500, result.rttMs)
        assertEquals(4100, result.tcpMs)
    }

    @Test fun repeatedTimeoutIsNotAConfirmedFailure() = runTest {
        var calls = 0
        val result = TimeoutRecovery.probe(900, 1500) { _, _ ->
            if (++calls == 1) timeout else CheckResult(false, -1, timedOut = true)
        }
        assertEquals(2, calls)
        assertFalse(result.ok)
        assertTrue(result.timedOut && result.retried)
        assertEquals(1030, result.tcpMs)
        assertFalse(ProxyObservation("test", result.ok, result.rttMs, result.timedOut).confirmedFailure)
    }

    @Test fun neverRetriesInvalidProtocolResponses() = runTest {
        var calls = 0
        val result = TimeoutRecovery.probe(1200, 1800) { _, _ ->
            calls++
            CheckResult(false, -1, "invalid response")
        }
        assertEquals(1, calls)
        assertFalse(result.timedOut || result.retried || result.ok)
    }

    @Test fun deadlinePreventsEndlessWait() = runTest {
        var calls = 0
        val result = TimeoutRecovery.probe(1000, 1500) { _, _ ->
            calls++
            awaitCancellation()
        }
        assertTrue(result.timedOut)
        assertEquals(2, calls)
    }

    @Test fun stopDuringBackoffPreventsRetry() = runTest {
        var calls = 0
        val task = launch(start = CoroutineStart.UNDISPATCHED) {
            TimeoutRecovery.probe(1200, 1800) { _, _ -> calls++; timeout }
        }
        task.cancelAndJoin()
        assertTrue(task.isCancelled)
        assertEquals(1, calls)
    }
}
