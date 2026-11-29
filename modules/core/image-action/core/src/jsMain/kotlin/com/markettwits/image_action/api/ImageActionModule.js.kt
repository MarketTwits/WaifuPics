package com.markettwits.image_action.api

import com.markettwits.image_action.impl.ImageLoaderWeb
import com.markettwits.image_action.impl.OriginalImageDownloader
import io.ktor.client.HttpClient
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

actual val imageActionModule: Module = module {
    single {
        ImageLoaderWeb(OriginalImageDownloader(HttpClient()))
    } binds arrayOf(ImageLoader::class, ImageIntentAction.Mutable::class,
        ImageIntentAction.Action::class, ImageIntentAction.ShareImage::class)
}
