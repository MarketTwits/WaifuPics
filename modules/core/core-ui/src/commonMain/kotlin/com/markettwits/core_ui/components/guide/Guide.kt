package com.markettwits.core_ui.components.guide

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import com.markettwits.core_ui.components.image.fitArtworkSize
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

enum class GuidePage { Home, Favorites, Viewer }

// Bits are part of the persisted format. Keep them stable when reordering tips.
enum class Tip(val page: GuidePage, val bit: Int) {
    Browse(GuidePage.Home, 1),
    Save(GuidePage.Home, 2),
    Inspect(GuidePage.Home, 4),
    Select(GuidePage.Favorites, 8),
    Albums(GuidePage.Favorites, 16),
    Search(GuidePage.Favorites, 32),
    Zoom(GuidePage.Viewer, 64),
    Close(GuidePage.Viewer, 128),
    Info(GuidePage.Viewer, 256);

    internal val anchor get() = when (this) {
        Inspect -> Browse
        Close -> Zoom
        else -> this
    }
}

@Stable
class GuideState(private val persist: (Int) -> Unit) {
    private var mask by mutableStateOf<Int?>(null)
    internal var visiblePage by mutableStateOf<GuidePage?>(null)
    val showing get() = visiblePage != null
    internal var pauses by mutableIntStateOf(0)
    internal val bounds = mutableStateMapOf<Tip, GuideAnchor>()

    fun restore(saved: Int) {
        if (mask == null) mask = saved
    }

    private fun save(value: Int) {
        if (value == mask) return
        mask = value
        persist(value)
    }

    fun replay() = save(0)
    fun skip() = save(-1)
    fun learned(tip: Tip) {
        val seen = mask ?: return
        save(seen or tip.bit)
    }

    // Already practiced actions count, even if they came later in the suggested order.
    internal fun step(tip: Tip): Int {
        val seen = mask ?: return 1
        return 1 + Tip.entries.count { it.page == tip.page && seen and it.bit != 0 }
    }

    internal fun next(page: GuidePage?): Tip? {
        val seen = mask ?: return null
        return Tip.entries.firstOrNull { it.page == page && seen and it.bit == 0 }
    }
}

val LocalGuide = compositionLocalOf<GuideState?> { null }

@Composable
fun GuidePause(paused: Boolean) {
    val guide = LocalGuide.current ?: return
    if (paused) DisposableEffect(guide) {
        guide.pauses++
        onDispose { guide.pauses-- }
    }
}

internal data class GuideAnchor(val owner: Any, val rect: Rect)

internal fun fittedBounds(viewport: Rect, pixels: Size, upscale: Boolean): Rect {
    val size = fitArtworkSize(pixels, viewport.size, upscale)
    return Rect(viewport.center - size.center, size)
}

@Composable
fun Modifier.guideTarget(
    tip: Tip, enabled: Boolean = true, pixels: Size? = null, upscale: Boolean = true
): Modifier {
    if (!enabled) return this
    val guide = LocalGuide.current ?: return this
    // A sticky header and its original can briefly coexist. Only remove our own bounds.
    val owner = remember(guide, tip) { Any() }
    fun detach() {
        if (guide.bounds[tip]?.owner === owner) guide.bounds.remove(tip)
    }
    DisposableEffect(guide, tip) { onDispose { detach() } }
    return onGloballyPositioned {
        val viewport = it.boundsInRoot()
        val rect = if (pixels == null || viewport.isEmpty) viewport else fittedBounds(viewport, pixels, upscale)
        if (rect.isEmpty) detach() else guide.bounds[tip] = GuideAnchor(owner, rect)
    }
}
