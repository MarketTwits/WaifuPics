package com.markettwits.image_action.impl

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.ShareCompat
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

    override suspend fun shareImage(imagePath: String) = shareImage(listOf(imagePath))

    override suspend fun shareImage(imagePath: List<String>) = withSharedFiles(imagePath) { files ->
        val mimeType = files.map { it.second }.distinct().singleOrNull() ?: "image/*"
        val share = ShareCompat.IntentBuilder(context).setType(mimeType)
        files.forEach { (uri, _) -> share.addStream(uri) }
        context.startActivity(share.createChooserIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
            val files = urls.mapIndexed { index, url ->
                val original = downloader.download(url)
                val album = File(directory, index.toString())
                check(album.mkdirs()) { "Could not create the sharing directory" }
                val file = File(album, original.fileName).apply { writeBytes(original.bytes) }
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
