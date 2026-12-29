package com.markettwits.waifupics.navigation.components

import com.markettwits.core_ui.components.guide.GuidePause
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import com.markettwits.core_ui.components.design.WaifuBackHandler
import androidx.compose.ui.unit.dp
import com.markettwits.waifupics.navigation.model.NavigationItem
import kotlinx.coroutines.launch


@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun NavigationScreen(
    modifier: Modifier = Modifier,
    isShowTopBar: Boolean,
    overlayTopBar: Boolean = false,
    contextualBarVisible: Boolean = false,
    selectedTitle: String = "Home",
    showNavigationRail: Boolean = false,
    onClickNavigationItem: (NavigationItem) -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    // The rail changes the available drawer width. Reusing an old drag offset can open
    // the drawer when a desktop window shrinks across the rail breakpoint in one frame.
    val drawerState = key(showNavigationRail) { rememberDrawerState(initialValue = DrawerValue.Closed) }
    val scope = rememberCoroutineScope()
    GuidePause(!showNavigationRail && (drawerState.isOpen || drawerState.isAnimationRunning))
    WaifuBackHandler(enabled = !showNavigationRail && drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    Row(modifier.fillMaxSize()) {
        if (showNavigationRail) {
            WaifuNavigationRail(selectedTitle, onClickNavigationItem)
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.weight(1f)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            topBar = {
                if (!contextualBarVisible) androidx.compose.animation.AnimatedVisibility(
                    isShowTopBar && !overlayTopBar && !showNavigationRail
                ) {
                    TopBarPanel(
                        isOpened = drawerState.isOpen,
                    ) {
                        scope.launch {
                            if (drawerState.isOpen) drawerState.close() else drawerState.open()
                        }
                    }
                }
            }) { paddingValues ->
            Box(Modifier.fillMaxSize()) {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = isShowTopBar && !showNavigationRail && !contextualBarVisible,
                    drawerContent = {
                        NavigationBody(
                            contentPadding = PaddingValues(
                                top = paddingValues.calculateTopPadding() + if (overlayTopBar) 56.dp else 0.dp
                            ),
                            selectedTitle = selectedTitle,
                            onClick = {
                                scope.launch {
                                    drawerState.close()
                                    onClickNavigationItem(it)
                                }
                            }
                        )
                    }
                ) {
                    content(paddingValues)
                }
                androidx.compose.animation.AnimatedVisibility(isShowTopBar && overlayTopBar && !showNavigationRail,
                    enter = fadeIn(tween(200)), exit = fadeOut(tween(140))) {
                    TopBarPanel(isOpened = drawerState.isOpen, overlay = true) {
                        if (isShowTopBar) {
                            scope.launch {
                                if (drawerState.isOpen) drawerState.close() else drawerState.open()
                            }
                        }
                    }
                }

            }
        }
    }
}
