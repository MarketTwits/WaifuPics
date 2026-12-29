package com.markettwits.image_action.api

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Serialize cache fills across Coil, export, drag and offline storage. Readers recheck disk under the lock. */
object OriginalRequests {
    private val slots = Array(64) { Mutex() }
    private val policy = MutableStateFlow(Prefetch.Normal)
    val prefetch = policy.asStateFlow()

    suspend fun <T> forUrl(url: String, load: suspend () -> T): T =
        slots[url.hashCode() and 63].withLock { load() }

    // Only completed network fetches count. A cache hit must not turn preloading back on.
    fun recordNetworkLoad(milliseconds: Long) {
        policy.value = policy.value.after(milliseconds)
    }
}

enum class Prefetch(val neighbours: Int, val pixels: Int) {
    Slow(0, 512), Normal(1, 1024), Fast(2, 1280);

    // Hysteresis keeps a connection close to a threshold from churning pager pages.
    fun after(milliseconds: Long): Prefetch = when {
        milliseconds >= 2500 -> Slow
        this == Slow && milliseconds >= 1500 -> Slow
        milliseconds < 350 -> Fast
        this == Fast && milliseconds < 700 -> Fast
        else -> Normal
    }
}
