package com.markettwits.waifupics.root.core

import com.markettwits.core_ui.components.guide.*
import com.markettwits.waifupics.gallery.items.components.GallerySession
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import com.markettwits.waifupics.gallery.common.LocalStaticImages
import androidx.compose.animation.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.window.core.layout.WindowSizeClass
import com.markettwits.core_ui.components.design.LocalDesktopShortcuts
import com.markettwits.core_ui.components.image.LocalArtworkUpscaling
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.gallery.common.GalleryUndoFeedback
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import com.markettwits.core_ui.components.design.WaifuSnackbarState
import com.markettwits.core_ui.components.design.WaifuSnackbarHost
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.markettwits.waifupics.about.AboutScreen
import com.markettwits.waifupics.about.UpdateDialogs
import com.markettwits.waifupics.about.rememberUpdates
import com.markettwits.waifupics.about.rememberAppGuide
import com.markettwits.waifupics.navigation.components.LocalUpdateAvailable
import com.markettwits.waifupics.gallery.item.components.ImageScreenFull
import com.markettwits.waifupics.gallery.items.components.GalleryScreen
import com.markettwits.waifupics.gallery.items.components.isGallerySelecting
import com.markettwits.waifupics.gallery.items.components.GalleryPosition
import com.markettwits.waifupics.navigation.components.TopBarPanel
import com.markettwits.waifupics.gallery.items.components.animations.GalleryImageTransition
import com.markettwits.waifupics.navigation.components.NavigationScreen
import com.markettwits.waifupics.navigation.model.NavigationItem
import com.markettwits.waifupics.random.components.RandomImageScreen


