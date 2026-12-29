package com.markettwits.image_action.impl

import com.markettwits.image_action.api.prepareImages
import com.markettwits.image_action.api.ImageExport
import com.markettwits.image_action.metadata.crc32
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageIntentAction
import com.markettwits.image_action.api.ImageLoader
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.await
import org.khronos.webgl.Int8Array
import org.khronos.webgl.set
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.url.URL
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import org.w3c.files.File
import org.w3c.files.FilePropertyBag
import kotlin.js.JsArray
import kotlin.js.JsBoolean
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toBoolean
import kotlin.js.toJsArray
import kotlin.js.toJsString

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal class ImageLoaderWeb(private val downloader: OriginalImageDownloader) :
    ImageLoader, ImageIntentAction.Mutable {

    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        val original = downloader.download(imageUrl)
        val blob = Blob(listOf(original.exportBytes(metadata).toTypedArray()).toJsArray(),
            BlobPropertyBag(type = original.mimeType))
        download(blob, original.exportName(metadata))
    }

    override suspend fun shareImage(imagePath: String) = shareImages(listOf(imagePath))

    override suspend fun copyImage(imageUrl: String) {
        val original = downloader.download(imageUrl)
        val file = File(listOf(original.bytes.toTypedArray()).toJsArray(), original.fileName,
            FilePropertyBag(type = original.mimeType))
        check(copyImageWithBrowser(file).await().toBoolean())
    }

    override suspend fun shareImageLink(imageUrl: String): ImageIntentAction.LinkShareResult =
        if (copyOrShareLinkWithBrowser(imageUrl.toJsString()).await<JsBoolean>().toBoolean())
            ImageIntentAction.LinkShareResult.Copied
        else ImageIntentAction.LinkShareResult.Shared

    override suspend fun saveImages(images: List<ImageExport>) =
        prepare(images.map { it.url }, images.map { it.metadata })

    override suspend fun shareImages(imagePaths: List<String>) = prepare(imagePaths, emptyList())

    private suspend fun prepare(urls: List<String>, metadata: List<ImageExportMetadata>) {
        if (urls.isEmpty()) return
        val entries = urls.prepareImages { index, url ->
            val original = downloader.download(url)
            val info = metadata.getOrNull(index)
            val bytes = original.exportBytes(info)
            val file = File(listOf(bytes.toTypedArray()).toJsArray(), original.exportName(info),
                FilePropertyBag(type = original.mimeType))
            ZipEntry(file.name, bytes.size, if (urls.size > 1) bytes.crc32() else 0, file)
        }
        if (metadata.isEmpty() && shareFilesWithBrowser(entries.map { it.content }.toJsArray()).await<JsBoolean>().toBoolean()) return
        if (entries.size == 1) {
            download(entries.single().content, entries.single().name)
        } else {
            val parts = mutableListOf<Blob>()
            writeZip(entries, { parts.add(Blob(listOf(it.toTypedArray()).toJsArray())) }, { parts.add(it) })
            download(Blob(parts.toJsArray(), BlobPropertyBag(type = "application/zip")), "WaifuPics.zip")
        }
    }

    override suspend fun launchOpenWith(imagePath: String) = saveToGallery(imagePath)

    override suspend fun launchUseAs(imagePath: String) = saveToGallery(imagePath)

    private fun ByteArray.toTypedArray(): Int8Array = Int8Array(size).also { array ->
        for (index in indices) array[index] = this[index]
    }

    private fun download(blob: Blob, fileName: String) {
        val body = checkNotNull(document.body)
        val url = URL.createObjectURL(blob)
        val anchor = document.createElement("a") as HTMLAnchorElement
        anchor.href = url
        anchor.download = fileName
        body.appendChild(anchor)
        try {
            anchor.click()
        } finally {
            body.removeChild(anchor)
            window.setTimeout({
                URL.revokeObjectURL(url)
                null
            }, 1_000)
        }
    }
}

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal expect fun shareFilesWithBrowser(files: JsArray<File>): Promise<JsBoolean>

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal expect fun copyOrShareLinkWithBrowser(url: JsString): Promise<JsBoolean>

internal const val SHARE_LINK_FUNCTION = """
function (url) {
    var data = {url: url};
    var copy = function () {
        return Promise.resolve().then(function () {
            return navigator.clipboard.writeText(url);
        }).then(function () { return true; });
    };
    if (typeof navigator.share === 'function' &&
        (typeof navigator.canShare !== 'function' || navigator.canShare(data))) {
        return navigator.share(data).then(function () { return false; }, function (error) {
            return error.name === 'AbortError' ? false : copy();
        });
    }
    return copy();
}
"""

internal const val SHARE_FILES_FUNCTION = """
function (files) {
    var data = {files: files};
    if (typeof navigator.canShare !== 'function' || typeof navigator.share !== 'function' || !navigator.canShare(data)) {
        return Promise.resolve(false);
    }
    return navigator.share(data).then(function () { return true; }, function (error) {
        return error.name === 'AbortError';
    });
}
"""

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal expect fun copyImageWithBrowser(file: File): Promise<JsBoolean>

internal const val COPY_IMAGE_FUNCTION = """
(file) => {
    if (!navigator.clipboard || !navigator.clipboard.write || !window.ClipboardItem) return Promise.resolve(false);
    if (file.type !== "image/png" && !(ClipboardItem.supports && ClipboardItem.supports(file.type))) {
        return Promise.resolve(false);
    }
    const item = {};
    item[file.type] = file;
    return navigator.clipboard.write([new ClipboardItem(item)]).then(() => true);
}
"""
