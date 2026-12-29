package com.markettwits.waifupics.gallery.items.model

import androidx.compose.runtime.saveable.mapSaver

/** Saved with the navigation entry, never written to preferences or used to reopen hidden photos. */
data class GalleryBookmark(
    val id: Int,
    val savedAt: Long?,
    val url: String,
    val collection: String?,
    val query: GalleryQuery?
) {
    internal fun matches(image: ImageFavoriteUi.Base) = !image.protected && id == image.id &&
        savedAt == image.savedAt && url == image.imageUrl

    companion object {
        internal fun from(image: ImageFavoriteUi.Base, collection: String?, query: GalleryQuery?) =
            if (image.protected) null else GalleryBookmark(image.id, image.savedAt, image.imageUrl, collection, query)
    }
}

internal class ViewerSession(var bookmark: GalleryBookmark? = null) {
    companion object {
        val saver = mapSaver(
            save = { session: ViewerSession ->
                val mark = session.bookmark ?: return@mapSaver emptyMap()
                val query = mark.query
                mapOf("id" to mark.id, "date" to mark.savedAt, "url" to mark.url, "album" to mark.collection,
                    "text" to query?.text, "orientation" to query?.orientation?.name, "min" to query?.minLongEdge,
                    "color" to query?.color?.name, "days" to query?.recentDays)
            },
            restore = { values ->
                val query = (values["text"] as? String)?.let { text ->
                    GalleryQuery(text, GalleryOrientation.entries.find { it.name == values["orientation"] },
                        values["min"] as? Int ?: 0, GalleryColor.entries.find { it.name == values["color"] },
                        values["days"] as? Int)
                }
                ViewerSession(GalleryBookmark(values.getValue("id") as Int, values["date"] as? Long,
                    values.getValue("url") as String, values["album"] as? String, query))
            }
        )
    }
}
