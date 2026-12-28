package com.markettwits.cache.image

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class FavoritesDocument(
    val format: String,
    val version: Int,
    val favorites: List<ImageFavoriteCache>,
    val albums: List<FavoriteAlbum> = emptyList()
)

class PendingRestore internal constructor(
    internal val favorites: List<ImageFavoriteCache>,
    internal val albums: List<FavoriteAlbum>,
    val newFavorites: Int
) {
    val albumCount = albums.size
    val total = favorites.size
    val hidden = favorites.count { it.protected }
}

/** Portable metadata only. The local offline originals belong to this installation. */
class FavoritesBackup(
    private val database: ImagesCacheDataSource,
    private val albums: FavoriteAlbums? = null
) {
    private val transfer = Mutex()

    suspend fun export(includeHidden: Boolean = false): ByteArray = withContext(Dispatchers.Default) {
        val favorites = database.getAll().filter { includeHidden || !it.protected }
        val collections = albums?.snapshot(favorites, includeHidden).orEmpty()
        require(favorites.isNotEmpty() || collections.isNotEmpty())
        val document = FavoritesDocument(FORMAT, if (collections.isEmpty()) 1 else 2, favorites, collections)
        favorites.forEach(::validate)
        json.encodeToString(document).encodeToByteArray().also { require(it.size <= MAX_BYTES) }
    }

    suspend fun preview(bytes: ByteArray): PendingRestore = withContext(Dispatchers.Default) {
        require(bytes.size in 1..MAX_BYTES)
        val document = json.decodeFromString<FavoritesDocument>(bytes.decodeToString(throwOnInvalidSequence = true))
        require(document.format == FORMAT && document.version in 1..2)
        require(document.version == 2 || document.albums.isEmpty())
        require(document.favorites.isNotEmpty() || document.albums.isNotEmpty())
        val ids = mutableSetOf<Int>()
        val urls = mutableSetOf<String>()
        document.favorites.forEach { photo ->
            validate(photo)
            require(ids.add(photo.id) && urls.add(photo.netUrl))
        }
        if (document.albums.isNotEmpty()) {
            require(albums != null)
            val sections = document.favorites.associate { AlbumMember(it.id, it.created) to it.protected }
            val names = mutableSetOf<Pair<Boolean, String>>()
            val albumIds = mutableSetOf<String>()
            document.albums.forEach { album ->
                require(album.id.isNotBlank() && albumIds.add(album.id))
                require(names.add(album.hidden to album.name.lowercase()))
                require(album.createdAt >= 0L && album.lastAddition >= 0L)
                require(FavoriteAlbum.validName(album.name) && album.name == album.name.trim())
                require(album.members.all { sections[it] == album.hidden })
                require(album.cover == null || album.cover in album.members)
            }
        }
        val existing = database.getAll()
        val byId = existing.mapTo(mutableSetOf()) { it.id }
        val byUrl = existing.mapTo(mutableSetOf()) { it.netUrl }
        PendingRestore(document.favorites, document.albums,
            document.favorites.count { it.id !in byId && it.netUrl !in byUrl })
    }

    suspend fun restore(preview: PendingRestore): Int = withContext(Dispatchers.Default) {
        transfer.withLock {
            // Validate both stores before committing. A cancelled sheet must not interrupt
            // the merge between writes. Roll back only entries added by this attempt.
            if (preview.albums.isNotEmpty()) requireNotNull(albums).checkReadable()
            ensureActive()
            withContext(NonCancellable) {
                val added = database.mergeFavorites(preview.favorites)
                try {
                    albums?.restore(preview.albums, preview.favorites)
                    added.size
                } catch (failure: Exception) {
                    if (added.isNotEmpty()) database.rollbackImport(added)
                    throw failure
                }
            }
        }
    }

    companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
        private const val FORMAT = "WaifuPics.favorites"
        private val json = Json { ignoreUnknownKeys = true }
        private val imageUrl = Regex("""https://(?:[a-zA-Z0-9-]+\.)+[a-zA-Z]{2,63}/[^\s\\]+""")

        private fun validate(image: ImageFavoriteCache) {
            require(image.id >= 0 && image.created in 0..253402214399999L)
            require(image.width in 0..100_000 && image.height in 0..100_000)
            require(image.netUrl.length <= 8192 && imageUrl.matches(image.netUrl))
            image.metadata?.let { info ->
                require(info.tags.size <= 2048 && info.colorPalette.size <= 256)
                require(info.colorPalette.all { it.size == 3 && it.all { channel -> channel in 0..255 } })
                val source = info.sourceUrl
                require(source.isNullOrBlank() || source.startsWith("https://") || source.startsWith("http://"))
            }
        }
    }
}
