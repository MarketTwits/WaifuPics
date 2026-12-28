package com.markettwits.image_action.impl

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class ImageLoaderImpl(
    private val context: Context,
    private val downloader: OriginalImageDownloader
) : ImageLoader {

    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val original = downloader.download(imageUrl)
        val bytes = original.exportBytes(metadata)
        val supportsPending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, original.exportName(metadata))
            put(MediaStore.Images.Media.MIME_TYPE, original.mimeType)
            metadata?.savedAt?.let { put(MediaStore.Images.Media.DATE_TAKEN, it) }
            if (supportsPending) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NekosLand")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        currentCoroutineContext().ensureActive()
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
            currentCoroutineContext().ensureActive()
            if (supportsPending) {
                val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                check(resolver.update(uri, publish, null, null) == 1) { "Could not publish image" }
            }
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }.exceptionOrNull()?.let(failure::addSuppressed)
            throw failure
        }
    }
}
