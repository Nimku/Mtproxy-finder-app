package com.nimku.proxy.domain.source

import com.nimku.proxy.data.source.KortCollectorSource
import com.nimku.proxy.domain.model.SourceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxySourceRegistryTest {

    @Test
    fun backgroundSourcesAreExplicitAndContainCollector() {
        val sources = ProxySourceRegistry.backgroundRefreshSources()

        assertTrue(sources.any { it.id == KortCollectorSource.ID })
        assertEquals(sources.map { it.id }.distinct(), sources.map { it.id })
        assertFalse(sources.any { it.id == "kort_ru" || it.id == "kort_eu" })
    }

    @Test
    fun legacyKortAllResolvesToVerifiedSource() {
        assertEquals(KortCollectorSource.ID, ProxySourceRegistry.byId("kort_all")?.id)
    }

    @Test
    fun rollingGithubListsAreUniqueAndEnabledForManualScans() {
        val ids = setOf("tgmtproxy", "therealwh_verified", "suryadev_mtproto", "leshchenko_tgproxy")
        val sources = ProxySourceRegistry.enabled().filter { it.id in ids }
        assertEquals(ids, sources.map { it.id }.toSet())
        assertEquals(ids.size, sources.size)
        assertTrue(sources.all { it.kind == SourceKind.GITHUB_RAW })
        assertTrue(ProxySourceRegistry.backgroundRefreshSources().none { it.id in ids })
    }
}
