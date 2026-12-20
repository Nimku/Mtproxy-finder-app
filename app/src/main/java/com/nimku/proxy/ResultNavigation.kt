package com.nimku.proxy

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val RESULT_TOKEN = "proxy_result_token"
internal fun Context.snapshots() = ResultSnapshot(File(cacheDir, "scan_results"))

internal fun AppCompatActivity.showResults(rows: List<ProxyWithPing>, title: String) {
    if (rows.isEmpty()) return
    lifecycleScope.launch {
        try {
            val token = withContext(Dispatchers.IO) { snapshots().save(rows) }
            if (!isFinishing) startActivity(Intent(this@showResults, ProxyListActivity::class.java).apply {
                putExtra(RESULT_TOKEN, token)
                putExtra(MainActivity.EXTRA_SOURCE_NAME, title)
            })
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Toast.makeText(this@showResults, R.string.scan_error, Toast.LENGTH_LONG).show()
        }
    }
}
