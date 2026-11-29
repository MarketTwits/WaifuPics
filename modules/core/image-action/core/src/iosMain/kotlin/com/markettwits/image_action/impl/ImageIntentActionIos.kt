package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageIntentAction
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController

internal class ImageIntentActionIos(private val downloader: OriginalImageDownloader) : ImageIntentAction.Mutable {

    override suspend fun shareImage(imagePath: String) = shareImage(listOf(imagePath))

    override suspend fun shareImage(imagePath: List<String>) = withContext(Dispatchers.IO) {
        if (imagePath.isEmpty()) return@withContext
        val directory = NSTemporaryDirectory().trimEnd('/') + "/WaifuPics-" + NSUUID().UUIDString
        val files = NSFileManager.defaultManager
        var presented = false
        try {
            val urls = imagePath.mapIndexed { index, path ->
                val original = downloader.download(path)
                val parent = "$directory/$index"
                check(files.createDirectoryAtPath(parent, withIntermediateDirectories = true, attributes = null, error = null))
                val file = "$parent/${original.fileName}"
                check(original.bytes.asNSData().writeToFile(file, atomically = true)) { "Could not prepare file for sharing" }
                NSURL.fileURLWithPath(file)
            }
            withContext(Dispatchers.Main) {
                val window = UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
                    .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }?.keyWindow
                var controller = checkNotNull(window?.rootViewController) { "Could not open the share sheet" }
                while (controller.presentedViewController != null) {
                    controller = checkNotNull(controller.presentedViewController)
                }

                val share = UIActivityViewController(urls, null)
                share.popoverPresentationController()?.apply {
                    sourceView = controller.view
                    sourceRect = controller.view.bounds.useContents {
                        CGRectMake(origin.x + size.width / 2, origin.y + size.height / 2, 1.0, 1.0)
                    }
                }
                share.completionWithItemsHandler = { _, _, _, _ ->
                    files.removeItemAtPath(directory, error = null)
                }
                controller.presentViewController(share, animated = true, completion = null)
                presented = true
            }
        } finally {
            if (!presented) files.removeItemAtPath(directory, error = null)
        }
    }

    override suspend fun launchOpenWith(imagePath: String) = shareImage(imagePath)

    override suspend fun launchUseAs(imagePath: String) = shareImage(imagePath)
}
