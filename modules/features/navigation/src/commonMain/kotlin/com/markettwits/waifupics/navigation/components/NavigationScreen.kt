package com.markettwits.waifupics.navigation.components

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.LocalWaifuDarkTheme
import com.markettwits.theme.components.LocalThemeReveal
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.navigation.model.NavigationItem
import com.markettwits.waifupics.navigation.viewmodel.NavigationViewModel
import kotlinx.coroutines.launch


@Composable
@OptIn(ExperimentalComposeUiApi::class)
fun NavigationScreen(
    modifier: Modifier = Modifier,
    isShowTopBar: Boolean,
    overlayTopBar: Boolean = false,
    selectedTitle: String = "Home",
    showNavigationRail: Boolean = false,
    onClickNavigationItem: (NavigationItem) -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    val viewModel: NavigationViewModel = ApplicationViewModel<NavigationViewModel.Base>()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val isDarkTheme = LocalWaifuDarkTheme.current
    val themeReveal = LocalThemeReveal.current
    val scope = rememberCoroutineScope()
    val changeTheme: (Offset?) -> Unit = { center ->
        val change = { viewModel.onClickChangeTheme(isDarkTheme) }
        if (themeReveal != null) themeReveal.changeTheme(center, change) else change()
    }
    LaunchedEffect(showNavigationRail) {
        if (showNavigationRail) drawerState.close()
    }
    BackHandler(enabled = !showNavigationRail && drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    Row(modifier.fillMaxSize()) {
        if (showNavigationRail) {
            WaifuNavigationRail(selectedTitle, isDarkTheme, themeReveal?.isAnimating != true,
                onClickNavigationItem, changeTheme)
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.weight(1f)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            topBar = {
                androidx.compose.animation.AnimatedVisibility(isShowTopBar && !overlayTopBar && !showNavigationRail) {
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
                    gesturesEnabled = isShowTopBar && !showNavigationRail,
                    drawerContent = {
                        NavigationBody(
                            contentPadding = PaddingValues(
                                top = paddingValues.calculateTopPadding() + if (overlayTopBar) 56.dp else 0.dp
                            ),
                            isDarkTheme = isDarkTheme,
                            selectedTitle = selectedTitle,
                            onClick = {
                                scope.launch {
                                    drawerState.close()
                                    onClickNavigationItem(it)
                                }
                            },
                            themeSwitchEnabled = themeReveal?.isAnimating != true,
                            onClickChangeTheme = changeTheme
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
