package com.nimku.proxy

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/** A slow, verified handshake is useful. A missing response is inconclusive. */
internal object TimeoutRecovery {
    const val RETRY_MS = 10_000
    private const val ATTEMPT_LIMIT_MS = 12_000L

    suspend fun probe(
        connectMs: Int,
        responseMs: Int,
        attempt: suspend (Int, Int) -> MtprotoChecker.CheckResult,
    ): MtprotoChecker.CheckResult {
        suspend fun bounded(connect: Int, read: Int) =
            withTimeoutOrNull(ATTEMPT_LIMIT_MS) { attempt(connect, read) }
                ?: MtprotoChecker.CheckResult(false, -1, "deadline", timedOut = true)

        val first = bounded(connectMs, responseMs)
        if (!first.timedOut) return first

        // Stagger retries so a brief outage does not synchronize all workers.
        delay(kotlin.random.Random.nextLong(300, 651))
        val second = bounded(RETRY_MS, RETRY_MS)
        return second.copy(
            retried = true,
            tcpMs = second.tcpMs ?: first.tcpMs.takeIf { second.timedOut },
            transport = second.transport ?: first.transport,
        )
    }
}
