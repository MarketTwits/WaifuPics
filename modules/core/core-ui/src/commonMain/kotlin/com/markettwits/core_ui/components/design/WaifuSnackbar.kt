package com.markettwits.core_ui.components.design

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.core.core_ui.generated.resources.Res
import waifupics.modules.core.core_ui.generated.resources.close

val LocalWaifuSnackbar = staticCompositionLocalOf<WaifuSnackbarState> { error("Missing snackbar host") }

/** Only the latest ordinary notice is relevant. Deletion keeps its own uninterrupted undo window. */
@Stable
class WaifuSnackbarState {
    internal class Notice(val message: String, val action: String?) {
        val result = CompletableDeferred<SnackbarResult>()
    }

    private var ordinary by mutableStateOf<Notice?>(null)
    private var deletion by mutableStateOf<Notice?>(null)
    private var album by mutableStateOf<Notice?>(null)
    internal val current get() = deletion ?: album ?: ordinary

    suspend fun showSnackbar(message: String, actionLabel: String? = null, isDeletion: Boolean = false,
        isAlbumUndo: Boolean = false): SnackbarResult {
        if (!isDeletion && !isAlbumUndo && actionLabel == null &&
            ordinary?.message == message && ordinary?.action == null && ordinary?.result?.isActive == true
        ) return SnackbarResult.Dismissed
        val notice = Notice(message, actionLabel)
        if (isDeletion) {
            deletion?.result?.complete(SnackbarResult.Dismissed)
            deletion = notice
        } else if (isAlbumUndo) {
            album?.result?.complete(SnackbarResult.Dismissed)
            album = notice
        } else {
            ordinary?.result?.complete(SnackbarResult.Dismissed)
            ordinary = notice
        }
        try {
            return notice.result.await()
        } finally {
            if (album === notice) album = null
            if (ordinary === notice) ordinary = null
            if (deletion === notice) deletion = null
        }
    }
}

@Composable
fun WaifuSnackbarHost(modifier: Modifier = Modifier) {
    val notice = LocalWaifuSnackbar.current.current
    val host = remember { SnackbarHostState() }
    LaunchedEffect(notice) {
        if (notice != null) {
            val result = host.showSnackbar(notice.message, notice.action, withDismissAction = true,
                duration = if (notice.action == null) SnackbarDuration.Short else SnackbarDuration.Long)
            notice.result.complete(result)
        }
    }
    SnackbarHost(host, modifier.widthIn(max = 520.dp).fillMaxWidth()) { data ->
        key(data) {
            val swipe = rememberSwipeToDismissBoxState(positionalThreshold = { it * 0.32f })
            LaunchedEffect(swipe.currentValue) {
                if (swipe.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
            }
            SwipeToDismissBox(state = swipe, backgroundContent = {}) {
                val colors = MaterialTheme.colorScheme
                Surface(shape = MaterialTheme.shapes.large, color = colors.inverseSurface,
                    contentColor = colors.inverseOnSurface, shadowElevation = 4.dp) {
                    BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp)) {
                        val stacked = data.visuals.actionLabel != null && maxWidth < 300.dp * LocalDensity.current.fontScale
                        val controls: @Composable RowScope.() -> Unit = {
                            data.visuals.actionLabel?.let { label ->
                                TextButton(onClick = data::performAction) {
                                    Text(label, color = colors.inversePrimary)
                                }
                            }
                            IconButton(onClick = data::dismiss) {
                                Icon(Icons.Outlined.Close, stringResource(Res.string.close), Modifier.size(20.dp))
                            }
                        }
                        if (stacked) {
                            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Text(data.visuals.message, Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyMedium)
                                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, content = controls)
                            }
                        } else Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                            Text(data.visuals.message, Modifier.weight(1f).padding(vertical = 12.dp),
                                style = MaterialTheme.typography.bodyMedium)
                            controls()
                        }
                    }
                }
            }
        }
    }
}
