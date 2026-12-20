package com.nimku.proxy

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.nimku.proxy.core.util.TelegramIntents
import com.nimku.proxy.data.local.prefs.PromoPreferences
import com.nimku.proxy.ui.components.ProxyResultCard
import com.nimku.proxy.ui.components.channel.ChannelInviteDialog
import com.nimku.proxy.ui.components.channel.EmptyStateWithChannel
import com.nimku.proxy.ui.theme.MtproxyFinderTheme
import com.nimku.proxy.ui.theme.mtSafeScreen
import kotlinx.coroutines.launch

class ProxyListActivity : AppCompatActivity() {

    private lateinit var promoPreferences: PromoPreferences
    private var sourceName by mutableStateOf("")
    private var proxies by mutableStateOf<List<ProxyWithPing>>(emptyList())
    private var maxPing by mutableIntStateOf(Int.MAX_VALUE)
    private var filterMenu by mutableStateOf(false)
    private var showInvite by mutableStateOf(false)

    private val favoriteState = FavoriteState(this)

    override fun onResume() {
        super.onResume()
        favoriteState.refresh()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        promoPreferences = PromoPreferences(this)
        sourceName =
            intent.getStringExtra(MainActivity.EXTRA_SOURCE_NAME)
                ?: getString(R.string.scan_default_source)
        val token = intent.getStringExtra(RESULT_TOKEN) ?: return finish()
        lifecycleScope.launch {
            try {
                proxies = withContext(Dispatchers.IO) { snapshots().load(token) }
                setContent { MtproxyFinderTheme { ProxyListScreen() } }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(this@ProxyListActivity, R.string.scan_error, Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) intent.getStringExtra(RESULT_TOKEN)?.let { token ->
            runCatching { snapshots().remove(token) }
        }
        super.onDestroy()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun ProxyListScreen() {
        val filtered =
            if (maxPing == Int.MAX_VALUE) proxies else proxies.filter { it.pingMs in 1..maxPing }
        Scaffold(
            modifier = Modifier.mtSafeScreen(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(sourceName, fontWeight = FontWeight.Bold)
                            Text(
                                listSubtitle(filtered),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = ::finish) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.back),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { shareList(filtered) }) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = stringResource(R.string.share),
                            )
                        }
                        IconButton(onClick = { copyAll(filtered) }) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.copy),
                            )
                        }
                        IconButton(onClick = { filterMenu = true }) {
                            Icon(
                                Icons.Default.FilterAlt,
                                contentDescription = stringResource(R.string.filter),
                            )
                        }
                        DropdownMenu(
                            expanded = filterMenu,
                            onDismissRequest = { filterMenu = false },
                        ) {
                            filterOptions().forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.first) },
                                    onClick = {
                                        maxPing = option.second
                                        filterMenu = false
                                    },
                                )
                            }
                        }
                    },
                )
            },
            floatingActionButton = {
                if (filtered.isNotEmpty()) {
                    ExtendedFloatingActionButton(
                        onClick = { copyTop(filtered) },
                        icon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        text = { Text(stringResource(R.string.copy_top10)) },
                    )
                }
            },
        ) { padding ->
            if (filtered.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().padding(padding),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    EmptyStateWithChannel(
                        onOpenChannel = {
                            TelegramIntents.openTelegramChannel(this@ProxyListActivity)
                        }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = ProxyWithPing::url) { proxy ->
                        ProxyResultCard(
                            proxy = proxy,
                            favorite = proxy.url in favoriteState.urls,
                            onConnect = { connect(proxy.url) },
                            onToggleFavorite = {
                                favoriteState.toggle(proxy.url)
                            },
                            onCopy = {
                                if (copyToClipboard(proxy.url))
                                Toast.makeText(
                                        this@ProxyListActivity,
                                        R.string.proxy_copied,
                                        Toast.LENGTH_SHORT,
                                    )
                                    .show()
                            },
                        )
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }

        if (showInvite) {
            ChannelInviteDialog(
                onSubscribe = {
                    showInvite = false
                    TelegramIntents.openTelegramChannel(this)
                },
                onDismiss = { showInvite = false },
            )
        }
    }

    private fun listSubtitle(list: List<ProxyWithPing>): String {
        val measured = list.filter { it.pingMs > 0 }
        val avg = if (measured.isNotEmpty()) measured.map { it.pingMs }.average().toInt() else 0
        return buildString {
            append(getString(R.string.list_proxy_count, list.size))
            if (avg > 0) append(" · ${getString(R.string.list_average_ping, avg)}")
            if (maxPing < Int.MAX_VALUE) append(" · ${getString(R.string.list_max_ping, maxPing)}")
        }
    }

    private fun connect(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onSuccess {
                lifecycleScope.launch {
                    promoPreferences.recordSuccessfulConnect()
                    if (promoPreferences.shouldShowInviteDialog()) {
                        promoPreferences.markInviteShown()
                        showInvite = true
                    }
                }
            }
            .onFailure {
                Toast.makeText(this, R.string.telegram_open_failed, Toast.LENGTH_SHORT).show()
            }
    }

    private fun copyTop(list: List<ProxyWithPing>) {
        val top = list.take(10)
        if (top.isEmpty() || !copyToClipboard(formatWithFooter(top))) return
        Toast.makeText(
                this,
                getString(R.string.list_copied_count, top.size),
                Toast.LENGTH_SHORT,
            )
            .show()
    }

    private fun copyAll(list: List<ProxyWithPing>) {
        if (list.isEmpty()) return
        if (!copyToClipboard(formatWithFooter(list))) return
        Toast.makeText(
                this,
                getString(R.string.list_copied_count, list.size),
                Toast.LENGTH_SHORT,
            )
            .show()
    }

    private fun shareList(list: List<ProxyWithPing>) {
        if (list.isEmpty()) return
        startActivity(
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, formatWithFooter(list.take(50)))
                },
                getString(R.string.list_share_title),
            )
        )
    }

    private fun formatWithFooter(list: List<ProxyWithPing>): String {
        val body =
            list
                .mapIndexed { index, proxy ->
                    if (proxy.pingMs > 0) "${index + 1}. ${proxy.url} (${proxy.pingMs} ms)"
                    else "${index + 1}. ${proxy.url}"
                }
                .joinToString("\n")
        return "$body\n\nNimku Proxy — https://github.com/${BuildConfig.GITHUB_REPO}"
    }

    private fun copyToClipboard(text: String): Boolean {
        val copied = runCatching {
            val value = clipboardBatch(sequenceOf(text)) ?: return@runCatching false
            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Nimku Proxy", value))
            true
        }.getOrDefault(false)
        if (!copied) Toast.makeText(this, R.string.lab_copy_failed, Toast.LENGTH_LONG).show()
        return copied
    }

    @Composable
    private fun filterOptions() =
        listOf(
            stringResource(R.string.filter_all) to Int.MAX_VALUE,
            stringResource(R.string.filter_up_to_ms, 100) to 100,
            stringResource(R.string.filter_up_to_ms, 200) to 200,
            stringResource(R.string.filter_up_to_ms, 300) to 300,
            stringResource(R.string.filter_up_to_ms, 500) to 500,
        )
}

