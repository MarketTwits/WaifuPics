package com.markettwits.core_ui.components.image

import coil3.ImageLoader
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.ktor.http.URLBuilder
import coil3.memory.MemoryCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade

actual fun coil3.PlatformContext.asyncImageLoader(): coil3.ImageLoader{
    return coil3.ImageLoader
        .Builder(this)
        .components {
            add(com.markettwits.image_action.api.WebGalleryFetcher)
            add(com.markettwits.image_action.api.OfflineImageFetcher)
            add(KtorNetworkFetcherFactory())
            add(DimensionProbe)
            add(ImageProxyFallback())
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
/** Keep original pixels on CORS-enabled hosts and keep the proxy for sources that need it. */
private class ImageProxyFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val result = chain.proceed()
        val url = chain.request.data as? String ?: return result
        if (result !is ErrorResult || (!url.startsWith("https://") && !url.startsWith("http://")) ||
            url.startsWith("https://wsrv.nl/")) return result

        val proxy = URLBuilder("https://wsrv.nl/").apply { parameters.append("url", url) }.buildString()
        val request = chain.request.newBuilder().data(proxy).diskCacheKey(proxy).build()
        return chain.withRequest(request).proceed()
    }
}
