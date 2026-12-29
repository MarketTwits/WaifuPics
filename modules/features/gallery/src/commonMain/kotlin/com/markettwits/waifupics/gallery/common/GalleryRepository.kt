package com.markettwits.waifupics.gallery.common

import com.markettwits.image_action.api.ImageExport
import com.markettwits.cache.image.ImageCacheRepository
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers

interface GalleryRepository {

    suspend fun observe(): Flow<ImageFavoriteUiState>

    suspend fun saveToGallery(image: ImageFavoriteUi.Base)

    suspend fun saveImages(images: List<ImageFavoriteUi.Base>)

    class Base(
        private val dataSource: ImageCacheRepository,
        private val cacheToUiMapper: FavoriteImageCacheToUiMapper,
        private val imageLoader: ImageLoader,
    ) : GalleryRepository {

        override suspend fun observe(): Flow<ImageFavoriteUiState> = dataSource.observe().map {
            // Preserve reverse insertion order on ties without copying the library twice.
            val items = cacheToUiMapper.mapAll(it.asReversed())
            items.sortByDescending { image -> image.savedAt }
            if (items.isEmpty()) ImageFavoriteUiState.Empty else ImageFavoriteUiState.Base(items)
        }.flowOn(Dispatchers.Default)

        override suspend fun saveToGallery(image: ImageFavoriteUi.Base) =
            imageLoader.saveToGallery(image.imageUrl, image.exportMetadata())

        override suspend fun saveImages(images: List<ImageFavoriteUi.Base>) =
            imageLoader.saveImages(images.map { ImageExport(it.imageUrl, it.exportMetadata()) })

    }
}

internal fun ImageFavoriteUi.Base.exportMetadata() = ImageExportMetadata(
    id = id, savedAt = savedAt, artist = metadata?.artistName,
    source = metadata?.sourceUrl, tags = metadata?.tags.orEmpty()
)
