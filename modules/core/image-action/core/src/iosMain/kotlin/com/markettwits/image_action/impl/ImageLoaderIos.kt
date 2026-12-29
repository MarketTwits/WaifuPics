package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageExport
import com.markettwits.image_action.api.prepareImages
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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

internal class ImageLoaderIos(private val downloader: OriginalImageDownloader) : ImageLoader {

    override suspend fun saveImages(images: List<ImageExport>) {
        authorize()
        images.prepareImages { _, image -> save(image.url, image.metadata) }
    }

    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        authorize()
        save(imageUrl, metadata)
    }

    private suspend fun authorize() {
        val authorization = suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
                continuation.resume(status)
            }
        }
        check(authorization == PHAuthorizationStatusAuthorized) { "Photos access was denied" }
    }

    private suspend fun save(imageUrl: String, metadata: ImageExportMetadata?) {
        val (fileName, data) = withContext(Dispatchers.IO) {
            val original = downloader.download(imageUrl)
            original.exportName(metadata) to original.exportBytes(metadata).asNSData()
        }
        suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    val asset = PHAssetCreationRequest.creationRequestForAsset()
                    metadata?.savedAt?.let { asset.creationDate = NSDate.dateWithTimeIntervalSince1970(it / 1000.0) }
                    val options = PHAssetResourceCreationOptions().apply {
                        originalFilename = fileName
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

@OptIn(BetaInteropApi::class)
internal fun ByteArray.asNSData(): NSData = usePinned {
    NSData.create(bytes = it.addressOf(0), length = size.toULong())
}
