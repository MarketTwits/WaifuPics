package com.markettwits.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.jetbrains.compose.resources.Font
import waifupics.modules.core.theme.generated.resources.Res
import waifupics.modules.core.theme.generated.resources.rubik

@Composable
internal expect fun legacyRubik(): FontFamily?

// Compose derives the variable font's wght axis from the requested FontWeight.
@Immutable
object FontRubik {
    @Composable
    fun family() = legacyRubik() ?: FontFamily(
        Font(Res.font.rubik, FontWeight.Light),
        Font(Res.font.rubik, FontWeight.Normal),
        Font(Res.font.rubik, FontWeight.Medium),
        Font(Res.font.rubik, FontWeight.SemiBold),
        Font(Res.font.rubik, FontWeight.Bold),
        Font(Res.font.rubik, FontWeight.ExtraBold)
    )

    @Composable
    fun medium() = legacyRubik() ?: FontFamily(Font(Res.font.rubik, FontWeight.Medium))

    @Composable
    fun regular() = legacyRubik() ?: FontFamily(Font(Res.font.rubik))
}
