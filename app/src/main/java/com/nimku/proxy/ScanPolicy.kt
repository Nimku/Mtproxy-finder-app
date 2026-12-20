package com.nimku.proxy

enum class Probe { TCP, MTPROTO, BOTH }

data class ScanPolicy(val workers: Int, val connectMs: Int, val responseMs: Int) {
    companion object {
        fun choose(cores: Int, lowRam: Boolean, mobile: Boolean, latency: Int?, failures: Boolean): ScanPolicy {
            val slow = failures || (latency ?: 0) > 400
            val cap = when {
                lowRam -> 4
                slow -> 8
                mobile -> 16
                else -> 32
            }
            val baseline = latency ?: if (mobile) 450 else 300
            val connect = if (failures) 2500 else (baseline * 3 + 500).coerceIn(900, 2500)
            return ScanPolicy((cores * 4).coerceIn(2, cap), connect, (connect + 900).coerceAtMost(3500))
        }
    }
}

// Leave room for Android Binder metadata and concurrent transactions. Never copy a partial list.
internal fun clipboardBatch(links: Sequence<String>): String? {
    val result = StringBuilder()
    for (link in links) {
        if (result.isNotEmpty()) result.append('\n')
        if (result.length + link.length > 200_000) return null
        result.append(link)
    }
    return result.toString().ifEmpty { null }
}
