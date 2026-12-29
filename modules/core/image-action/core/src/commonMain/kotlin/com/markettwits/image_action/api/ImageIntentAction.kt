package com.markettwits.image_action.api

interface ImageIntentAction {

    /**
     * Interface for sharing images.
     */
    interface ShareImage : ImageIntentAction {

        /** Copy the original image, never its URL. */
        suspend fun copyImage(imageUrl: String) {
            throw UnsupportedOperationException("Image clipboard unavailable")
        }

        /** Shares one original as image media. */
        suspend fun shareImage(imagePath: String)

        /** Shares the selected originals as image media in one operation. */
        suspend fun shareImages(imagePaths: List<String>)

        /** Shares the original image URL or copies it when system sharing is unavailable. */
        suspend fun shareImageLink(imageUrl: String): LinkShareResult
    }

    enum class LinkShareResult { Shared, Copied }

    /**
     * Interface for launching various image-related actions.
     */
    interface Action : ImageIntentAction {

        /**
         * Launches an intent to open the image with an appropriate app.
         *
         * @param imagePath Path of the image to open.
         */
        suspend fun launchOpenWith(imagePath: String)

        /**
         * Launches an intent to use the image as (e.g., wallpaper).
         *
         * @param imagePath Path of the image to use.
         */
        suspend fun launchUseAs(imagePath: String)
    }

    /**
     * Mutable interface combining ShareImage and Action interfaces.
     */
    interface Mutable : ShareImage, Action
}
