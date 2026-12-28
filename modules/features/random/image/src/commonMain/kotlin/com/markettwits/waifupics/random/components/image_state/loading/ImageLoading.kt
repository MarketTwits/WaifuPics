package com.markettwits.waifupics.random.components.image_state.loading

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import com.markettwits.core_ui.components.design.WaifuLoadingIndicator
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.stringResource
import waifupics.modules.features.random.image.generated.resources.Res
import waifupics.modules.features.random.image.generated.resources.loading_image

@Composable
internal fun ImageLoading(modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(200); visible = true }
    val label = stringResource(Res.string.loading_image)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (visible) WaifuLoadingIndicator(Modifier.semantics { contentDescription = label })
    }
}
