package com.markettwits.waifupics.gallery.items.components.allert_dialog

import com.markettwits.core_ui.components.design.WaifuTextButton
import com.markettwits.core_ui.components.design.WaifuAlertDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

internal interface HiddenAccess {
    val enabled: Boolean
    val available: Boolean
    suspend fun authenticate(reason: String): Boolean
    fun setRequired(required: Boolean)
}

@Composable
internal expect fun rememberHiddenAccess(): HiddenAccess?

@Composable
internal fun ProtectedAlertDialog(count: Int, onSubmit: () -> Unit, onDismiss: () -> Unit) {
    val access = rememberHiddenAccess()
    var lock by remember { mutableStateOf(access?.enabled == true) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val reason = stringResource(Res.string.gallery_unlock)
    WaifuAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.gallery_hidden, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.gallery_hidden_warning))
                if (access != null && (access.available || access.enabled)) {
                    Row(Modifier.fillMaxWidth().toggleable(lock, enabled = !busy, role = Role.Checkbox,
                        onValueChange = { lock = it }), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(lock, null)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(Res.string.gallery_device_lock))
                    }
                }
                if (failed) Text(stringResource(Res.string.gallery_auth_failed), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            WaifuTextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        if (access != null && (access.enabled || lock)) {
                            if (!access.authenticate(reason)) {
                                failed = true
                                return@launch
                            }
                            if (access.enabled != lock) access.setRequired(lock)
                        }
                        onSubmit()
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed = true
                    } finally {
                        busy = false
                    }
                }
            }) { Text(stringResource(Res.string.gallery_show)) }
        },
        dismissButton = { WaifuTextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } }
    )
}
