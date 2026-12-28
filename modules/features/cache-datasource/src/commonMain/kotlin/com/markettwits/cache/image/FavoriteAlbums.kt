package com.markettwits.cache.image

import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.extensions.updatesOrEmpty
import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid
import kotlin.time.Clock

/** The save date distinguishes a new favorite from a deleted item with a reused ID. */
@Serializable
data class AlbumMember(val id: Int, val created: Long)

@Serializable
data class FavoriteAlbum(
    val id: String,
    val name: String,
    val hidden: Boolean,
    val members: Set<AlbumMember> = emptySet(),
    val cover: AlbumMember? = null,
    val pinned: Boolean = false,
    val createdAt: Long = 0L,
    val lastAddition: Long = 0L
) {
    fun withMembers(items: Set<AlbumMember>) = copy(members = items, cover = cover?.takeIf { it in items })

    companion object {
        const val MAX_NAME = 60
        fun validName(name: String) = name.isNotBlank() && name.length <= MAX_NAME && name.none { it.isISOControl() }
    }
}

data class AlbumRemoval(
    val albumId: String,
    val name: String,
    val hidden: Boolean,
    val members: Set<AlbumMember>,
    val cover: AlbumMember?
) {
    fun including(previous: AlbumRemoval?): AlbumRemoval =
        if (previous == null || previous.albumId != albumId || previous.hidden != hidden) this
        else copy(members = previous.members + members, cover = cover ?: previous.cover)
}

private val ImageFavoriteCache.member get() = AlbumMember(id, created)

