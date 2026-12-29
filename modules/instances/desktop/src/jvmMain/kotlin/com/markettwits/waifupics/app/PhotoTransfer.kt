@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.markettwits.waifupics.app

import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.image.DesktopTransfer
import com.markettwits.image_action.api.DesktopOriginals
import kotlinx.coroutines.*
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException

internal class PhotoTransfer(private val scope: CoroutineScope) : DesktopTransfer {
    private class Target(val url: String)
    private val targets = mutableStateListOf<Target>()
    val current get() = targets.lastOrNull()?.url
    var error by mutableStateOf(false)
    var copying by mutableStateOf(false)
        private set

    override fun activate(url: String): () -> Unit {
        val target = Target(url)
        targets.add(target)
        return { targets.remove(target) }
    }

    fun copy() {
        val url = current ?: return
        if (copying) return
        copying = true
        scope.launch {
            try {
                DesktopOriginals.copy(url, Toolkit.getDefaultToolkit().systemClipboard)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally { copying = false }
        }
    }

    override fun drag(url: String, painter: Painter): Modifier = Modifier.dragAndDropSource(
        drawDragDecoration = {
            val scale = 112.dp.toPx() / maxOf(size.width, size.height, 1f)
            with(painter) { draw(Size(size.width * scale, size.height * scale), alpha = .85f) }
        },
        transferData = {
            // Start I/O only after a drag is recognized. Most sources are already in the disk cache.
            val file = CompletableFuture<File>()
            val preparation = scope.launch(Dispatchers.IO) {
                try {
                    file.complete(DesktopOriginals.dragFile(url))
                } catch (e: Exception) {
                    file.completeExceptionally(e)
                    if (e !is CancellationException) withContext(Dispatchers.Main) { error = true }
                }
            }
            preparation.invokeOnCompletion { if (it != null) file.completeExceptionally(it) }
            DragAndDropTransferData(
                transferable = DragAndDropTransferable(FileTransfer(file)),
                supportedActions = listOf(DragAndDropTransferAction.Copy),
                onTransferCompleted = { action -> if (action == null) preparation.cancel() }
            )
        }
    )
}

internal class FileTransfer(private val file: CompletableFuture<File>) : Transferable {
    override fun getTransferDataFlavors() = arrayOf(DataFlavor.javaFileListFlavor)
    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.javaFileListFlavor
    override fun getTransferData(flavor: DataFlavor): Any {
        if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
        return try {
            listOf(file.get())
        } catch (e: ExecutionException) {
            throw IOException("Could not prepare image", e.cause)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException(e)
        }
    }
}
