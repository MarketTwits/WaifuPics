package com.markettwits.waifupics.gallery.items.model

import com.markettwits.cache.image.AlbumMember
import com.markettwits.cache.image.FavoriteAlbum
import kotlin.time.Clock

data class GalleryCollection(
    val key: String,
    val ids: Set<Int>,
    val cover: ImageFavoriteUi.Base?,
    val album: FavoriteAlbum? = null
) {
    companion object {
        const val RECENT = "recent"
        const val UNSORTED = "unsorted"
    }
}

enum class AlbumSort { Name, Newest, LastAddition }

data class GalleryCollections(
    val entries: List<GalleryCollection> = emptyList(),
    val active: GalleryCollection? = null,
    val sort: AlbumSort = AlbumSort.Name,
    val favorites: List<ImageFavoriteUi.Base> = emptyList()
) {
    val albums get() = entries.filter { it.album != null }

    internal fun candidates(album: FavoriteAlbum): List<ImageFavoriteUi.Base> =
        favorites.filter { image ->
            image.protected == album.hidden && image.member()?.let { it !in album.members } == true
        }

    internal fun filter(section: ImageFavoriteUiState): ImageFavoriteUiState {
        val scope = active ?: return section
        val matches = section.items.filter { it.id in scope.ids }
        return when {
            section is ImageFavoriteUiState.Error -> ImageFavoriteUiState.Error(matches)
            section is ImageFavoriteUiState.Loading -> section
            matches.isEmpty() -> ImageFavoriteUiState.Empty
            else -> ImageFavoriteUiState.Base(matches)
        }
    }
}

internal fun ImageFavoriteUi.member() = savedAt?.let { AlbumMember(id, it) }

internal fun galleryCollections(
    section: ImageFavoriteUiState,
    albums: List<FavoriteAlbum>,
    hidden: Boolean,
    selected: String?,
    now: Long = Clock.System.now().toEpochMilliseconds(),
    sort: AlbumSort = AlbumSort.Name
): GalleryCollections {
    val images = section.items.mapNotNull { (it as? ImageFavoriteUi.Base)?.takeIf { photo -> photo.protected == hidden } }
    val visibleAlbums = albums.filter { it.hidden == hidden }
    val byId = if (visibleAlbums.any { it.members.isNotEmpty() }) images.associateBy { it.id } else emptyMap()
    fun resolve(member: AlbumMember) = byId[member.id]?.takeIf { it.savedAt == member.created }
    val assigned = mutableSetOf<Int>()
    val custom = visibleAlbums.map { album ->
        val members = album.members.mapNotNull(::resolve)
        val ids = members.mapTo(mutableSetOf()) { it.id }
        assigned.addAll(ids)
        val cover = album.cover?.let(::resolve)?.takeIf { it.id in ids }
            ?: members.maxByOrNull { it.savedAt ?: 0L }
        GalleryCollection(album.id, ids, cover, album)
    }
    val order = compareByDescending<GalleryCollection> { it.album?.pinned == true }
    val ordered = when (sort) {
        AlbumSort.Name -> order.thenBy { it.album?.name?.lowercase() }
        // Older stores have no timestamps. Their insertion order still records creation order.
        AlbumSort.Newest -> order.thenByDescending { it.album?.createdAt }
        AlbumSort.LastAddition -> order.thenByDescending { it.album?.lastAddition }
    }
    val sorted = (if (sort == AlbumSort.Name) custom else custom.asReversed()).sortedWith(ordered)

    fun smart(key: String, include: (ImageFavoriteUi.Base) -> Boolean): GalleryCollection {
        val ids = mutableSetOf<Int>()
        var cover: ImageFavoriteUi.Base? = null
        for (image in images) if (include(image)) {
            if (cover == null) cover = image
            ids.add(image.id)
        }
        return GalleryCollection(key, ids, cover)
    }

    val week = (now - 7L * 24 * 60 * 60 * 1000)..now
    val entries = sorted + listOf(
        smart(GalleryCollection.RECENT) { it.savedAt?.let(week::contains) == true },
        smart(GalleryCollection.UNSORTED) { it.id !in assigned }
    )
    return GalleryCollections(entries, entries.firstOrNull { it.key == selected }, sort, images)
}
