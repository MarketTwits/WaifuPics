package com.markettwits.image_action.api

class EmptyIntentAction : ImageIntentAction.Mutable {

    override suspend fun shareImages(imagePaths: List<String>) = Unit

    override suspend fun shareImage(imagePath: String) = Unit

    override suspend fun shareImageLink(imageUrl: String) = ImageIntentAction.LinkShareResult.Shared

    override suspend fun launchOpenWith(imagePath: String) = Unit

    override suspend fun launchUseAs(imagePath: String) = Unit
}
