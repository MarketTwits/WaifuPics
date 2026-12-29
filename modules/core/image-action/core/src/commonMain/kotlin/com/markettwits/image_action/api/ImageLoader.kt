package com.markettwits.image_action.api

data class ImageExport(val url: String, val metadata: ImageExportMetadata)

interface ImageLoader {
    suspend fun saveImages(images: List<ImageExport>) {
        images.prepareImages { _, image -> saveToGallery(image.url, image.metadata) }
    }

    suspend fun saveToGallery(imageUrl: String, metadata: ImageExportMetadata? = null)
}

data class ImageExportMetadata(
    val id: Int,
    val savedAt: Long?,
    val artist: String? = null,
    val source: String? = null,
    val tags: List<String> = emptyList()
) {
    internal val fileName: String get() = "WaifuPics-$id"
}
