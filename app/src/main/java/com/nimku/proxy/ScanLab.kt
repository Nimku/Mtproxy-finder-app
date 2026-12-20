package com.nimku.proxy

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.nimku.proxy.ui.theme.mtSafeScreen

@Composable
fun ScanLab(model: ScanLabModel, back: () -> Unit) {
    BackHandler(onBack = back)
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val valid = (model.limit.toIntOrNull() ?: 0) in 1..MAX_SCAN_PROXIES
    Scaffold(modifier = Modifier.mtSafeScreen(), topBar = {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = back) { Text(stringResource(R.string.lab_back)) }
                Text(stringResource(R.string.lab_title), style = MaterialTheme.typography.titleLarge)
            }
            AnimatedVisibility(visible = model.busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(modifier = Modifier.weight(1f))
                    Text("  ${model.done} / ${model.total}")
                    TextButton(onClick = model::stop) { Text(stringResource(R.string.lab_stop)) }
                }
            }
            if (!model.busy && model.rows.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    Text("${model.selected.size} / ${model.rows.size}")
                    TextButton(onClick = { model.scan(retry = true) }, enabled = model.selected.isNotEmpty()) {
                        Text(stringResource(R.string.lab_retry))
                    }
                    TextButton(onClick = {
                        val links = model.rows.asSequence().map { it.link }.filter { it in model.selected }
                        val copied = runCatching {
                            val text = clipboardBatch(links) ?: return@runCatching false
                            clipboard.setText(AnnotatedString(text))
                            true
                        }.getOrDefault(false)
                        if (!copied) Toast.makeText(context, R.string.lab_copy_failed, Toast.LENGTH_LONG).show()
                    }, enabled = model.selected.isNotEmpty()) { Text(stringResource(R.string.lab_copy)) }
                    TextButton(onClick = model::dropFailed) { Text(stringResource(R.string.lab_remove)) }
                }
            }
        }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                OutlinedTextField(model.input, { model.input = it.take(4 * 1024 * 1024) },
                    modifier = Modifier.fillMaxWidth(), enabled = !model.busy,
                    minLines = 2, maxLines = 5, label = { Text(stringResource(R.string.lab_links)) },
                    textStyle = TextStyle(textDirection = TextDirection.Ltr))
                Text(stringResource(R.string.lab_hint), style = MaterialTheme.typography.bodySmall)
            }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Probe.entries.forEach { choice ->
                        FilterChip(selected = model.probe == choice, onClick = { model.probe = choice },
                            enabled = !model.busy, label = { Text(when (choice) {
                                Probe.TCP -> "TCP"
                                Probe.MTPROTO -> "MTProto"
                                Probe.BOTH -> stringResource(R.string.lab_both)
                            }) })
                    }
                }
                OutlinedTextField(model.limit, { model.limit = it.filter(Char::isDigit).take(5) },
                    enabled = !model.busy, singleLine = true, isError = !valid,
                    label = { Text(stringResource(R.string.lab_limit)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Button(onClick = { model.scan() }, enabled = valid && !model.busy,
                    modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (model.input.isBlank()) R.string.lab_fetch else R.string.lab_test))
                }
            }
            if (model.warning) item { Text(stringResource(R.string.lab_warning), color = MaterialTheme.colorScheme.error) }
            model.error?.let { message -> item { Text(stringResource(message), color = MaterialTheme.colorScheme.error) } }
            items(model.rows, key = { it.link }) { row ->
                val result = row.result
                val endpoint = remember(row.link) { MtprotoChecker.parseProxy(row.link) }
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(row.link in model.selected, { checked ->
                            if (checked) model.selected[row.link] = true else model.selected.remove(row.link)
                        }, enabled = !model.busy)
                        Column(Modifier.weight(1f)) {
                            Text(endpoint?.let { "${it.host}:${it.port}" } ?: "—",
                                style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.Ltr))
                            if (row.probe != Probe.MTPROTO) Text("TCP  " + (result.tcpMs?.let { "$it ms" } ?: "—"))
                            if (row.probe != Probe.TCP) Text("MTProto  " +
                                (if (result.ok) "${result.rttMs} ms" else "—") + "  " + result.transport?.name.orEmpty())
                            when {
                                result.networkUnavailable -> Text(stringResource(R.string.lab_network_unavailable))
                                result.timedOut -> Text(stringResource(R.string.lab_timeout))
                                !result.ok -> Text(stringResource(R.string.lab_failed), color = MaterialTheme.colorScheme.error)
                                result.retried -> Text(stringResource(R.string.lab_recovered))
                            }
                            if (result.ok && row.probe == Probe.TCP) Text(stringResource(R.string.lab_unverified))
                        }
                        if (result.ok) TextButton(onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.link)))
                            } catch (_: SecurityException) {
                                model.error = R.string.lab_no_app
                            } catch (_: android.content.ActivityNotFoundException) {
                                model.error = R.string.lab_no_app
                            }
                        }) { Text(stringResource(R.string.lab_open)) }
                    }
                }
            }
        }
    }
}
