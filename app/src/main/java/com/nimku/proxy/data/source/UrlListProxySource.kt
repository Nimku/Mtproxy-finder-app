package com.nimku.proxy.data.source

import com.nimku.proxy.data.remote.HttpSupport
import com.nimku.proxy.domain.model.RawProxyEntry
import com.nimku.proxy.domain.model.SourceKind
import com.nimku.proxy.domain.parser.ProxyParser
import com.nimku.proxy.domain.source.ProxySource
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient

class UrlListProxySource(
    override val id: String,
    override val displayName: String,
    private val urls: List<String>,
    override val kind: SourceKind = SourceKind.GITHUB_RAW,
    override val enabledByDefault: Boolean = true
) : ProxySource {

    override suspend fun fetch(client: OkHttpClient): List<RawProxyEntry> {
        for (url in urls.distinct()) {
            currentCoroutineContext().ensureActive()
            val downloaded = HttpSupport.downloadWithRetry(
                client = client,
                urls = listOf(url),
                enforceSafeUrl = kind == SourceKind.USER_CUSTOM
            ) ?: continue
            // Some mirrors return HTTP 200 with a placeholder page or an empty snapshot.
            val entries = ProxyParser.parse(downloaded.first, id, displayName)
            if (entries.isNotEmpty()) return entries
        }
        return emptyList()
    }
}
