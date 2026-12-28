package com.markettwits.waifupics.settings

import com.markettwits.waifupics.settings.params.ColorTheme
import kotlinx.serialization.Serializable


@Serializable
data class ApplicationSettings(
    val theme: ColorTheme,
    val galleryColumns: Int = 0,
    val galleryGroupByMonth: Boolean = false,
    // Missing in older settings. An explicit grid preference must survive a restart.
    val galleryKeepAspectRatio: Boolean? = null,
    val originalCacheMiB: Int = 16
) {

    companion object{
        val defaultApplicationSettings = ApplicationSettings(ColorTheme.System)
    }
}
