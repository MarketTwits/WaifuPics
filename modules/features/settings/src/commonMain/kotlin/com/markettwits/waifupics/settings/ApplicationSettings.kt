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
    val originalCacheMiB: Int = 16,
    val lastSafePhoto: LastSafePhoto? = null,
    val updates: UpdatePreferences = UpdatePreferences(),
    // Existing installations have no key. Only an empty store starts a new tour.
    val guideMask: Int = -1
) {

    companion object{
        val defaultApplicationSettings = ApplicationSettings(ColorTheme.System, guideMask = 0)
    }
}

@Serializable
data class LastSafePhoto(
    val id: Int,
    val url: String,
    val palette: List<List<Int>>,
    val source: String,
    val artist: String?,
    val tags: List<String>
)

@Serializable
data class UpdatePreferences(
    val checkedAt: Long = 0,
    val failedAt: Long = 0,
    val manifest: String? = null,
    val skipped: Int = 0,
    val remindAt: Long = 0,
    val wifi: Boolean = false,
    val installed: Int = 0,
)
