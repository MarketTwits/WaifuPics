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
    onShare: () -> Unit, onSave: () -> Unit, onAlbums: () -> Unit,
    multiple: Boolean, onCopy: () -> Unit, onCompare: () -> Unit, onPlay: (Int) -> Unit,
    onOpenAlbum: (String) -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier
) {
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    WaifuSheet(title = stringResource(Res.string.image_information), modifier = modifier,
        onDismissRequest = {
            onDismiss()
            pendingAction?.invoke()
        }) { dismissSheet ->
        fun afterClose(action: () -> Unit) {
            if (pendingAction != null) return
            pendingAction = action
            dismissSheet()
        }
        InfoImageContent(
            multiple = multiple,
            onCopy = { afterClose(onCopy) },
            onCompare = { afterClose(onCompare) },
            onPlay = { seconds -> afterClose { onPlay(seconds) } },
            onShare = { afterClose(onShare) },
            onSave = { afterClose(onSave) },
            onAlbums = { afterClose(onAlbums) },
            onOpenAlbum = { key -> afterClose { onOpenAlbum(key) } }
        )
    }
}
