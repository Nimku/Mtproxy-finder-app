package com.nimku.proxy

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class FavoriteState(private val activity: AppCompatActivity) {
    var urls by mutableStateOf<Set<String>>(emptySet())
        private set

    private val mutex = Mutex()

    fun refresh() = update(null)

    fun toggle(url: String) = update(url)

    private fun update(url: String?) {
        activity.lifecycleScope.launch {
            mutex.withLock {
                urls = withContext(Dispatchers.IO) {
                    if (url != null) ProxyCache.toggleFavorite(activity, url)
                    ProxyCache.getFavorites(activity).toSet()
                }
            }
        }
    }
}
