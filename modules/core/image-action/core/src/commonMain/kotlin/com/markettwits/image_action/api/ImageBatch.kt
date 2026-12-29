package com.markettwits.image_action.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

data class BatchProgress(
    val total: Int,
    val saving: Boolean,
    val completed: Int = 0,
    val bytes: Long = 0,
    val failed: Int = 0
)

/** One operation owns its retry prompt. Cancelling its job releases all staged items. */
class ImageBatch(total: Int, saving: Boolean) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<ImageBatch>

    private val state = MutableStateFlow(BatchProgress(total, saving))
    val progress = state.asStateFlow()
    private val retry = MutableStateFlow<CompletableDeferred<Unit>?>(null)

    fun retryFailed() { retry.value?.complete(Unit) }

    internal fun transferred(bytes: Long) = state.update { it.copy(bytes = it.bytes + bytes) }
    internal fun completed() = state.update { it.copy(completed = it.completed + 1) }

    internal suspend fun awaitRetry(count: Int) {
        val signal = CompletableDeferred<Unit>()
        retry.value = signal
        state.update { it.copy(failed = count) }
        try {
            signal.await()
        } finally {
            retry.value = null
            state.update { it.copy(failed = 0) }
        }
    }
}

/** Limit both active work and queued coroutines. Keep successes in selection order across retries. */
internal suspend fun <T, R : Any> List<T>.prepareImages(
    action: suspend (Int, T) -> R
): List<R> = coroutineScope {
    val batch = currentCoroutineContext()[ImageBatch]
    val results = MutableList<R?>(size) { null }
    var remaining = indices.toList()
    while (remaining.isNotEmpty()) {
        val failed = mutableListOf<Int>()
        for (group in remaining.chunked(3)) {
            currentCoroutineContext().ensureActive()
            group.map { index ->
                async {
                    try {
                        action(index, this@prepareImages[index]).also { batch?.completed() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        if (batch == null || failure is ImageTooLarge) throw failure
                        null
                    }
                }
            }.awaitAll().forEachIndexed { offset, item ->
                val index = group[offset]
                if (item == null) failed.add(index) else results[index] = item
            }
        }
        if (failed.isNotEmpty()) checkNotNull(batch).awaitRetry(failed.size)
        remaining = failed
    }
    results.map { checkNotNull(it) }
}

class ImageTooLarge : IllegalStateException("Image exceeds the preparation limit")
