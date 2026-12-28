package com.markettwits.cache.image

import kotlinx.coroutines.flow.Flow

interface ImageCacheRepository {

    fun observe(): Flow<List<ImageFavoriteCache>>

    suspend fun addToFavorite(
        id: Int,
        width: Int,
        height: Int,
        url: String,
        isProtected: Boolean,
        metadata: FavoriteImageMetadata? = null
    )

    suspend fun addOrDelete(
        id: Int,
        width: Int,
        height: Int,
        url: String,
        isProtected: Boolean,
        metadata: FavoriteImageMetadata? = null
    )

    suspend fun removeForUndo(expected: Set<FavoriteIdentity>): FavoriteImageRemoval

    suspend fun restoreRemoved(removals: List<FavoriteImageRemoval>)

    class Base(
        private val database: ImagesCacheDataSource,
        private val uiToCache: ImageUiToCacheMapper,
    ) : ImageCacheRepository {

        override suspend fun removeForUndo(expected: Set<FavoriteIdentity>) = database.removeForUndo(expected)

        override suspend fun restoreRemoved(removals: List<FavoriteImageRemoval>) = database.restoreRemoved(removals)

        override fun observe(): Flow<List<ImageFavoriteCache>> = database.observeFavoriteImages()

        override suspend fun addToFavorite(
            id: Int,
            width: Int,
            height: Int,
            url: String,
            isProtected: Boolean,
            metadata: FavoriteImageMetadata?
        ) {
            database.write(uiToCache.map(id, width, height, url, isProtected, metadata))
        }

        override suspend fun addOrDelete(
            id: Int,
            width: Int,
            height: Int,
            url: String,
            isProtected: Boolean,
            metadata: FavoriteImageMetadata?
        ) {
            database.toggle(uiToCache.map(id, width, height, url, isProtected, metadata))
        }
    }
}
