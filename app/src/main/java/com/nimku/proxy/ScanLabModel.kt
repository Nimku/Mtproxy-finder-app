package com.nimku.proxy

import android.app.ActivityManager
import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlin.coroutines.resume
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class Measurement(val link: String, val probe: Probe, val result: MtprotoChecker.CheckResult)

class ScanLabModel(private val app: Application) : AndroidViewModel(app) {
    var probe by mutableStateOf(Probe.BOTH)
    var input by mutableStateOf("")
    var limit by mutableStateOf("400")
    val rows = mutableStateListOf<Measurement>()
    val selected = mutableStateMapOf<String, Boolean>()
    var total by mutableIntStateOf(0)
    var done by mutableIntStateOf(0)
    var warning by mutableStateOf(false)
    var error by mutableStateOf<Int?>(null)
    var busy by mutableStateOf(false)
    private var job: Job? = null

    fun stop() {
        val active = job ?: return
        job = null
        active.cancel()
        busy = false
    }

    fun dropFailed() {
        if (busy) return
        rows.removeAll { !it.result.ok && !it.result.inconclusive }
        val retained = rows.mapTo(hashSetOf()) { it.link }
        selected.keys.toList().filterNot { it in retained }.forEach { selected.remove(it) }
    }

    private val previewClient by lazy {
        OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
    }

    private suspend fun directPreview(): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder().url("https://t.me/s/ProxyMTProto").build()
        val call = previewClient.newCall(request)
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            val reachable = try {
                call.execute().use { it.isSuccessful }
            } catch (_: java.io.IOException) { false }
            continuation.resume(reachable)
        }
    }

    fun scan(quick: Boolean = false, retry: Boolean = false) {
        if (busy || (retry && selected.isEmpty())) return
        if (quick) probe = Probe.BOTH
        val mode = probe
        val text = input
        val cap = when {
            retry -> selected.size
            quick -> 50
            else -> limit.toIntOrNull()?.takeIf { it in 1..MAX_SCAN_PROXIES } ?: return
        }
        val targets = if (retry) selected.keys.toList() else emptyList()
        if (!retry) {
            rows.clear()
            selected.clear()
        }
        busy = true
        done = 0
        total = 0
        warning = false
        error = null
        job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val current = coroutineContext.job
            try {
                if (!retry && !quick && text.isBlank()) launch {
                    val reachable = directPreview()
                    if (job === current) warning = !reachable
                }
                val links = withContext(Dispatchers.IO) {
                    val raw = when {
                        retry -> targets
                        quick -> ProxyCache.loadRawList(app).ifEmpty { ProxyCache.loadSeedFromAssets(app) }
                            .ifEmpty { ProxyManager.fetchSourceById("aliilapro", app) }
                        text.isNotBlank() -> ProxyManager.parseProxyLinks(text)
                        else -> ProxyManager.fetchAllSources(app).proxies
                    }
                    ProxyManager.deduplicateProxies(raw).take(cap)
                }
                ensureActive()
                if (links.isEmpty()) {
                    error = R.string.lab_empty
                    return@launch
                }
                total = links.size
                val low = app.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
                val mobile = ProfileSettings.forMode(NetworkProfileMode.AUTO, app).mode == NetworkProfileMode.MOBILE
                val cores = Runtime.getRuntime().availableProcessors()
                var latency: Int? = null
                var failures = false
                val replacements = if (retry) rows.withIndex().associate { it.value.link to it.index } else emptyMap()
                // Refill free slots immediately, even while other sockets are retrying.
                val completed = Channel<Measurement>(32)
                var submitted = 0
                val samples = ArrayDeque<Int?>()
                while (done < total) {
                    ensureActive()
                    val settings = ScanPolicy.choose(cores, low, mobile, latency, failures)
                    while (submitted < total && submitted - done < settings.workers) {
                        val url = links[submitted++]
                        launch(Dispatchers.IO) {
                            val parsed = MtprotoChecker.parseProxy(url)
                            val result = if (parsed == null) MtprotoChecker.CheckResult(false, -1, "bad_url")
                                else MtprotoChecker.measurePublic(parsed, settings.connectMs, settings.responseMs, mode == Probe.TCP)
                            completed.send(Measurement(url, mode, result))
                        }
                    }
                    val row = completed.receive()
                    samples.addLast(row.result.tcpMs)
                    if (samples.size > 32) samples.removeFirst()
                    val times = samples.filterNotNull().sorted()
                    failures = times.size * 2 < samples.size
                    latency = times.getOrNull(times.size / 2) ?: latency
                    if (retry) rows[replacements.getValue(row.link)] = row
                    else rows.add(row)
                    done++
                }
                val snapshot = rows.toList()
                val sorted = withContext(Dispatchers.Default) {
                    snapshot.sortedBy { if (it.result.ok) it.result.rttMs else Int.MAX_VALUE }
                }
                rows.clear()
                rows.addAll(sorted)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (job === current) error = R.string.lab_error
            } finally {
                current.children.forEach { it.cancel() }
                if (job === current) {
                    job = null
                    busy = false
                }
            }
        }
        job?.start()
    }
}
