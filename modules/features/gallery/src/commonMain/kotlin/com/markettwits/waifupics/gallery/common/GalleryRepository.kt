package com.markettwits.waifupics.gallery.common

import com.markettwits.cache.image.ImageCacheRepository
import com.markettwits.image_action.api.ImageExportMetadata
import com.markettwits.image_action.api.ImageLoader
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface GalleryRepository {

    suspend fun observe(): Flow<ImageFavoriteUiState>

    suspend fun delete(id: Int)

    suspend fun delete(id: List<Int>, url: List<String>)

    suspend fun saveToGallery(image: ImageFavoriteUi.Base)

    class Base(
        private val dataSource: ImageCacheRepository,
        private val cacheToUiMapper: FavoriteImageCacheToUiMapper,
        private val imageLoader: ImageLoader,
    ) : GalleryRepository {

        override suspend fun observe(): Flow<ImageFavoriteUiState> = dataSource.observe().map {
            val items = it.map { cacheToUiMapper.map(it) }
            if (items.isEmpty())
                ImageFavoriteUiState.Empty
            else
                ImageFavoriteUiState.Base(items.reversed().sortedByDescending { it.savedAt })
        }

        override suspend fun delete(id: Int) {
            dataSource.delete(id)
        }

        override suspend fun delete(id: List<Int>, url: List<String>) {
            dataSource.deleteList(id, url)
        }

        override suspend fun saveToGallery(image: ImageFavoriteUi.Base) {
            imageLoader.saveToGallery(
                image.imageUrl,
                ImageExportMetadata(
                    id = image.id,
                    savedAt = image.savedAt,
                    artist = image.metadata?.artistName,
                    source = image.metadata?.sourceUrl,
                    tags = image.metadata?.tags.orEmpty()
                )
            )
        }

    }
}