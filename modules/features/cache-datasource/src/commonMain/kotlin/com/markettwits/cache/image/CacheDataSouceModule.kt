package com.markettwits.cache.image

import com.markettwits.waifupics.paths.dataDirectory
import com.markettwits.waifupics.cache.kstore.listStoreOfWrapper
import com.markettwits.waifupics.paths.cacheDirectory
import org.koin.dsl.module

val cacheDataSourceModule = module {
    val imagesCacheDataSource = ImagesCacheDataSource(
        listStoreOfWrapper(
            path = dataDirectory("com.markettwits.waifupics"),
            legacyPath = cacheDirectory("com.markettwits.waifupics"),
            fileName = "nekosApiImages"
        )
    )
    single {
        FavoriteAlbums(listStoreOfWrapper(
            path = dataDirectory("com.markettwits.waifupics"),
            fileName = "favoriteAlbums"
        ), imagesCacheDataSource)
    }
    single { FavoritesBackup(imagesCacheDataSource, get()) }
    single<ImageCacheRepository> {
        ImageCacheRepository.Base(database = imagesCacheDataSource, ImageUiToCacheMapper.Base())
    }
}