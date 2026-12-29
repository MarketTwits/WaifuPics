package com.markettwits.waifupics.cache.kstore

import io.github.xxfast.kstore.Codec
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.SerializationException

/**
 * Both copies use the original KStore wire format. KStore serializes calls under its lock.
 * A broken document must never turn into an empty library on the next update.
 */
@PublishedApi
internal class RecoverableListCodec<T : Any>(
    private val primary: Codec<List<T>>,
    private val mirror: Codec<List<T>>,
    private val copyPrimary: () -> Unit,
    private val restorePrimary: () -> Unit,
    private val matchesMirror: () -> Boolean,
) : Codec<List<T>> {
    private var checked = false

    override suspend fun decode(): List<T>? {
        val value = try {
            primary.decode()
        } catch (failure: SerializationException) {
            return recover() ?: throw failure
        }
        if (value == null) return recover()
        // Compare once per process. A prior version may have edited only the primary,
        // or the process may have stopped between the two writes.
        if (!checked && !matchesMirror()) refreshMirror()
        checked = true
        return value
    }

    private suspend fun recover(): List<T>? {
        val saved = mirror.decode() ?: return null
        // Validate first, then restore the exact original bytes including unknown fields.
        restorePrimary()
        checked = true
        return saved
    }

    override suspend fun encode(value: List<T>?) {
        if (value == null) {
            mirror.encode(null)
            primary.encode(null)
            return
        }
        primary.encode(value)
        refreshMirror()
        checked = true
    }

    // Storage quotas can leave room only for the main file. Never keep a stale mirror
    // that would silently resurrect photos the user has since removed.
    private suspend fun refreshMirror() {
        try {
            copyPrimary()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            mirror.encode(null)
        }
    }
}
