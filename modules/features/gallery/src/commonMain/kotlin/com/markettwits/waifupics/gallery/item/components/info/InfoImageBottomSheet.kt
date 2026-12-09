package com.markettwits.waifupics.gallery.item.components.info

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.markettwits.core_ui.components.design.WaifuSheet
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.Res
import waifupics.modules.features.gallery.generated.resources.image_information

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InfoImageBottomSheet(
    onShare: () -> Unit, onSave: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier
) {
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    WaifuSheet(title = stringResource(Res.string.image_information), modifier = modifier,
        onDismissRequest = {
            onDismiss()
            pendingAction?.invoke()
        }) { dismissSheet ->
        InfoImageContent(
            onShare = {
                if (pendingAction == null) {
                    pendingAction = onShare
                    dismissSheet()
                }
            },
            onSave = {
                if (pendingAction == null) {
                    pendingAction = onSave
                    dismissSheet()
                }
            }
        )
    }
}
