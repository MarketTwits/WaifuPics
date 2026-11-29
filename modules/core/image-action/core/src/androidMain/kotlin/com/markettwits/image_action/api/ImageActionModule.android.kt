package com.markettwits.image_action.api

import com.markettwits.image_action.impl.ImageIntentActionImpl
import com.markettwits.image_action.impl.ImageLoaderImpl
import com.markettwits.image_action.impl.OriginalImageDownloader
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

actual val imageActionModule: Module = module {
    single { OriginalImageDownloader(HttpClient(OkHttp)) }
    single<ImageIntentAction.Mutable> { ImageIntentActionImpl(get(), get()) } binds
        arrayOf(ImageIntentAction.Action::class, ImageIntentAction.ShareImage::class)
    single<ImageLoader> { ImageLoaderImpl(get(), get()) }
}
