package com.markettwits.waifupics.random.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.design.WaifuHint
import com.markettwits.core_ui.components.design.imageTagLabels
import com.markettwits.core_ui.components.design.waifuImageRatingLabel
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.model.ImageSourceUi
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

private val FieldGap = 16.dp
private val IconSize = 16.dp
private val IconGap = 5.dp
private val BadgePadding = 9.dp

internal data class CaptionLayout(val showSize: Boolean, val authorWidth: Dp, val showTags: Boolean)

/** Keep the rating and resolution intact. Only the artist name may be shortened. */
internal fun captionLayout(room: Dp, rating: Dp, size: Dp, author: Dp, tags: Dp): CaptionLayout {
    var free = room
    fun reserve(width: Dp): Boolean {
        val needed = width + if (free == room) 0.dp else FieldGap
        if (width <= 0.dp || needed > free) return false
        free -= needed
        return true
    }
    reserve(rating.coerceAtMost(room))
    val showSize = reserve(size)
    val available = free - if (free == room) 0.dp else FieldGap
    val name = minOf(author, 185.dp, available)
    val showName = name >= minOf(author, 96.dp) && reserve(name)
    return CaptionLayout(showSize, if (showName) name else 0.dp, reserve(tags))
}

@Composable
internal fun FeedCaption(data: ImageSourceUi, loaded: ImageState.Success, onDetails: () -> Unit) {
    val author = data.artistName?.trim()?.takeIf(String::isNotEmpty)
    val size = if (loaded.width > 0 && loaded.height > 0) "${loaded.width} × ${loaded.height}" else null
    val rating = data.ageRating.trim().takeIf(String::isNotEmpty)?.let { waifuImageRatingLabel(it) }
    val count = remember(data.tags) { imageTagLabels(data.tags).size }
    val tagLabel = if (count > 0) pluralStringResource(Res.plurals.feed_tag_count, count, count) else null
    if (author == null && size == null && rating == null && tagLabel == null) return
    val info = stringResource(Res.string.image_information)
    val style = MaterialTheme.typography.bodyMedium
    val badge = MaterialTheme.typography.labelMedium
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.widthIn(max = 680.dp).padding(horizontal = 8.dp)) {
        fun width(text: String, badgeText: Boolean = false) = with(density) {
            measurer.measure(text, if (badgeText) badge else style, maxLines = 1).size.width.toDp()
        }
        val icon = IconSize + IconGap
        val room = (maxWidth - 24.dp).coerceAtLeast(0.dp)
        val layout = captionLayout(room,
            rating = rating?.let { width(it, true) + BadgePadding * 2 } ?: 0.dp,
            size = size?.let { width(it) + icon } ?: 0.dp,
            author = author?.let { width(it) + icon } ?: 0.dp,
            tags = tagLabel?.let { width(it) + icon } ?: 0.dp)
        if (rating == null && !layout.showSize && layout.authorWidth == 0.dp && !layout.showTags)
            return@BoxWithConstraints
        WaifuHint(info) {
            Row(Modifier.clip(CircleShape).clickable(onClickLabel = info, role = Role.Button, onClick = onDetails)
                .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(FieldGap),
                verticalAlignment = Alignment.CenterVertically) {
                if (author != null && layout.authorWidth > 0.dp)
                    CaptionField(Icons.Outlined.PersonOutline, author, Modifier.widthIn(max = layout.authorWidth))
                if (size != null && layout.showSize) CaptionField(Icons.Outlined.AspectRatio, size)
                if (rating != null) Surface(shape = CircleShape, color = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer) {
                    Text(rating, Modifier.padding(horizontal = BadgePadding, vertical = 4.dp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, style = badge)
                }
                if (tagLabel != null && layout.showTags) CaptionField(Icons.Outlined.Tag, tagLabel)
            }
        }
    }
}

@Composable
private fun CaptionField(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(IconGap)) {
        Icon(icon, null, Modifier.size(IconSize), tint = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
