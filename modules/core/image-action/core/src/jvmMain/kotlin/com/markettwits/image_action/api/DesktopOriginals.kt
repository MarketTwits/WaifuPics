package com.markettwits.image_action.api

import com.markettwits.image_action.impl.OriginalImageDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.sink
import org.jetbrains.skia.Image
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.awt.datatransfer.Clipboard
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO

/** Bridge the same original used for export to Java's native pasteboard and Finder. */
object DesktopOriginals : KoinComponent {
    private val originals by inject<OriginalImageDownloader>()

    suspend fun copy(url: String, clipboard: Clipboard) {
        val content = withContext(Dispatchers.IO) { clipboardImage(originals.download(url).bytes) }
        clipboard.setContents(content, null)
    }

    suspend fun dragFile(url: String): File = withContext(Dispatchers.IO) {
        val folder = Files.createTempDirectory("waifupics-drag-").toFile()
        folder.deleteOnExit()
        val pending = folder.resolve(".pending")
        try {
            val info = pending.sink().buffer().use { originals.copyOriginal(url, it) }
            val file = folder.resolve(info.fileName)
            Files.move(pending.toPath(), file.toPath())
            file.apply { deleteOnExit() }
        } catch (e: Throwable) {
            pending.delete()
            folder.delete()
            throw e
        }
    }
}

internal fun clipboardImage(bytes: ByteArray): Transferable {
    // ImageIO has no WebP reader on a stock JRE. Skia handles the same codecs as the viewer.
    val pixels = ImageIO.read(bytes.inputStream()) ?: Image.makeFromEncoded(bytes).use { image ->
        checkNotNull(image.encodeToData()).use { data -> checkNotNull(ImageIO.read(data.bytes.inputStream())) }
    }
    return object : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
        override fun getTransferData(flavor: DataFlavor): Any {
            if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
            return pixels
        }
    }
}
