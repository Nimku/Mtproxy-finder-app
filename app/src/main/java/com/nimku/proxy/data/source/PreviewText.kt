package com.nimku.proxy.data.source

internal fun normalizePreview(body: String): String =
    body.take(4 * 1024 * 1024)
        .replace("\\u0026", "&")
        .replace("\\/", "/")
        .replace("%3A", ":", ignoreCase = true)
        .replace("%2F", "/", ignoreCase = true)
        .replace("%3F", "?", ignoreCase = true)
        .replace("%3D", "=", ignoreCase = true)
        .replace("%26", "&")
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&#38;", "&")
        .replace("&#x26;", "&", ignoreCase = true)
        .replace("\u200B", "")