class FavoriteAlbums(
    private val store: KStore<List<FavoriteAlbum>>,
    private val database: ImagesCacheDataSource
) {
    val updates get() = store.updatesOrEmpty

    suspend fun create(name: String, hidden: Boolean, selection: Set<AlbumMember> = emptySet()): FavoriteAlbum {
        val now = Clock.System.now().toEpochMilliseconds()
        val album = FavoriteAlbum(Uuid.random().toString(), name.trim(), hidden, selection,
            createdAt = now, lastAddition = if (selection.isEmpty()) 0L else now)
        validateSelection(selection, hidden)
        store.update { stored ->
            val albums = stored.orEmpty()
            validateName(albums, album)
            albums + album
        }
        return album
    }

    private fun validateName(albums: List<FavoriteAlbum>, candidate: FavoriteAlbum) {
        require(FavoriteAlbum.validName(candidate.name))
        require(albums.none { it.hidden == candidate.hidden && it.id != candidate.id &&
            it.name.equals(candidate.name, ignoreCase = true) })
    }

    private suspend fun validateSelection(selection: Set<AlbumMember>, hidden: Boolean) {
        if (selection.isEmpty()) return
        val valid = database.getAll().filter { it.protected == hidden }.mapTo(mutableSetOf()) { it.member }
        require(valid.containsAll(selection))
    }

    suspend fun setPinned(id: String, pinned: Boolean) {
        store.update { stored ->
            val albums = stored.orEmpty()
            require(albums.any { it.id == id })
            albums.map { if (it.id == id) it.copy(pinned = pinned) else it }
        }
    }

    suspend fun rename(id: String, name: String) {
        store.update { stored ->
            val albums = stored.orEmpty()
            val renamed = albums.first { it.id == id }.copy(name = name.trim())
            validateName(albums, renamed)
            albums.map { if (it.id == id) renamed else it }
        }
    }

    suspend fun delete(id: String) {
        store.update { it.orEmpty().filterNot { album -> album.id == id } }
    }

    suspend fun setCover(id: String, member: AlbumMember) {
        store.update { stored ->
            stored.orEmpty().map { album ->
                if (album.id != id) album else {
                    require(member in album.members)
                    album.copy(cover = member)
                }
            }
        }
    }

    /** Capture exactly the members removed by this write, including a removed cover. */
    suspend fun remove(id: String, hidden: Boolean, selection: Set<AlbumMember>): AlbumRemoval? {
        var removal: AlbumRemoval? = null
        store.update { stored ->
            val albums = stored.orEmpty()
            val album = albums.first { it.id == id && it.hidden == hidden }
            val removed = selection.intersect(album.members)
            if (removed.isEmpty()) return@update albums
            removal = AlbumRemoval(id, album.name, hidden, removed, album.cover?.takeIf { it in removed })
            albums.map { if (it.id == id) it.withMembers(it.members - removed) else it }
        }
        return removal
    }

    suspend fun undoRemoval(removal: AlbumRemoval) {
        validateSelection(removal.members, removal.hidden)
        store.update { stored ->
            val albums = stored.orEmpty()
            require(albums.any { it.id == removal.albumId && it.hidden == removal.hidden })
            albums.map { album ->
                if (album.id != removal.albumId) album
                else album.copy(members = album.members + removal.members, cover = album.cover ?: removal.cover)
            }
        }
    }

    /** Apply only explicit choices, leaving partially selected albums untouched. */
    suspend fun edit(hidden: Boolean, selection: Set<AlbumMember>, changes: Map<String, Boolean>) {
        require(selection.isNotEmpty())
        validateSelection(selection, hidden)
        store.update { stored ->
            val albums = stored.orEmpty()
            require(albums.count { it.hidden == hidden && it.id in changes } == changes.size)
            albums.map { album ->
                when (changes[album.id]) {
                    true -> if (album.members.containsAll(selection)) album else
                        album.withMembers(album.members + selection).copy(lastAddition = Clock.System.now().toEpochMilliseconds())
                    false -> album.withMembers(album.members - selection)
                    null -> album
                }
            }
        }
    }

    internal suspend fun checkReadable() {
        store.get()
    }

    internal suspend fun snapshot(images: List<ImageFavoriteCache>, includeHidden: Boolean): List<FavoriteAlbum> {
        val visible = images.associate { it.member to it.protected }
        return store.get().orEmpty().filter { includeHidden || !it.hidden }.map { album ->
            album.withMembers(album.members.filterTo(mutableSetOf()) { visible[it] == album.hidden })
        }
    }

    // Merge by section and name. Local favorites may have different dates than the backup.
    internal suspend fun restore(albums: List<FavoriteAlbum>, incoming: List<ImageFavoriteCache>) {
        if (albums.isEmpty()) return
        // The favorites merge treats an existing URL as a duplicate even when its ID changed.
        // Never attach an unrelated photo that now occupies the old ID or cross a privacy boundary.
        val local = database.getAll()
        val byUrl = local.associateBy { it.netUrl }
        val sections = local.associate { it.member to it.protected }
        val mapping = buildMap {
            for (item in incoming) {
                val match = byUrl[item.netUrl] ?: continue
                if (match.protected == item.protected) put(item.member, match.member)
            }
        }
        store.update { stored ->
            val result = stored.orEmpty().toMutableList()
            val indices = result.withIndex().associate { (index, album) ->
                (album.hidden to album.name.lowercase()) to index
            }.toMutableMap()
            albums.forEach { album ->
                val key = album.hidden to album.name.lowercase()
                val members = album.members.mapNotNullTo(mutableSetOf(), mapping::get)
                val cover = album.cover?.let(mapping::get)
                val index = indices[key]
                if (index == null) {
                    indices[key] = result.size
                    result.add(album.copy(id = Uuid.random().toString(), members = members, cover = cover))
                } else {
                    val current = result[index]
                    // Deleted members can still be present for Undo. Only a live local cover
                    // takes precedence over a valid one from the backup.
                    val keepCover = current.cover?.let { sections[it] == current.hidden } == true
                    result[index] = current.copy(
                        members = current.members + members,
                        cover = if (keepCover) current.cover else cover ?: current.cover
                    )
                }
            }
            result
        }
    }
}
