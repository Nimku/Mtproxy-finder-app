package com.nimku.proxy

import java.io.File
import java.util.UUID
import org.json.JSONObject

/** Pass a short token through Binder. Keep large lists in private cache across rotation. */
internal class ResultSnapshot(private val directory: File) {
    private fun file(token: String): File {
        require(UUID.fromString(token).toString() == token)
        return File(directory, "results-$token.jsonl")
    }

    fun save(rows: List<ProxyWithPing>): String {
        directory.mkdirs()
        val cutoff = System.currentTimeMillis() - 86_400_000L
        directory.listFiles()?.filter { it.lastModified() < cutoff && it.name.startsWith("results-") }
            ?.forEach { it.delete() }
        val token = UUID.randomUUID().toString()
        val target = file(token)
        try {
            target.bufferedWriter().use { writer ->
                for (row in rows) {
                    writer.appendLine(JSONObject().put("url", row.url).put("ms", row.pingMs)
                        .put("profile", row.profileLabel).put("status", row.status.name)
                        .put("text", row.statusText).put("rank", row.priorityRank).toString())
                }
            }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return token
    }

    fun load(token: String): List<ProxyWithPing> = file(token).useLines { lines ->
        lines.map { line ->
            val item = JSONObject(line)
            ProxyWithPing(item.getString("url"), item.getInt("ms"), item.getString("profile"),
                ProxyStatus.valueOf(item.getString("status")), item.getString("text"), item.getInt("rank"))
        }.distinctBy { it.url }.toList()
    }

    fun remove(token: String) = file(token).delete()
}
