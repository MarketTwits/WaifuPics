package com.markettwits.image_action.api

import com.markettwits.image_action.impl.ImageIntentActionIos
import com.markettwits.image_action.impl.ImageLoaderIos
import com.markettwits.image_action.impl.OriginalImageDownloader
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

actual val imageActionModule: Module = module {
    single { OriginalImageDownloader(HttpClient(Darwin)) }
    single<ImageIntentAction.Mutable> { ImageIntentActionIos(get()) } binds
        arrayOf(ImageIntentAction.Action::class, ImageIntentAction.ShareImage::class)
    single<ImageLoader> { ImageLoaderIos(get()) }
}
