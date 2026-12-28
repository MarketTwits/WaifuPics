package com.markettwits.waifupics

import android.os.Bundle
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.markettwits.core_ui.components.design.LocalFullScreenDialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.markettwits.core_ui.provider.SetContentLocal
import com.markettwits.waifupics.root.core.MainScreen


class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        FileKit.init(this)
        setContent {
            var darkTheme by remember { mutableStateOf(false) }
            var imageViewer by remember { mutableStateOf(false) }
            LaunchedEffect(darkTheme, imageViewer) {
                enableEdgeToEdgeWithSafeArea(darkTheme, imageViewer)
            }
            SetContentLocal(isDarkTheme = { darkTheme = it }) {
                CompositionLocalProvider(LocalFullScreenDialog provides { dismiss, content ->
                    FullScreenDialog(darkTheme, dismiss, content)
                }) {
                    MainScreen(
                        modifier = Modifier.semantics { testTagsAsResourceId = true },
                        onImageViewerChanged = { imageViewer = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun FullScreenDialog(darkTheme: Boolean, dismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            bars.isAppearanceLightStatusBars = !darkTheme
            bars.isAppearanceLightNavigationBars = !darkTheme
        }
        content()
    }
}