@Composable
@OptIn(ExperimentalSharedTransitionApi::class)
fun MainScreen(
    modifier: Modifier = Modifier,
    limitArtworkToSource: Boolean = false,
    startInGallery: Boolean = false,
    startInAbout: Boolean = false,
    onWebRestart: (String) -> Unit = {},
    onImageViewerChanged: (Boolean) -> Unit = {},
) {

    val windowSize = currentWindowAdaptiveInfoV2().windowSizeClass
    val regularHeight = windowSize.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    val showNavigationRail = regularHeight &&
        windowSize.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
    val desktop = LocalDesktopShortcuts.current
    val wideFeed = regularHeight &&
        windowSize.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    var galleryPosition by remember { mutableStateOf(GalleryPosition()) }
    var galleryReturnId by rememberSaveable { mutableStateOf<Int?>(null) }
    var galleryOverlayHeight by remember { mutableStateOf(0.dp) }
    var viewerOverlayHeight by remember { mutableStateOf(0.dp) }
    var homeViewerActive by remember { mutableStateOf(false) }
    val homeViewerShown = homeViewerActive && navBackStackEntry?.destination?.route.let {
        it == null || it == Screen.Main.route()
    }

    val selecting = navBackStackEntry?.destination?.route == Screen.Gallery.route() &&
        isGallerySelecting()
    val imageViewer = navBackStackEntry?.destination?.route == Screen.GalleryItem.route()
    var revealingAlbum by remember { mutableStateOf(false) }
    val viewerSystemBars = imageViewer && !revealingAlbum
    LaunchedEffect(viewerSystemBars) { onImageViewerChanged(viewerSystemBars) }

    val updates = rememberUpdates()
    val guide = rememberAppGuide()
    val guidePage = when (navBackStackEntry?.destination?.route) {
        Screen.Main.route() -> GuidePage.Home
        Screen.Gallery.route() -> GuidePage.Favorites
        Screen.GalleryItem.route() -> GuidePage.Viewer
        else -> null
    }
    UpdateDialogs(updates, allowPrompt = !guide.showing && !selecting && !imageViewer && !homeViewerShown) {
        onWebRestart(when (navBackStackEntry?.destination?.route) {
            Screen.About.route() -> "about"
            Screen.Gallery.route() -> "gallery"
            else -> "home"
        })
    }
    val reducedMotion = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    CompositionLocalProvider(LocalUpdateAvailable provides updates.badge,
        LocalStaticImages provides reducedMotion,
        LocalWaifuSnackbar provides remember { WaifuSnackbarState() },
        LocalArtworkUpscaling provides (!limitArtworkToSource && !showNavigationRail)) {
        GallerySession(active = imageViewer || navBackStackEntry?.destination?.route == Screen.Gallery.route()) {
            if (navController.currentDestination?.route == Screen.GalleryItem.route()) navController.popBackStack()
        }
        GuideHost(guide, guidePage, updates.showingPrompt || selecting || homeViewerShown || revealingAlbum,
            reducedMotion, keyboardFeed = desktop || (limitArtworkToSource && wideFeed)) {
            NavigationScreen(
                showNavigationRail = showNavigationRail && !homeViewerShown && !(desktop && imageViewer),
                selectedTitle = when (navBackStackEntry?.destination?.route) {
                    Screen.About.route() -> "About"
                    Screen.Gallery.route(), Screen.GalleryItem.route() -> "Favorites"
                    else -> "Home"
                },
                contextualBarVisible = selecting,
                isShowTopBar = navBackStackEntry?.destination?.route != Screen.GalleryItem.route() && !homeViewerShown,
                overlayTopBar = navBackStackEntry?.destination?.route.let { it == null || it == Screen.Main.route() },
                onClickNavigationItem = {
                    if (it is NavigationItem.About) updates.showIfAvailable()
                    galleryReturnId = null
                    val destination = it.mapToScreen().route()
                    if (destination != navBackStackEntry?.destination?.route) {
                        navController.navigate(destination) { launchSingleTop = true }
                    }
                }, content = { paddingValues ->
                    // The outgoing grid must not move when the viewer hides the navigation toolbar.
                    val galleryPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                        if (showNavigationRail) 12.dp else 56.dp)
                    val overlayHeight = when (navBackStackEntry?.destination?.route) {
                        Screen.GalleryItem.route() -> viewerOverlayHeight
                        Screen.Gallery.route() -> galleryOverlayHeight
                        else -> 0.dp
                    }
                    val snackbarBottom by animateDpAsState(maxOf(overlayHeight,
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) + WaifuSpacing.content,
                        tween(180), label = "Undo panel bottom inset")
                    Box(Modifier.fillMaxSize()) {
                        SharedTransitionLayout {
                            val sharedScope = this
                            NavHost(
                                navController = navController,
                                startDestination = when {
                                    startInAbout -> Screen.About.route()
                                    startInGallery -> Screen.Gallery.route()
                                    else -> Screen.Main.route()
                                },
                                modifier = modifier
                            ) {
                                composable(Screen.Main.route(), exitTransition = {
                                    if (targetState.destination.route == Screen.Gallery.route()) ExitTransition.None else null
                                }) {
                                    RandomImageScreen(paddingValues = paddingValues, wideFeed = wideFeed,
                                        hasNavigationRail = showNavigationRail,
                                        onViewerVisibilityChanged = { homeViewerActive = it })
                                }
                                composable(Screen.About.route(), exitTransition = {
                                    if (targetState.destination.route == Screen.Gallery.route()) ExitTransition.None else null
                                }) {
                                    AboutScreen(paddingValues, updates) {
                                        guide.replay()
                                        navController.navigate(Screen.Main.route()) {
                                            popUpTo(Screen.Main.route()) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    }
                                }
                                composable(Screen.Gallery.route(),
                                    enterTransition = { EnterTransition.None }, exitTransition = { fadeOut(tween(220)) },
                                    popEnterTransition = {
                                        if (initialState.destination.route == Screen.GalleryItem.route()) fadeIn(tween(220))
                                        else EnterTransition.None
                                    }) { entry ->
                                    GalleryScreen(
                                        isCurrentDestination = { navController.currentBackStackEntry === entry },
                                        wide = showNavigationRail,
                                        onClickGoDetail = {
                                            galleryPosition = it
                                            galleryReturnId = null
                                            navController.navigate(Screen.GalleryItem.route()) { launchSingleTop = true }
                                        }, paddingValues = galleryPadding,
                                        imageTransition = GalleryImageTransition(sharedScope, this),
                                        returnToImageId = galleryReturnId,
                                        onBottomOverlayHeightChanged = { galleryOverlayHeight = it }
                                    )
                                }
                                composable(Screen.GalleryItem.route(),
                                    enterTransition = { fadeIn(tween(240)) }, exitTransition = { fadeOut(tween(240)) },
                                    popExitTransition = { fadeOut(tween(240)) }) { entry ->
                                    ImageScreenFull(isCurrentDestination = { navController.currentBackStackEntry === entry },
                                        imageTransition = GalleryImageTransition(sharedScope, this),
                                        previousScreen = {
                                            DisposableEffect(Unit) {
                                                revealingAlbum = true
                                                onDispose { revealingAlbum = false }
                                            }
                                            GalleryScreen(onClickGoDetail = {}, paddingValues = galleryPadding,
                                                previewPosition = galleryPosition, returnToImageId = galleryReturnId)
                                            if (!showNavigationRail) TopBarPanel(isOpened = false) {}
                                        },
                                        onBottomOverlayHeightChanged = { viewerOverlayHeight = it },
                                        onCurrentImageChanged = { galleryReturnId = it }) {
                                        // Back and an asynchronous empty-album notification can race.
                                        if (navController.currentBackStackEntry === entry) navController.popBackStack()
                                    }
                                }
                            }
                        }
                        GalleryUndoFeedback()
                        val atTop = navBackStackEntry?.destination?.route == Screen.Main.route()
                        val placement = if (atTop) Modifier.align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = if (showNavigationRail && !homeViewerShown) 12.dp else 68.dp)
                        else Modifier.align(Alignment.BottomCenter).padding(bottom = snackbarBottom)
                            .consumeWindowInsets(PaddingValues(bottom = snackbarBottom)).imePadding()
                        WaifuSnackbarHost(placement
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = WaifuSpacing.content))
                    }
                })
        }
    }
}

private fun NavigationItem.mapToScreen(): Screen =
    when (this) {
        is NavigationItem.About -> Screen.About
        is NavigationItem.Favorite -> Screen.Gallery
        is NavigationItem.Home -> Screen.Main
    }
