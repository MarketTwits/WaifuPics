package com.markettwits.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import android.os.Build
import org.jetbrains.compose.resources.Font
import waifupics.modules.core.theme.generated.resources.Res
import waifupics.modules.core.theme.generated.resources.rubik_regular

// API 24 and 25 cannot select a weight axis. Allow Compose to synthesize bold.
@Composable
internal actual fun legacyRubik(): FontFamily? =
    if (Build.VERSION.SDK_INT < 26) FontFamily(Font(Res.font.rubik_regular)) else null
