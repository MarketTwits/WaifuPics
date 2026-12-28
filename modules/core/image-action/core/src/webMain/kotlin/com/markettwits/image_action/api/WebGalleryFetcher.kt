package com.markettwits.image_action.api

import coil3.ImageLoader
import coil3.Uri
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import com.markettwits.image_action.impl.OriginalImageDownloader
import okio.Buffer
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Browsers have no Coil disk cache. Use the same bounded original store as export so a
 * different decode size (grid, filmstrip, full screen) does not trigger a new fetch.
 * Proxy responses must never be treated as exportable originals.
 */
object WebGalleryFetcher : Fetcher.Factory<Uri>, KoinComponent {
    private val originals by inject<OriginalImageDownloader>()

    override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
        val url = data.toString()
        if (options.diskCacheKey != url || url.startsWith("https://wsrv.nl/") ||
            (data.scheme != "https" && data.scheme != "http")
        ) return null
        return Fetcher {
            val original = try {
                originals.download(url)
            } catch (_: ImageTooLarge) {
                // Leave images above the in-memory export budget to the standard fetcher.
                return@Fetcher null
            }
            SourceFetchResult(ImageSource(Buffer().write(original.bytes), options.fileSystem),
                original.mimeType, DataSource.NETWORK)
        }
    }
}
