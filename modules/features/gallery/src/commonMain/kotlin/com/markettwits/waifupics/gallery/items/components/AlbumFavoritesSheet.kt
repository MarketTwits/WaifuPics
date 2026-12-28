package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.markettwits.cache.image.AlbumMember
import com.markettwits.cache.image.FavoriteAlbum
import com.markettwits.cache.image.FavoriteAlbums
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import com.markettwits.waifupics.gallery.items.model.GalleryCollections
import com.markettwits.waifupics.gallery.items.model.member
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

/** A temporary picker leaves the current album, query, selection and scroll state intact. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumFavoritesSheet(library: GalleryCollections, album: FavoriteAlbum, onDismiss: () -> Unit) {
    val albums = ApplicationViewModel<FavoriteAlbums>()
    val candidates = remember(library.favorites, album) { library.candidates(album) }
    val chosen = remember(album.id) { mutableStateMapOf<AlbumMember, Boolean>() }
    val eligible = remember(candidates) { candidates.mapNotNull { it.member() }.toSet() }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(eligible) { chosen.keys.retainAll(eligible) }

    WaifuSheet(stringResource(Res.string.album_add), onDismiss) { dismiss ->
        if (candidates.isEmpty()) {
            Text(stringResource(Res.string.album_no_candidates), Modifier.padding(24.dp))
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(100.dp),
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(candidates, key = { it.id }) { image ->
                    val member = checkNotNull(image.member())
                    val checked = member in chosen
                    Box(Modifier.aspectRatio(.8f).clip(MaterialTheme.shapes.medium)
                        .toggleable(checked, enabled = !saving, role = Role.Checkbox) {
                            if (it) chosen[member] = true else chosen.remove(member)
                        }) {
                        AsyncImage(rememberGalleryImageRequest(image), stringResource(Res.string.gallery_saved_image, image.created),
                            Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Surface(Modifier.align(Alignment.TopEnd).padding(6.dp), shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surface) {
                            Icon(if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                null, tint = if (checked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            if (failed) Text(stringResource(Res.string.album_error), Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.error)
            WaifuActionButton(stringResource(Res.string.album_add_count, chosen.size), {
                val members = chosen.keys.intersect(eligible)
                if (!saving && members.isNotEmpty()) {
                    saving = true
                    failed = false
                    scope.launch {
                        try {
                            albums.edit(album.hidden, members, mapOf(album.id to true))
                            dismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                            saving = false
                        }
                    }
                }
            }, Modifier.fillMaxWidth().padding(16.dp), enabled = !saving && chosen.isNotEmpty())
        }
    }
}
