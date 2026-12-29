package com.markettwits.image_action.impl

import okio.buffer
import okio.sink
import com.markettwits.image_action.api.prepareImages
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.markettwits.image_action.api.ImageIntentAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.days

internal class ImageIntentActionImpl(
    private val context: Context,
    private val downloader: OriginalImageDownloader
) : ImageIntentAction.Mutable {

    override suspend fun shareImage(imagePath: String) = shareImages(listOf(imagePath))

    override suspend fun shareImages(imagePaths: List<String>) = withSharedFiles(imagePaths) { images ->
        val mimeType = images.map { it.second }.distinct().singleOrNull() ?: "image/*"
        share(images.map { it.first }, mimeType)
    }

    override suspend fun copyImage(imageUrl: String) = withSharedFiles(listOf(imageUrl)) { images ->
        val (uri, type) = images.single()
        val clip = ClipData("WaifuPics", arrayOf(type), ClipData.Item(uri))
        requireNotNull(context.getSystemService(android.content.ClipboardManager::class.java)).setPrimaryClip(clip)
    }

    override suspend fun shareImageLink(imageUrl: String) = withContext(Dispatchers.Main) {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, imageUrl)
        launchChooser(intent)
        ImageIntentAction.LinkShareResult.Shared
    }

    private fun share(uris: List<Uri>, mimeType: String) {
        val intent = Intent().apply {
            type = mimeType
            clipData = ClipData(null, arrayOf(mimeType), ClipData.Item(uris.first())).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            if (uris.size == 1) {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_STREAM, uris.single())
            } else {
                action = Intent.ACTION_SEND_MULTIPLE
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchChooser(intent)
    }

    private fun launchChooser(intent: Intent) {
        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override suspend fun launchOpenWith(imagePath: String) = openImage(imagePath, Intent.ACTION_VIEW, "Open with")

    override suspend fun launchUseAs(imagePath: String) = openImage(imagePath, Intent.ACTION_ATTACH_DATA, "Set as")

    private suspend fun openImage(imageUrl: String, action: String, title: String) =
        withSharedFiles(listOf(imageUrl)) { files ->
            val (uri, mime) = files.single()
            val intent = Intent(action).setDataAndType(uri, mime)
                .putExtra("mimeType", mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

    private suspend fun withSharedFiles(
        urls: List<String>,
        open: (List<Pair<Uri, String>>) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (urls.isEmpty()) return@withContext
        val cache = File(context.cacheDir, "shared-images")
        // Content URIs may be opened after the chooser returns.
        val cutoff = System.currentTimeMillis() - 2.days.inWholeMilliseconds
        cache.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
        val directory = File(cache, UUID.randomUUID().toString())
        var handedOff = false
        try {
            val files = urls.prepareImages { index, url ->
                val album = File(directory, index.toString())
                check(album.mkdirs() || album.isDirectory) { "Could not create the sharing directory" }
                val pending = File(album, ".pending")
                val original = pending.sink().buffer().use { downloader.copyOriginal(url, it) }
                val file = File(album, original.fileName)
                check(pending.renameTo(file))
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                uri to original.mimeType
            }
            withContext(Dispatchers.Main) {
                open(files)
                handedOff = true
            }
        } finally {
            if (!handedOff) directory.deleteRecursively()
        }
    }
}
