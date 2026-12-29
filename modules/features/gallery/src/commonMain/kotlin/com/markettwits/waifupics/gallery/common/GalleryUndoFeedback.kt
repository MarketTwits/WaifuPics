package com.markettwits.waifupics.gallery.common

import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import waifupics.modules.features.gallery.generated.resources.*

/** Lives outside navigation so deleting the last photo still offers undo on the grid. */
@Composable
fun GalleryUndoFeedback() {
    val deletion = koinInject<GalleryDeletion>()
    val notice by deletion.notice.collectAsState()
    val value = notice ?: return
    val host = LocalWaifuSnackbar.current
    val message = stringResource(when (value.error) {
        GalleryDeletionError.Delete -> Res.string.gallery_delete_failed
        GalleryDeletionError.Restore -> Res.string.gallery_restore_failed
        null -> if (value.count == 1) Res.string.gallery_deleted else Res.string.gallery_deleted_count
    }, value.count)
    val undo = stringResource(Res.string.gallery_undo)
    LaunchedEffect(value.token, message, undo) {
        when (host.showSnackbar(message, undo.takeIf { value.count > 0 }, isDeletion = true)) {
            SnackbarResult.ActionPerformed -> deletion.undo(value.token)
            SnackbarResult.Dismissed -> deletion.dismiss(value.token)
        }
    }
}
