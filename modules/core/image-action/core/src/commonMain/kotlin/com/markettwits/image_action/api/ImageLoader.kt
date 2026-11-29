package com.markettwits.image_action.api

interface ImageLoader {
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
