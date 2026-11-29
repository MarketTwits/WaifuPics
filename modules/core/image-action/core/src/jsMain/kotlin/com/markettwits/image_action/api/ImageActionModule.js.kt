package com.markettwits.image_action.api

import com.markettwits.image_action.impl.ImageIntentActionJS
import com.markettwits.image_action.impl.ImageLoaderWeb
import org.koin.dsl.module

actual val imageActionModule = module {
    single<ImageIntentAction.Mutable> { ImageIntentActionJS(get()) }
    single<ImageIntentAction.Action> { ImageIntentActionJS(get()) }
    single<ImageIntentAction.ShareImage> { EmptyIntentAction() }
    single<ImageLoader> { ImageLoaderWeb() }
}
