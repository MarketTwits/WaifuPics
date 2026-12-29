package com.markettwits.image_action.api

import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.toBitmap
import com.markettwits.image_action.impl.OriginalImageDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skiko.toBufferedImage
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.nio.file.Files
import javax.imageio.ImageIO

internal class ImageIntentActionJvm(
    private val downloader: OriginalImageDownloader,
    private val exporter: ImageLoaderJvm
) : ImageIntentAction.Mutable {

    override suspend fun shareImages(imagePaths: List<String>) = exporter.saveOriginals(imagePaths)

    override suspend fun shareImage(imagePath: String) = exporter.saveToGallery(imagePath)

    override suspend fun copyImage(imageUrl: String) =
        DesktopOriginals.copy(imageUrl, Toolkit.getDefaultToolkit().systemClipboard)

    override suspend fun shareImageLink(imageUrl: String) = withContext(Dispatchers.Main) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(imageUrl), null)
        ImageIntentAction.LinkShareResult.Copied
    }

    override suspend fun launchOpenWith(imagePath: String) = withContext(Dispatchers.IO) {
        val original = downloader.download(imagePath)
        val directory = Files.createTempDirectory("waifupics-").toFile().apply { deleteOnExit() }
        val file = directory.resolve(original.fileName).apply {
            deleteOnExit()
            writeBytes(original.bytes)
        }
        Desktop.getDesktop().open(file)
    }

    override suspend fun launchUseAs(imagePath: String) {
        val context = PlatformContext.INSTANCE
        val request = ImageRequest.Builder(context).data(imagePath).build()
        val image = SingletonImageLoader.get(context).execute(request).image ?: return
        val file = withContext(Dispatchers.IO) {
            Files.createTempFile("waifupics-wallpaper-", ".png").toFile().apply {
                deleteOnExit()
                ImageIO.write(image.toBitmap().toBufferedImage(), "png", this)
            }
        }
        withContext(Dispatchers.Main) {
            runCatching { SystemWallpaperManager.acceptChangeSystemWallpaper(file.absolutePath) }
        }
    }
}
