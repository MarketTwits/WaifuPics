package com.markettwits.waifupics.gallery.items.components

import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.markettwits.core_ui.components.design.LocalWaifuSnackbar
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel
import com.markettwits.waifupics.gallery.items.viewmodel.GalleryViewModel.Notice
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.gallery.generated.resources.*

// Album writes may finish while the grid is off-screen. Observe once for the whole gallery session.
@Composable
internal fun GalleryNotices(viewModel: GalleryViewModel) {
    val shareSnackbar = LocalWaifuSnackbar.current
    val undo by viewModel.albumUndo.collectAsState()
    undo?.let { notice ->
        val change = notice.removal
        val message = if (notice.failed) stringResource(Res.string.album_undo_failed)
            else stringResource(Res.string.album_undo_removed, change.name, change.members.size)
        val label = stringResource(if (notice.failed) Res.string.gallery_retry else Res.string.gallery_undo)
        LaunchedEffect(notice.token, message, label) {
            val result = shareSnackbar.showSnackbar(message, label, isAlbumUndo = true)
            viewModel.finishAlbumUndo(notice, result == SnackbarResult.ActionPerformed)
        }
    }
    val messages = mapOf(
        Notice.AlbumFailed to stringResource(Res.string.album_error),
        Notice.SettingsFailed to stringResource(Res.string.gallery_settings_failed),
        Notice.ShareFailed to stringResource(Res.string.gallery_share_failed),
        Notice.SaveFailed to stringResource(Res.string.gallery_save_failed),
        Notice.Saved to stringResource(Res.string.gallery_saved),
        Notice.Cancelled to stringResource(Res.string.gallery_cancelled),
        Notice.TooLarge to stringResource(Res.string.gallery_too_large)
    )
    LaunchedEffect(viewModel, messages) {
        viewModel.notices.collect { event -> launch { shareSnackbar.showSnackbar(messages.getValue(event)) } }
    }
}
