package com.markettwits.cache.image

import kotlinx.serialization.Serializable

@Serializable
data class ImageFavoriteCache(
    val id: Int,
    val netUrl: String,
    val width : Int,
    val height : Int,
    val created : Long,
    val protected: Boolean,
    val metadata: FavoriteImageMetadata? = null
)

/** A re-import may reuse a numeric ID while a viewer or a confirmation is still open. */
data class FavoriteIdentity(val id: Int, val created: Long, val url: String)

fun ImageFavoriteCache.identity() = FavoriteIdentity(id, created, netUrl)
