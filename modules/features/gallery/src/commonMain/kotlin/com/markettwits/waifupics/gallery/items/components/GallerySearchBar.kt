package com.markettwits.waifupics.gallery.items.components

import com.markettwits.core_ui.components.design.WaifuTextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuActionButton
import com.markettwits.core_ui.components.design.WaifuSectionLabel
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.items.model.*
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

@Composable
internal fun GallerySearchBar(
    query: GalleryQuery,
    count: Int,
    focusOnOpen: Boolean,
    onQuery: (GalleryQuery?) -> Unit,
    onFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    LaunchedEffect(Unit) { if (focusOnOpen) focus.requestFocus() }
    Column(modifier) {
        Row(Modifier.height(68.dp).padding(horizontal = WaifuSpacing.content), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = query.text,
                onValueChange = { onQuery(query.copy(text = it)) },
                modifier = Modifier.weight(1f).focusRequester(focus),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
                shape = MaterialTheme.shapes.extraLarge,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                placeholder = { Text(stringResource(Res.string.gallery_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    IconButton(onClick = { onQuery(null) }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(Res.string.gallery_close_search))
                    }
                },
                trailingIcon = if (query.text.isEmpty()) null else ({
                    IconButton(onClick = { onQuery(query.copy(text = "")) }) {
                        Icon(Icons.Outlined.Close, stringResource(Res.string.gallery_clear_text))
                    }
                })
            )
            Spacer(Modifier.width(WaifuSpacing.small))
            val filterLabel = stringResource(Res.string.gallery_filters)
            val active = stringResource(Res.string.gallery_filter_count, query.filterCount)
            val results = stringResource(Res.string.gallery_results, count)
            FilledTonalButton(
                onClick = { manager.clearFocus(); onFilter() },
                contentPadding = PaddingValues(horizontal = 12.dp),
                colors = if (query.hasFilters) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier.height(48.dp).semantics { contentDescription = "$filterLabel. $active. $results" }
            ) {
                Icon(Icons.Outlined.Tune, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text((if (query.hasFilters) query.filterCount else count).toString(), maxLines = 1)
            }
        }
        if (query.hasFilters) ActiveFilters(query, count, onQuery)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun GalleryFiltersSheet(
    query: GalleryQuery, onApply: (GalleryQuery) -> Unit, onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(query) }
    WaifuSheet(stringResource(Res.string.gallery_filters), onDismiss) { dismiss ->
        Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())
            .padding(WaifuSpacing.screen), verticalArrangement = Arrangement.spacedBy(WaifuSpacing.item)) {
            WaifuSectionLabel(stringResource(Res.string.saved_on))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                listOf(7, 30, 365).forEach { days ->
                    val selected = draft.recentDays == days
                    FilterChip(selected, { draft = draft.copy(recentDays = if (selected) null else days) },
                        label = { Text(stringResource(Res.string.gallery_days, days)) })
                }
            }
            WaifuSectionLabel(stringResource(Res.string.gallery_orientation))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                GalleryOrientation.entries.forEach { option ->
                    val selected = draft.orientation == option
                    FilterChip(selected, { draft = draft.copy(orientation = if (selected) null else option) },
                        label = { Text(stringResource(option.label())) })
                }
            }
            WaifuSectionLabel(stringResource(Res.string.gallery_long_edge))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                listOf(720, 1080, 1440, 2160).forEach { pixels ->
                    val selected = draft.minLongEdge == pixels
                    FilterChip(selected, { draft = draft.copy(minLongEdge = if (selected) 0 else pixels) },
                        label = { Text("$pixels+") })
                }
            }
            WaifuSectionLabel(stringResource(Res.string.gallery_palette))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WaifuSpacing.small)) {
                GalleryColor.entries.forEach { color ->
                    val selected = draft.color == color
                    val (label, swatch) = color.appearance()
                    FilterChip(selected, { draft = draft.copy(color = if (selected) null else color) },
                        leadingIcon = { Box(Modifier.size(16.dp).background(swatch, CircleShape)) },
                        label = { Text(stringResource(label)) })
                }
            }
            Text(stringResource(Res.string.gallery_search_guide), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            WaifuActionButton(stringResource(Res.string.gallery_apply), { onApply(draft); dismiss() },
                modifier = Modifier.fillMaxWidth())
            if (draft.hasFilters) WaifuTextButton(
                onClick = { draft = query.withoutFilters() }, modifier = Modifier.fillMaxWidth()
            ) {
                Text(stringResource(Res.string.gallery_reset_filters))
            }
        }
    }
}


private fun GalleryOrientation.label() = when (this) {
    GalleryOrientation.Portrait -> Res.string.gallery_portrait
    GalleryOrientation.Landscape -> Res.string.gallery_landscape
    GalleryOrientation.Square -> Res.string.gallery_square
}

private fun GalleryColor.appearance() = when (this) {
    GalleryColor.Red -> Res.string.gallery_red to Color(0xffe54c48)
    GalleryColor.Orange -> Res.string.gallery_orange to Color(0xffee8d32)
    GalleryColor.Yellow -> Res.string.gallery_yellow to Color(0xffe6bd25)
    GalleryColor.Green -> Res.string.gallery_green to Color(0xff49a469)
    GalleryColor.Cyan -> Res.string.gallery_cyan to Color(0xff2eafb9)
    GalleryColor.Blue -> Res.string.gallery_blue to Color(0xff4076dd)
    GalleryColor.Purple -> Res.string.gallery_purple to Color(0xff9754d2)
    GalleryColor.Pink -> Res.string.gallery_pink to Color(0xffdb569c)
    GalleryColor.Neutral -> Res.string.gallery_neutral to Color(0xff878787)
}

@Composable
private fun ActiveFilters(query: GalleryQuery, count: Int, onQuery: (GalleryQuery?) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count > 0) WaifuTextButton(onClick = { onQuery(query.withoutFilters()) }) {
            Text(stringResource(Res.string.gallery_reset_filters))
        }
        query.recentDays?.let { days ->
            FilterTag(stringResource(Res.string.gallery_days, days)) { onQuery(query.copy(recentDays = null)) }
        }
        query.orientation?.let {
            FilterTag(stringResource(it.label())) { onQuery(query.copy(orientation = null)) }
        }
        if (query.minLongEdge > 0) FilterTag("${query.minLongEdge}+") { onQuery(query.copy(minLongEdge = 0)) }
        query.color?.let {
            FilterTag(stringResource(it.appearance().first)) { onQuery(query.copy(color = null)) }
        }
    }
}

@Composable
private fun FilterTag(label: String, remove: () -> Unit) {
    InputChip(selected = true, onClick = remove, label = { Text(label) },
        trailingIcon = { Icon(Icons.Outlined.Close, null, Modifier.size(16.dp)) })
}
