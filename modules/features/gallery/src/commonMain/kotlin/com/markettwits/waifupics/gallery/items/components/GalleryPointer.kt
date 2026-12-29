package com.markettwits.waifupics.gallery.items.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import com.markettwits.cache.image.AlbumMember
import com.markettwits.cache.image.FavoriteAlbum
import com.markettwits.cache.image.FavoriteAlbums
import com.markettwits.core_ui.components.design.WaifuTextButton
import com.markettwits.core_ui.components.design.WaifuAlertDialog
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

internal data class GalleryDrop(val target: FavoriteAlbum, val source: FavoriteAlbum?, val members: Set<AlbumMember>)

internal class GalleryPointer {
    val hoveredPhoto get() = hoveredImage?.id
    var hoveredImage by mutableStateOf<ImageFavoriteUi?>(null)
    val focusedPhoto get() = focusedImage?.id
    var focusedImage by mutableStateOf<ImageFavoriteUi?>(null)
    var quickLook by mutableStateOf<Int?>(null)
    var menu by mutableStateOf<Pair<Int, Offset>?>(null)
    var drop by mutableStateOf<GalleryDrop?>(null)
    var dragging by mutableStateOf(false)
    var over by mutableStateOf<String?>(null)
    val targets = mutableMapOf<String, Rect>()
    var origin = Offset.Zero
}

@Composable
internal fun Modifier.galleryMouse(
    state: LazyGridState, pointer: GalleryPointer, ids: List<Int>, selected: Set<Int>,
    library: GalleryCollections, onSelect: (Set<Int>) -> Unit, rowPhoto: ((Int, Float, Float) -> Int?)?,
    obscuredTop: () -> Float
): Modifier {
    val current by rememberUpdatedState(selected)
    val collections by rememberUpdatedState(library)
    val select by rememberUpdatedState(onSelect)
    val hit by rememberUpdatedState(rowPhoto)
    val header by rememberUpdatedState(obscuredTop)
    return onGloballyPositioned { pointer.origin = it.localToWindow(Offset.Zero) }
        .pointerInput(pointer, state, ids) {
            val inset = WaifuSpacing.content.toPx()
            awaitEachGesture {
                // awaitFirstDown filters out secondary mouse presses on Desktop.
                var event: PointerEvent
                do {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.type != PointerEventType.Press)
                val down = event.changes.singleOrNull() ?: return@awaitEachGesture
                if (down.type != PointerType.Mouse || down.isConsumed || down.position.y < header()) return@awaitEachGesture
                val id = state.photoAt(down.position, inset, rowPhotoAt = hit) ?: return@awaitEachGesture
                val keys = currentEvent.keyboardModifiers
                val menu = currentEvent.buttons.isSecondaryPressed
                if (menu || keys.isShiftPressed || keys.isCtrlPressed || keys.isMetaPressed) {
                    down.consume()
                    val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
                    up.consume()
                    when {
                        menu -> pointer.menu = id to down.position
                        keys.isShiftPressed -> select(extendGallerySelection(ids, current, id))
                        else -> select(if (id in current) current - id else current + id)
                    }
                    return@awaitEachGesture
                }
                if (!currentEvent.buttons.isPrimaryPressed || collections.entries.none { it.album != null }) return@awaitEachGesture
                try {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                        if (change.id != down.id || change.isConsumed) break
                        if (!pointer.dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            pointer.dragging = true
                        }
                        if (pointer.dragging) {
                            change.consume()
                            val position = pointer.origin + change.position
                            pointer.over = pointer.targets.entries.firstOrNull { it.value.contains(position) }?.key
                        }
                        if (!change.pressed) {
                            val source = collections.active?.album
                            val target = collections.entries.firstOrNull { it.key == pointer.over }?.album
                            if (target != null && target.id != source?.id) {
                                val chosen = if (id in current) current else setOf(id)
                                val members = collections.favorites.filter { it.id in chosen }.mapNotNull { it.member() }.toSet()
                                if (members.isNotEmpty()) pointer.drop = GalleryDrop(target, source, members)
                            }
                            break
                        }
                    }
                } finally {
                    pointer.dragging = false
                    pointer.over = null
                }
            }
        }
}

@Composable
internal fun GalleryPointerActions(
    pointer: GalleryPointer, selected: Set<Int>, onSelect: (Int) -> Unit, onOpen: (Int) -> Unit,
    onAlbums: (Int) -> Unit, onApplied: () -> Unit
) {
    pointer.menu?.let { (id, point) ->
        val offset = with(LocalDensity.current) { DpOffset(point.x.toDp(), point.y.toDp()) }
        DropdownMenu(expanded = true, onDismissRequest = { pointer.menu = null }, offset = offset) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.gallery_open)) },
                onClick = { pointer.menu = null; onOpen(id) })
            DropdownMenuItem(text = {
                Text(stringResource(if (id in selected) Res.string.gallery_deselect_one else Res.string.gallery_select_short))
            }, onClick = { pointer.menu = null; onSelect(id) })
            DropdownMenuItem(text = { Text(stringResource(Res.string.albums)) },
                onClick = { pointer.menu = null; onAlbums(id) })
        }
    }
    pointer.drop?.let { drop ->
        val albums = ApplicationViewModel<FavoriteAlbums>()
        val scope = rememberCoroutineScope()
        var busy by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        fun apply(move: Boolean) {
            if (busy) return
            busy = true
            scope.launch {
                try {
                    val changes = buildMap {
                        put(drop.target.id, true)
                        if (move) drop.source?.let { put(it.id, false) }
                    }
                    albums.edit(drop.target.hidden, drop.members, changes)
                    pointer.drop = null
                    onApplied()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    busy = false
                    failed = true
                }
            }
        }
        WaifuAlertDialog(onDismissRequest = { if (!busy) pointer.drop = null },
            title = { Text(stringResource(Res.string.gallery_drop_title, drop.target.name)) },
            text = { Text(if (failed) stringResource(Res.string.album_error)
                else stringResource(Res.string.gallery_drop_count, drop.members.size)) },
            confirmButton = {
                WaifuTextButton(enabled = !busy, onClick = { apply(false) }) {
                    Text(stringResource(Res.string.gallery_drag_copy, drop.target.name))
                }
            },
            dismissButton = {
                WaifuTextButton(enabled = !busy, onClick = { pointer.drop = null }) { Text(stringResource(Res.string.close)) }
                if (drop.source != null) WaifuTextButton(enabled = !busy, onClick = { apply(true) }) {
                    Text(stringResource(Res.string.gallery_drag_move, drop.target.name))
                }
            })
    }
}
