package com.markettwits.image_action.impl

import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.metadata.ExportImageFormat
import com.markettwits.image_action.metadata.withMetadata
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.request
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.http.isSuccess

/** Fetch the original response body independently of the image preview and its size. */
internal class OriginalImageDownloader(private val client: HttpClient) {
    suspend fun download(url: String): OriginalImage {
        val response = client.get(url)
        check(response.status.isSuccess()) { "Could not download image (HTTP ${response.status.value})" }
        return OriginalImage.fromResponse(
            response.bodyAsBytes(),
            response.contentType()?.withoutParameters()?.toString(),
            response.request.url.encodedPath.substringAfterLast('/')
        )
    }
}

internal class OriginalImage private constructor(
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String,
    val fileName: String,
    private val metadataFormat: ExportImageFormat?
) {
    fun exportName(metadata: ImageExportMetadata?): String =
        if (metadata == null) fileName else "${metadata.fileName}.$extension"

    fun exportBytes(metadata: ImageExportMetadata?): ByteArray =
        metadataFormat?.withMetadata(bytes, metadata) ?: bytes

    companion object {
        private val otherFormats = mapOf(
            "image/gif" to "gif",
            "image/avif" to "avif",
            "image/heic" to "heic",
            "image/heif" to "heif",
            "image/bmp" to "bmp",
            "image/tiff" to "tiff",
            "image/x-icon" to "ico",
            "image/vnd.microsoft.icon" to "ico",
            "image/jxl" to "jxl",
            "image/svg+xml" to "svg"
        )

        fun fromResponse(bytes: ByteArray, contentType: String?, urlName: String): OriginalImage {
            check(bytes.isNotEmpty()) { "Downloaded image is empty" }
            val format = ExportImageFormat.detect(bytes)
            val mime = when {
                format != null -> format.mimeType
                bytes.size >= 6 && bytes.decodeToString(0, 6) in listOf("GIF87a", "GIF89a") -> "image/gif"
                contentType != null && contentType.startsWith("image/") -> contentType
                else -> error("The server did not return an image")
            }
            val urlExtension = urlName.substringAfterLast('.', "").lowercase()
            val extension = format?.extension ?: otherFormats[mime]
                ?: mime.substringAfter('/').takeIf { it.length in 1..10 && it.all(Char::isLetterOrDigit) }
                ?: "img"
            val hasExtension = urlExtension == extension || (extension == "jpg" && urlExtension == "jpeg") ||
                (extension == "tiff" && urlExtension == "tif")
            val stem = if (hasExtension) urlName.substringBeforeLast('.') else urlName
            val safeStem = stem.map { if (it.isLetterOrDigit() || it == '-' || it == '_') it else '_' }
                .joinToString("").trim('_', '-', ' ').take(80).ifEmpty { "WaifuPics" }
            return OriginalImage(bytes, mime, extension, "$safeStem.$extension", format)
        }
    }
}
