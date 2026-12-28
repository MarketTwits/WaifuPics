package com.markettwits.core_ui.components.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markettwits.theme.components.WaifuSpacing

/** Material's AlertDialog weights the body, which can collapse to zero height above an IME.
 * Scroll the unweighted contents together so long titles and actions remain reachable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaifuAlertDialog(
    onDismissRequest: () -> Unit,
    title: (@Composable () -> Unit)? = null,
    text: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = Modifier.imePadding()) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                if (title != null) {
                    ProvideTextStyle(MaterialTheme.typography.headlineSmall, title)
                    Spacer(Modifier.height(16.dp))
                }
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium, text)
                }
                Spacer(Modifier.height(24.dp))
                FlowRow(Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    dismissButton()
                    confirmButton()
                }
            }
        }
    }
}

@Composable
fun WaifuDialog(title: String, message: String, confirmLabel: String, dismissLabel: String,
    onConfirm: () -> Unit, onDismiss: () -> Unit, loading: Boolean = false) {
    WaifuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(WaifuSpacing.content)) {
                if (message.isNotBlank()) Text(message)
                if (loading) WaifuLoadingIndicator()
            }
        },
        confirmButton = { WaifuActionButton(confirmLabel, onConfirm, enabled = !loading) },
        dismissButton = { WaifuTextButton(onClick = onDismiss) { Text(dismissLabel) } }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WaifuLoadingIndicator(modifier: Modifier = Modifier) {
    val reduceMotion = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    if (reduceMotion) CircularProgressIndicator(modifier.size(40.dp))
    else LoadingIndicator(modifier.size(40.dp).semantics {
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    })
}
