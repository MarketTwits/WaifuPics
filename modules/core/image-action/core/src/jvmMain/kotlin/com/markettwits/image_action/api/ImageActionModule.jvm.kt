package com.markettwits.image_action.api

import com.markettwits.image_action.impl.OriginalImageDownloader
import io.ktor.client.HttpClient
import okio.Path.Companion.toPath
import com.markettwits.waifupics.paths.dataDirectory
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module

actual val imageActionModule: Module = module {
    single { OfflineOriginals(get()) }
    single {
        val context = coil3.PlatformContext.INSTANCE
        OriginalCache { coil3.SingletonImageLoader.get(context).diskCache }
    }
    single { OriginalImageDownloader(HttpClient(OkHttp), get()) }
    single<ImageIntentAction.Mutable> { ImageIntentActionJvm(get(), get()) } binds
        arrayOf(ImageIntentAction.Action::class, ImageIntentAction.ShareImage::class)
    single { ImageLoaderJvm(get()) } bind ImageLoader::class
}


internal actual fun platformOfflineStorage(): OfflineStorage = OfflineDirectory(
    okio.FileSystem.SYSTEM, dataDirectory("com.markettwits.waifupics").toPath() / "offline-originals"
)
