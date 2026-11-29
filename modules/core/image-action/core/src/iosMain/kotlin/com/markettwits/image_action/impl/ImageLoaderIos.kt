package com.markettwits.image_action.impl

import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.request.ImageRequest
import coil3.toBitmap
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.skia.Image
import org.jetbrains.skia.impl.use
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.create
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHPhotoLibrary
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal class ImageLoaderIos(private val context: PlatformContext) : ImageLoader {

    @OptIn(ExperimentalCoilApi::class, BetaInteropApi::class)
    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val authorization = suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
                continuation.resume(status)
            }
        }
        check(authorization == PHAuthorizationStatusAuthorized) { "Photos access was denied" }

        val request = ImageRequest.Builder(context).data(imageUrl).build()
        val bitmap = SingletonImageLoader.get(context).execute(request).image?.toBitmap()
            ?: error("Could not load image for export")
        val png = Image.makeFromBitmap(bitmap).use { image ->
            checkNotNull(image.encodeToData()).use { it.bytes }
        }
        val bytes = ExportImageFormat.PNG.withMetadata(png, metadata)
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    val asset = PHAssetCreationRequest.creationRequestForAsset()
                    metadata?.savedAt?.let { asset.creationDate = NSDate.dateWithTimeIntervalSince1970(it / 1000.0) }
                    val options = PHAssetResourceCreationOptions().apply {
                        originalFilename = "${metadata?.fileName ?: "WaifuPics"}.png"
                    }
                    asset.addResourceWithType(PHAssetResourceTypePhoto, data, options)
                },
                completionHandler = { success, error ->
                    if (success) continuation.resume(Unit)
                    else continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "Could not save to Photos"))
                }
            )
        }
    }
}
