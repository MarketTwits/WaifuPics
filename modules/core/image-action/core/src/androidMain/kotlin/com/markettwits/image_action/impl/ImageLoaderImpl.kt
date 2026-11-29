package com.markettwits.image_action.impl

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import java.io.ByteArrayOutputStream
import java.util.UUID

class ImageLoaderImpl(private val context: Context) : ImageLoader {

    @OptIn(ExperimentalCoilApi::class)
    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val request = ImageRequest.Builder(context).data(imageUrl).allowHardware(false).build()
        val bitmap = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
            ?: error("Could not load image for export")
        val jpeg = ByteArrayOutputStream().use { stream ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, stream)) { "Could not encode JPEG" }
            ExportImageFormat.JPEG.withMetadata(stream.toByteArray(), metadata)
        }
        val supportsPending = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "${metadata?.fileName ?: "WaifuPics"}-${UUID.randomUUID()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, ExportImageFormat.JPEG.mimeType)
            metadata?.savedAt?.let { put(MediaStore.Images.Media.DATE_TAKEN, it) }
            if (supportsPending) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/NekosLand")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { it.write(jpeg) }
            if (supportsPending) {
                val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                check(resolver.update(uri, publish, null, null) == 1) { "Could not publish image" }
            }
        } catch (failure: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw failure
        }
    }
}
