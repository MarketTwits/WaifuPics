package com.markettwits.image_action.api

import com.markettwits.image_action.impl.OriginalImageDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import javax.swing.JFileChooser

internal class ImageLoaderJvm(private val downloader: OriginalImageDownloader) : ImageLoader {

    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val original = downloader.download(imageUrl)
        val destination = withContext(Dispatchers.Main) {
            saveDialog(original.exportName(metadata), original.extension)
        } ?: throw kotlinx.coroutines.CancellationException("Save cancelled")
        withContext(Dispatchers.IO) {
            writeImage(destination, original.exportBytes(metadata))
        }
    }

    override suspend fun saveImages(images: List<ImageExport>) =
        saveOriginals(images.map { it.url }, images.map { it.metadata })

    suspend fun saveOriginals(urls: List<String>, metadata: List<ImageExportMetadata> = emptyList()) {
        if (urls.isEmpty()) return
        if (urls.size == 1) {
            saveToGallery(urls.single(), metadata.singleOrNull())
            return
        }
        val destination = withContext(Dispatchers.Main) {
            val chooser = JFileChooser().apply {
                dialogTitle = "Save original images"
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
            }
            if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile else null
        } ?: throw kotlinx.coroutines.CancellationException("Save cancelled")
        withContext(Dispatchers.IO) {
            val folder = Files.createTempDirectory(destination.toPath(), "WaifuPics-").toFile()
            try {
                urls.prepareImages { index, url ->
                    val image = downloader.download(url)
                    val info = metadata.getOrNull(index)
                    writeImage(File(folder, "${index + 1}-${image.exportName(info)}"), image.exportBytes(info))
                }
            } catch (failure: Exception) {
                folder.deleteRecursively()
                throw failure
            }
            Unit
        }
    }

    private fun writeImage(destination: File, bytes: ByteArray) {
        val path = destination.toPath()
        val pending = Files.createTempFile(path.parent, ".waifupics-", ".tmp")
        try {
            Files.write(pending, bytes)
            try {
                Files.move(pending, path, ATOMIC_MOVE, REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(pending, path, REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(pending)
        }
    }

    private fun saveDialog(suggestedName: String, extension: String): File? {
        val frame = Frame()
        val dialog = FileDialog(frame, "Save Image", FileDialog.SAVE)
        return try {
            dialog.file = suggestedName
            dialog.isVisible = true
            val directory = dialog.directory ?: return null
            val name = dialog.file ?: return null
            val resultName = if (name.endsWith(".$extension", ignoreCase = true)) name else "$name.$extension"
            File(directory, resultName)
        } finally {
            dialog.dispose()
            frame.dispose()
        }
    }
}
