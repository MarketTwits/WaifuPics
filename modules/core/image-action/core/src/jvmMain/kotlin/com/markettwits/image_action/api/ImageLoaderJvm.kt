package com.markettwits.image_action.api

import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.request.ImageRequest
import coil3.toBitmap
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skiko.toBufferedImage
import java.awt.FileDialog
import java.awt.Frame
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import javax.imageio.ImageIO

class ImageLoaderJvm(private val platformContext: PlatformContext) : ImageLoader {

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val request = ImageRequest.Builder(platformContext).data(imageUrl).build()
        val image = SingletonImageLoader.get(platformContext).execute(request).image
            ?: error("Could not load image for export")
        val destination = withContext(Dispatchers.Main) { saveDialog(metadata?.fileName) } ?: return
        withContext(Dispatchers.IO) {
            val png = ByteArrayOutputStream().use { stream ->
                check(ImageIO.write(image.toBitmap().toBufferedImage(), "png", stream)) { "Could not encode PNG" }
                ExportImageFormat.PNG.withMetadata(stream.toByteArray(), metadata)
            }
            writeImage(destination, png)
        }
    }

    private fun writeImage(destination: File, png: ByteArray) {
        val path = destination.toPath()
        val pending = Files.createTempFile(path.parent, ".waifupics-", ".png")
        try {
            Files.write(pending, png)
            try {
                Files.move(pending, path, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(pending, path, REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(pending)
        }
    }

    private fun saveDialog(suggestedName: String?): File? {
        val frame = Frame()
        val dialog = FileDialog(frame, "Save Image", FileDialog.SAVE)
        return try {
            dialog.file = suggestedName?.let { "$it.png" }
            dialog.isVisible = true
            val directory = dialog.directory ?: return null
            val name = dialog.file ?: return null
            File(directory, if (name.endsWith(".png", ignoreCase = true)) name else "$name.png")
        } finally {
            dialog.dispose()
            frame.dispose()
        }
    }
}
