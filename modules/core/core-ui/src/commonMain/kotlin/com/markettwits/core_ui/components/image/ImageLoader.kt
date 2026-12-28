@file:OptIn(coil3.annotation.ExperimentalCoilApi::class)

package com.markettwits.core_ui.components.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.request.CachePolicy
import coil3.request.crossfade


expect fun PlatformContext.asyncImageLoader(): ImageLoader

fun PlatformContext.DefultAsyncImageLoader(): coil3.ImageLoader {
    return coil3.ImageLoader
        .Builder(this)
        .components {
            add(com.markettwits.image_action.api.OfflineImageFetcher)
            // Let concurrent grid, filmstrip and viewer requests share a disk cache fill.
            val strategy = DeDupeConcurrentRequestStrategy()
            add(KtorNetworkFetcherFactory(concurrentRequestStrategy = { strategy }))
            add(DimensionProbe)
        }
        .crossfade(true)
        .networkCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(this, 0.25)
                .strongReferencesEnabled(true)
                .build()
        }
        .build()
}
