package com.nimku.proxy

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ResultSnapshotTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun largeListsSurviveRecreationWithOrderingAndMetadata() {
        val store = ResultSnapshot(folder.root)
        val rows = List(15_000) {
            ProxyWithPing("tg://proxy?server=example.org&port=443&secret=" + it.toString().padStart(32, '0'),
                it + 1, "شبکه", priorityRank = it)
        }
        val token = store.save(rows)
        assertTrue(token.length < 64)
        assertEquals(rows, ResultSnapshot(folder.root).load(token))
        assertTrue(store.remove(token))
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test fun concurrentScreensUseDifferentSnapshotsAndKeepStableKeys() {
        val store = ResultSnapshot(folder.root)
        val a = ProxyWithPing("a", 9000)
        val b = ProxyWithPing("b", 0)
        val one = store.save(listOf(a, a, b))
        val two = store.save(listOf(b))
        assertEquals(listOf(a, b), store.load(one))
        store.remove(one)
        assertEquals(listOf(b), store.load(two))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidTokenCannotSelectAnArbitraryFile() {
        ResultSnapshot(folder.root).load("../file")
    }
}
