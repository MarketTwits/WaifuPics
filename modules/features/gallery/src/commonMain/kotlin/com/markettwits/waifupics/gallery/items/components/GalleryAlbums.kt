package com.markettwits.waifupics.gallery.items.components

import com.markettwits.core_ui.components.guide.*
import com.markettwits.core_ui.components.design.WaifuTextButton
import com.markettwits.core_ui.components.design.WaifuAlertDialog
import androidx.compose.foundation.background
import androidx.compose.animation.Crossfade
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.markettwits.waifupics.gallery.common.placeholder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.markettwits.cache.image.AlbumMember
import com.markettwits.cache.image.FavoriteAlbum
import com.markettwits.cache.image.FavoriteAlbums
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.common.rememberGalleryImageRequest
import com.markettwits.waifupics.gallery.items.model.*
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun GalleryCollection.label(): String = when (key) {
    GalleryCollection.RECENT -> stringResource(Res.string.album_recent)
    GalleryCollection.UNSORTED -> stringResource(Res.string.album_unsorted)
    else -> album?.name.orEmpty()
}

@Composable
internal fun CollectionBar(
    library: GalleryCollections, pointer: GalleryPointer, onAdd: () -> Unit, onOpen: (String?) -> Unit, onAlbums: () -> Unit, modifier: Modifier
) {
    val list = rememberLazyListState()
    val active = library.active
    val position = library.entries.indexOfFirst { it.key == active?.key } + 1
    LaunchedEffect(position, active?.key) {
        if (list.layoutInfo.visibleItemsInfo.none { it.index == position &&
                it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }) {
            list.scrollToItem(position)
        }
    }
    Row(modifier.padding(start = WaifuSpacing.content), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(onClick = onAlbums, modifier = Modifier.guideTarget(Tip.Albums), contentPadding = PaddingValues(horizontal = 12.dp)) {
            Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.albums), maxLines = 1)
        }
        if (active?.album != null) {
            IconButton(onClick = onAdd) {
                Icon(Icons.Outlined.AddPhotoAlternate, stringResource(Res.string.album_add))
            }
        }
        LazyRow(Modifier.weight(1f), state = list,
            horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small),
            contentPadding = PaddingValues(start = WaifuSpacing.item, end = WaifuSpacing.content)) {
            item {
                FilterChip(active == null, { onOpen(null) }, label = { Text(stringResource(Res.string.album_all)) })
            }
            items(library.entries, key = { it.key }) { collection ->
                val selected = active?.key == collection.key
                DisposableEffect(pointer, collection.key) {
                    onDispose { pointer.targets.remove(collection.key) }
                }
                val dropTarget = pointer.dragging && pointer.over == collection.key && collection.album != null
                FilterChip(selected || dropTarget, { onOpen(if (selected) null else collection.key) },
                    modifier = Modifier.onGloballyPositioned {
                        if (collection.album != null) pointer.targets[collection.key] = it.boundsInWindow()
                    },
                    shape = if (selected) CircleShape else MaterialTheme.shapes.small,
                    leadingIcon = if (selected || collection.album?.pinned == true) ({
                        Icon(if (selected) Icons.Outlined.Check else Icons.Outlined.PushPin, null, Modifier.size(16.dp))
                    }) else null,
                    label = { Text(collection.label(), Modifier.widthIn(max = 160.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumSheet(
    selection: Set<AlbumMember> = emptySet(),
    onApplied: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val gallery = ApplicationViewModel<GalleryViewModel>()
    val albums = ApplicationViewModel<FavoriteAlbums>()
    val library by gallery.collections.collectAsState()
    val hidden by gallery.hiddenMode.collectAsState()
    val haptic = LocalHapticFeedback.current
    val picking = selection.isNotEmpty()
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<FavoriteAlbum?>(null) }
    var deleting by remember { mutableStateOf<FavoriteAlbum?>(null) }
    val changes = remember(selection) { mutableStateMapOf<String, Boolean>() }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun write(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                action()
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    val title = if (picking) stringResource(Res.string.album_organize, selection.size)
        else stringResource(Res.string.albums)
    WaifuSheet(title, onDismiss) { dismiss ->
        val custom = remember(library) { library.albums }
        Row(Modifier.fillMaxWidth().padding(horizontal = WaifuSpacing.screen, vertical = WaifuSpacing.small),
            verticalAlignment = Alignment.CenterVertically) {
            WaifuActionButton(stringResource(Res.string.album_new), { creating = true },
                Modifier.weight(1f), icon = Icons.Outlined.Add, enabled = !busy)
            if (custom.size > 1) AlbumSortMenu(library.sort, gallery::sortAlbums)
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed && !creating && renaming == null && deleting == null)
            Text(stringResource(Res.string.album_error), Modifier.padding(WaifuSpacing.content),
            color = MaterialTheme.colorScheme.error)
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false),
            contentPadding = PaddingValues(horizontal = WaifuSpacing.screen, vertical = WaifuSpacing.small)) {
            if (custom.isEmpty()) item {
                Text(stringResource(Res.string.album_intro), Modifier.padding(vertical = WaifuSpacing.content),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(if (picking) custom else library.entries, key = { it.key }) { entry ->
                val album = entry.album
                val initial = remember(album, selection) {
                    when (selection.count { album?.members?.contains(it) == true }) {
                        0 -> ToggleableState.Off
                        selection.size -> ToggleableState.On
                        else -> ToggleableState.Indeterminate
                    }
                }
                val state = changes[entry.key]?.let { ToggleableState(it) } ?: initial
                val interaction = if (picking) Modifier.triStateToggleable(state, enabled = !busy, role = Role.Checkbox) {
                    // For a mixed selection the third tap restores its original membership.
                    val next = state != ToggleableState.On
                    if (ToggleableState(next) == initial ||
                        (initial == ToggleableState.Indeterminate && state == ToggleableState.Off)) {
                        changes.remove(entry.key)
                    } else changes[entry.key] = next
                } else Modifier.clickable(enabled = !busy) {
                    gallery.openCollection(entry.key)
                    dismiss()
                }
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).then(interaction)
                    .padding(vertical = WaifuSpacing.small), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
                    AlbumCover(entry)
                    Column(Modifier.weight(1f)) {
                        Text(entry.label(), style = MaterialTheme.typography.titleMedium, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                        Crossfade(entry.ids.size, animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                            label = "Album count") { count ->
                            Text(if (count == 1) stringResource(Res.string.album_single)
                                else stringResource(Res.string.album_count, count),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (picking) {
                        val single = selection.singleOrNull()
                        if (single != null && album != null && single in album.members && state == ToggleableState.On) {
                            IconButton(enabled = !busy && changes.isEmpty() && album.cover != single, onClick = {
                                write {
                                    albums.setCover(album.id, single)
                                    onApplied()
                                    dismiss()
                                }
                            }) {
                                Icon(Icons.Outlined.Image, stringResource(Res.string.album_set_cover, album.name))
                            }
                        }
                        TriStateCheckbox(state, onClick = null, modifier = Modifier.padding(end = WaifuSpacing.item))
                    } else {
                        if (album?.pinned == true) Icon(Icons.Outlined.PushPin,
                            stringResource(Res.string.album_pinned), Modifier.size(16.dp))
                        if (library.active?.key == entry.key) Icon(Icons.Outlined.Check, null,
                            tint = MaterialTheme.colorScheme.primary)
                        if (album != null) AlbumMenu(album, { renaming = album }, { deleting = album }) {
                            write { albums.setPinned(album.id, !album.pinned) }
                        }
                    }
                }
            }
        }
        if (picking && custom.isNotEmpty()) {
            WaifuActionButton(stringResource(Res.string.gallery_apply), {
                val edits = changes.toMap()
                write {
                    albums.edit(hidden, selection, edits)
                    onApplied()
                    dismiss()
                }
            }, Modifier.fillMaxWidth().padding(WaifuSpacing.screen), enabled = !busy && changes.isNotEmpty())
        } else Spacer(Modifier.height(WaifuSpacing.screen))

        if (creating || renaming != null) {
            val original = renaming
            AlbumNameDialog(original, custom, busy, failed, hidden, onDismiss = { creating = false; renaming = null; failed = false }) { name ->
                write {
                    if (original != null) albums.rename(original.id, name)
                    else albums.create(name, hidden, selection)
                    creating = false
                    renaming = null
                    if (picking && changes.isEmpty()) {
                        onApplied()
                        dismiss()
                    }
                }
            }
        }
        deleting?.let { album ->
            WaifuAlertDialog(onDismissRequest = { deleting = null },
                title = { Text(stringResource(Res.string.album_delete_title, album.name)) },
                text = { Text(stringResource(if (failed) Res.string.album_error else Res.string.album_delete_hint)) },
                confirmButton = {
                    WaifuTextButton(enabled = !busy, onClick = { write { albums.delete(album.id); deleting = null } }) {
                        Text(stringResource(Res.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { WaifuTextButton(onClick = { deleting = null }) { Text(stringResource(Res.string.close)) } })
        }
    }
}

@Composable
private fun AlbumCover(entry: GalleryCollection) {
    val cover = entry.cover
    val scheme = MaterialTheme.colorScheme
    val base = cover?.placeholder(scheme.surfaceContainerHighest) ?: scheme.secondaryContainer
    val shape = MaterialTheme.shapes.medium
    Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
        // Use the cover palette for depth without decoding more images per row.
        if (entry.ids.size > 1) {
            Box(Modifier.size(49.dp).graphicsLayer { rotationZ = -10f }.background(base, shape))
        }
        Crossfade(cover, modifier = Modifier.size(49.dp).clip(shape).background(base),
            animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(), label = "Album cover") { item ->
            if (item != null) AsyncImage(rememberGalleryImageRequest(item), null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PhotoLibrary, null, tint = scheme.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun AlbumSortMenu(sort: AlbumSort, onSort: (AlbumSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.AutoMirrored.Outlined.Sort, stringResource(Res.string.album_sort))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            AlbumSort.entries.forEach { option ->
                val label = when (option) {
                    AlbumSort.Name -> Res.string.album_sort_name
                    AlbumSort.Newest -> Res.string.album_sort_new
                    AlbumSort.LastAddition -> Res.string.album_sort_added
                }
                DropdownMenuItem(text = { Text(stringResource(label)) },
                    leadingIcon = { if (sort == option) Icon(Icons.Outlined.Check, null) else Spacer(Modifier.size(24.dp)) },
                    onClick = { open = false; onSort(option) })
            }
        }
    }
}

@Composable
private fun AlbumMenu(album: FavoriteAlbum, rename: () -> Unit, delete: () -> Unit, togglePin: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(Res.string.album_manage, album.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(if (album.pinned) Res.string.album_unpin else Res.string.album_pin)) },
                onClick = { open = false; togglePin() })
            DropdownMenuItem(text = { Text(stringResource(Res.string.album_rename)) },
                onClick = { open = false; rename() })
            DropdownMenuItem(text = { Text(stringResource(Res.string.album_delete),
                color = MaterialTheme.colorScheme.error) }, onClick = { open = false; delete() })
        }
    }
}

@Composable
private fun AlbumNameDialog(
    original: FavoriteAlbum?, entries: List<GalleryCollection>, busy: Boolean, failed: Boolean, hidden: Boolean,
    onDismiss: () -> Unit, onSave: (String) -> Unit
) {
    var name by if (hidden) remember(original) { mutableStateOf(original?.name.orEmpty()) }
        else rememberSaveable(original?.id) { mutableStateOf(original?.name.orEmpty()) }
    val value = name.trim()
    val duplicate = entries.any { it.key != original?.id && it.album?.name?.equals(value, true) == true }
    val canSave = !busy && !duplicate && FavoriteAlbum.validName(value) && value != original?.name
    val focus = remember { FocusRequester() }
    WaifuAlertDialog(onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(if (original == null) Res.string.album_new else Res.string.album_rename)) },
        text = {
            LaunchedEffect(Unit) { focus.requestFocus() }
            OutlinedTextField(name, { if (it.length <= FavoriteAlbum.MAX_NAME) name = it }, singleLine = true,
                modifier = Modifier.focusRequester(focus), enabled = !busy,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSave) onSave(value) }),
                label = { Text(stringResource(Res.string.album_name)) }, isError = duplicate || failed,
                supportingText = {
                    if (duplicate) Text(stringResource(Res.string.album_exists))
                    else if (failed) Text(stringResource(Res.string.album_error))
                })
        },
        confirmButton = {
            WaifuTextButton(onClick = { onSave(value) }, enabled = canSave) {
                Text(stringResource(if (original == null) Res.string.album_create else Res.string.gallery_save))
            }
        },
        dismissButton = { WaifuTextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(Res.string.close)) } })
}
