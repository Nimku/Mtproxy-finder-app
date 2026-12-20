package com.nimku.proxy.domain.source

import com.nimku.proxy.data.remote.HttpSupport
import com.nimku.proxy.data.source.KortCollectorSource
import com.nimku.proxy.data.source.MtproXyzSource
import com.nimku.proxy.data.source.TelegramMegaSource
import com.nimku.proxy.data.source.TelegramWebPreviewSource
import com.nimku.proxy.data.source.UrlListProxySource
import com.nimku.proxy.domain.model.SourceKind

object ProxySourceRegistry {

    /** Встроенные источники. TG: [MtproXyzSource] (hookzof → mtpro.xyz) + [TelegramMegaSource]. */
    fun builtIn(): List<ProxySource> =
        listOf(
            // hookzof/socks5_list → mtpro.xyz (~50 MTProto, без t.me)
            MtproXyzSource(),
            // TG mega — скрейпы каналов + зеркала
            TelegramMegaSource(),
            UrlListProxySource(
                id = "solispirit",
                displayName = "SoliSpirit Mega",
                urls =
                    HttpSupport.githubCdnUrls("SoliSpirit", "mtproto", "master", "all_proxies.txt"),
            ),
            KortCollectorSource(),
            KortCollectorSource(regionFilter = "ru", id = "kort_ru", displayName = "RU (Kort)"),
            KortCollectorSource(regionFilter = "eu", id = "kort_eu", displayName = "EU (Kort)"),
            KortCollectorSource(regionFilter = "us", id = "kort_us", displayName = "US (Kort)"),
            KortCollectorSource(
                regionFilter = "asia",
                id = "kort_asia",
                displayName = "Asia (Kort)",
            ),
            UrlListProxySource(
                id = "surfboard",
                displayName = "SurfboardV2ray",
                urls =
                    HttpSupport.githubCdnUrls("Surfboardv2ray", "TGProto", "main", "proxies.txt") +
                        HttpSupport.githubCdnUrls(
                            "Surfboardv2ray",
                            "TGProto",
                            "main",
                            "proxies-tested.txt",
                        ),
            ),
            UrlListProxySource(
                id = "shablin_valid",
                displayName = "Shablin latency-sorted",
                urls =
                    HttpSupport.githubCdnUrls(
                        "nimku",
                        "mtproxy-finder-app",
                        "main",
                        "proxy-feeds/shablin_valid.txt",
                    ) +
                        HttpSupport.githubCdnUrls(
                            "shablin",
                            "mtproto-proxy",
                            "main",
                            "data/valid_proxy.txt",
                        ),
            ),
            UrlListProxySource(
                id = "mtpf_mirrored",
                displayName = "Nimku Proxy mirrored feeds",
                urls =
                    HttpSupport.githubCdnUrls(
                        "nimku",
                        "mtproxy-finder-app",
                        "main",
                        "proxy-feeds/mtproto_merged.txt",
                    ),
                enabledByDefault = false,
            ),
            UrlListProxySource(
                id = "aliilapro",
                displayName = "ALIILAPRO",
                urls =
                    HttpSupport.githubCdnUrls(
                        "nimku",
                        "mtproxy-finder-app",
                        "main",
                        "proxy-feeds/aliilapro_mtproto.txt",
                    ) +
                        HttpSupport.githubCdnUrls(
                            "ALIILAPRO",
                            "MTProtoProxy",
                            "main",
                            "mtproto.txt",
                        ),
            ),
            UrlListProxySource(
                id = "argh94_scraper",
                displayName = "Argh94 Scraper",
                urls =
                    HttpSupport.githubCdnUrls(
                        "Argh94",
                        "telegram-proxy-scraper",
                        "main",
                        "proxy.txt",
                    ),
            ),
            UrlListProxySource(
                id = "grim1313",
                displayName = "Grim1313 list",
                urls =
                    HttpSupport.githubCdnUrls(
                        "Grim1313",
                        "mtproto-for-telegram",
                        "master",
                        "all_proxies.txt",
                    ),
            ),
            // The priority source (Constants.PRIORITY_SOURCE_ID): its first
            // PRIORITY_SOURCE_COUNT entries are checked and shown ahead of every other result,
            // so it has to reflect what upstream publishes *now*. Read upstream directly and
            // freshness-first: leading with our own proxy-feeds mirror pinned the list to a
            // snapshot that only refreshes on a schedule, and jsDelivr/githack cache a branch
            // ref for hours on top of that — together that served hours-old "priority" proxies.
            // Both cached mirrors stay on as fallbacks for regions where raw.githubusercontent
            // is blocked.
            UrlListProxySource(
                id = "dubblebyte",
                displayName = "Dubblebyte free MTProto",
                urls =
                    HttpSupport.freshnessCriticalUrls(
                        "dubblebyte",
                        "free-mtproto-proxies",
                        "main",
                        "all_proxies.txt",
                    ) +
                        HttpSupport.githubCdnUrls(
                            "nimku",
                            "mtproxy-finder-app",
                            "main",
                            "proxy-feeds/dubblebyte_all.txt",
                        ),
            ),
            rollingFeed("tgmtproxy", "tgmtproxy", "telegram-mtproto-proxy-list", "proxies.txt"),
            rollingFeed("therealwh_verified", "Therealwh", "MTPproxyLIST", "verified/proxy_all_verified.txt"),
            rollingFeed("suryadev_mtproto", "suryadev-sm", "free-mtproto-proxy-list", "proxies.txt"),
            rollingFeed("leshchenko_tgproxy", "leshchenko1979", "tgproxy", "docs/proxies.txt"),
            // Отдельные каналы — off by default (mega уже покрывает)
            TelegramWebPreviewSource("ProxyMTProto", enabledByDefault = false),
            TelegramWebPreviewSource("darkproxy"),
            TelegramWebPreviewSource("webproxy"),
            TelegramWebPreviewSource("mtprotoproxy", enabledByDefault = false),
            TelegramWebPreviewSource(
                com.nimku.proxy.core.Constants.TELEGRAM_CHANNEL_USERNAME,
                "TG @${com.nimku.proxy.core.Constants.TELEGRAM_CHANNEL_USERNAME}",
                enabledByDefault = false,
            ),
            UrlListProxySource(
                id = "paste_example_disabled",
                displayName = "Pastebin (custom)",
                urls = emptyList(),
                kind = SourceKind.HTML_PAGE,
                enabledByDefault = false,
            ),
        )

    // Prefer the current file over cached CDN snapshots for frequently updated lists.
    private fun rollingFeed(id: String, owner: String, repo: String, path: String) =
        UrlListProxySource(
            id = id,
            displayName = "$owner/$repo",
            urls = HttpSupport.githubCdnUrls(owner, repo, "main", path)
                .sortedByDescending { it.startsWith("https://raw.githubusercontent.com/") },
        )

    fun byId(id: String): ProxySource? =
        if (id == "kort_all") {
            builtIn().find { it.id == KortCollectorSource.ID }
        } else {
            builtIn().find { it.id == id }
        }

    fun backgroundRefreshSources(): List<ProxySource> {
        val ids =
            setOf(
                KortCollectorSource.ID,
                "solispirit",
                "shablin_valid",
                "surfboard",
                "aliilapro",
                "dubblebyte",
            )
        return builtIn().filter { it.id in ids }
    }

    fun enabled(defaults: Map<String, Boolean> = emptyMap()): List<ProxySource> {
        return builtIn().filter { src ->
            defaults[src.id] ?: src.enabledByDefault
        }
    }
}

