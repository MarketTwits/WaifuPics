package com.markettwits.waifupics.random.components.bottom_info

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import com.markettwits.core_ui.components.image.originalDimensions
import com.markettwits.core_ui.components.design.WaifuInfoField
import com.markettwits.core_ui.components.design.WaifuImageMetadataSections
import com.markettwits.core_ui.components.design.WaifuSheet
import com.markettwits.theme.components.WaifuSpacing
import com.markettwits.waifupics.random.components.image_state.ImageState
import com.markettwits.waifupics.random.model.RandomImageState
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun ImageInformationSheet(image: RandomImageState.Success, loadedImage: ImageState.Success?, onDismiss: () -> Unit) {
    WaifuSheet(title = stringResource(Res.string.image_information), onDismissRequest = onDismiss) {
        ImageInformationContent(image, loadedImage, Modifier.weight(1f, fill = false))
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ImageInformationContent(image: RandomImageState.Success, loadedImage: ImageState.Success?, modifier: Modifier) {
    val clipboard = LocalClipboard.current
    val dimensions = loadedImage?.takeIf { it.width > 0 && it.height > 0 }?.let { "${it.width} × ${it.height}" }
        ?: originalDimensions(image.imageUrl)?.let { "${it.width} × ${it.height}" }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(WaifuSpacing.section)) {
        WaifuInfoField(stringResource(Res.string.image_size),
            dimensions ?: stringResource(Res.string.image_size_pending),
            Modifier.padding(horizontal = WaifuSpacing.screen))
        WaifuImageMetadataSections(image.id, image.imageData.artistName, image.imageData.ageRating,
            image.imageData.sourceUrl, image.imageData.tags, image.colorPalette,
            onCopy = { text ->
                clipboard.setClipEntry(plainTextClipEntry(text))
            })
    }
}
