package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import org.khronos.webgl.set
import org.w3c.dom.HTMLAnchorElement
import org.w3c.dom.url.URL
import org.w3c.fetch.RequestInit
import org.w3c.fetch.Response
import org.w3c.files.Blob
import org.w3c.files.BlobPropertyBag
import kotlin.js.toJsArray

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
internal class ImageLoaderWeb : ImageLoader {

    override suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata?) {
        try {
            val response: Response = window.fetch(imageUrl, RequestInit()).await()
            check(response.ok) { "Could not fetch image: HTTP ${response.status}" }
            val fileName = metadata?.fileName ?: "WaifuPicsImage"
            if (metadata == null) {
                download(response.blob().await(), fileName)
                return
            }

            val input = Int8Array(response.arrayBuffer().await<ArrayBuffer>())
            val bytes = ByteArray(input.length) { input[it] }
            val format = ExportImageFormat.detect(bytes)
            val exported = format?.withMetadata(bytes, metadata) ?: bytes
            val output = Int8Array(exported.size)
            for (index in exported.indices) output[index] = exported[index]
            val mediaType = format?.mimeType ?: response.headers.get("Content-Type")
            val blob = Blob(listOf(output).toJsArray(), BlobPropertyBag(type = mediaType))
            val extension = format?.extension?.let { ".$it" }.orEmpty()
            download(blob, "$fileName$extension")
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            if (metadata != null) throw failure
            println("Error downloading image: ${failure.message}")
        }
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
