package com.markettwits.cache.image

import io.github.xxfast.kstore.KStore
import io.github.xxfast.kstore.extensions.updatesOrEmpty
import kotlinx.coroutines.flow.Flow

class ImagesCacheDataSource(
    private val cache: KStore<List<ImageFavoriteCache>>,
) {

    suspend fun write(data: ImageFavoriteCache) {
        cache.update {
            val images = it.orEmpty()
            // Keep the original save date and position when the same image is liked again.
            if (images.any { image -> image.id == data.id || image.netUrl == data.netUrl }) images
            else images.plus(data)
        }
    }

    // Resolve duplicates inside the store update so edits made during preview win as well.
    internal suspend fun mergeFavorites(incoming: List<ImageFavoriteCache>): List<ImageFavoriteCache> {
        var added = emptyList<ImageFavoriteCache>()
        cache.update { stored ->
            val current = stored.orEmpty()
            val ids = current.mapTo(mutableSetOf()) { it.id }
            val urls = current.mapTo(mutableSetOf()) { it.netUrl }
            val additions = incoming.filter { image ->
                if (image.id in ids || image.netUrl in urls) false
                else {
                    ids.add(image.id)
                    urls.add(image.netUrl)
                    true
                }
            }
            added = additions
            current + additions
        }
        return added
    }

    internal suspend fun rollbackImport(added: List<ImageFavoriteCache>) {
        val inserted = added.associateBy { it.id }
        cache.update { stored -> stored.orEmpty().filterNot { inserted[it.id] == it } }
    }

    suspend fun getAll(): List<ImageFavoriteCache> = cache.get() ?: emptyList()

    suspend fun delete(id: Int) {
        delete(listOf(id))
    }

    suspend fun delete(imageUrl: String) {
        cache.update { it.orEmpty().filterNot { image -> image.netUrl == imageUrl } }
    }

    suspend fun delete(id: List<Int>) {
        val ids = id.toSet()
        cache.update { it.orEmpty().filterNot { image -> image.id in ids } }
    }

    suspend fun removeForUndo(expected: Set<FavoriteIdentity>): FavoriteImageRemoval {
        var removal = FavoriteImageRemoval(emptyList(), emptyList())
        cache.update { stored ->
            val before = stored.orEmpty()
            // Match inside the atomic update, not against an earlier snapshot of the store.
            val byId = expected.associateBy { it.id }
            val (removed, remaining) = before.partition { image ->
                val key = byId[image.id]
                key != null && key.created == image.created && key.url == image.netUrl
            }
            removal = FavoriteImageRemoval(before, removed)
            remaining
        }
        return removal
    }

    suspend fun restoreRemoved(removals: List<FavoriteImageRemoval>) {
        cache.update { restoreFavoriteImages(it.orEmpty(), removals) }
    }

    /** The URL check and mutation share KStore's lock, including concurrent imports. */
    internal suspend fun toggle(image: ImageFavoriteCache) {
        cache.update { stored ->
            val current = stored.orEmpty()
            when {
                current.any { it.netUrl == image.netUrl } -> current.filterNot { it.netUrl == image.netUrl }
                current.any { it.id == image.id } -> current
                else -> current + image
            }
        }
    }

    fun observeFavoriteImages(): Flow<List<ImageFavoriteCache>> = cache.updatesOrEmpty
}
