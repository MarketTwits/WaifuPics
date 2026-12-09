package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageIntentAction
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSItemProvider
import platform.Foundation.NSItemProviderRepresentationVisibilityAll
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeImage

internal class ImageIntentActionIos(private val downloader: OriginalImageDownloader) : ImageIntentAction.Mutable {

    override suspend fun shareImage(imagePath: String) = shareImages(listOf(imagePath))

    override suspend fun shareImages(imagePaths: List<String>) = withContext(Dispatchers.IO) {
        if (imagePaths.isEmpty()) return@withContext
        val items = imagePaths.map { path ->
            val original = downloader.download(path)
            val bytes = original.bytes.asNSData()
            val imageType = UTType.typeWithMIMEType(original.mimeType, conformingToType = UTTypeImage) ?: UTTypeImage
            NSItemProvider().apply {
                suggestedName = original.fileName
                registerDataRepresentationForTypeIdentifier(
                    imageType.identifier, NSItemProviderRepresentationVisibilityAll
                ) { completion ->
                    completion?.invoke(bytes, null)
                    null
                }
            }
        }
        withContext(Dispatchers.Main) {
            presentShare(UIActivityViewController(activityItems = items, applicationActivities = null))
        }
    }

    override suspend fun shareImageLink(imageUrl: String) = withContext(Dispatchers.Main) {
        val url = checkNotNull(NSURL.URLWithString(imageUrl)) { "Invalid image URL" }
        presentShare(UIActivityViewController(activityItems = listOf(url), applicationActivities = null))
        ImageIntentAction.LinkShareResult.Shared
    }

    private suspend fun shareOriginalFile(imagePath: String) = withContext(Dispatchers.IO) {
        val directory = NSTemporaryDirectory().trimEnd('/') + "/WaifuPics-" + NSUUID().UUIDString
        val files = NSFileManager.defaultManager
        var presented = false
        try {
            val original = downloader.download(imagePath)
            check(files.createDirectoryAtPath(directory, withIntermediateDirectories = true, attributes = null, error = null))
            val file = "$directory/${original.fileName}"
            check(original.bytes.asNSData().writeToFile(file, atomically = true)) { "Could not prepare file for sharing" }
            withContext(Dispatchers.Main) {
                val share = UIActivityViewController(listOf(NSURL.fileURLWithPath(file)), null)
                share.completionWithItemsHandler = { _, _, _, _ ->
                    files.removeItemAtPath(directory, error = null)
                }
                presentShare(share)
                presented = true
            }
        } finally {
            if (!presented) files.removeItemAtPath(directory, error = null)
        }
    }

    private fun presentShare(share: UIActivityViewController) {
        val window = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
            .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }?.keyWindow
        var controller = checkNotNull(window?.rootViewController) { "Could not open the share sheet" }
        while (controller.presentedViewController != null) {
            controller = checkNotNull(controller.presentedViewController)
        }
        share.popoverPresentationController()?.apply {
            sourceView = controller.view
            sourceRect = controller.view.bounds.useContents {
                CGRectMake(origin.x + size.width / 2, origin.y + size.height / 2, 1.0, 1.0)
            }
        }
        controller.presentViewController(share, animated = true, completion = null)
    }

    override suspend fun launchOpenWith(imagePath: String) = shareOriginalFile(imagePath)

    override suspend fun launchUseAs(imagePath: String) = shareOriginalFile(imagePath)
}
