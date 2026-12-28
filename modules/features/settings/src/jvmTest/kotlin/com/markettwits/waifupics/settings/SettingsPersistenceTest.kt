package com.markettwits.waifupics.settings

import com.markettwits.waifupics.cache.kstore.storeOfWrapper
import com.markettwits.waifupics.settings.params.ColorTheme
import kotlinx.coroutines.*
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsPersistenceTest {
    @Test fun explicitGridIsDistinctFromPlatformDefaultAfterRestart() = runBlocking {
        val root = Files.createTempDirectory("wp-grid").toFile()
        try {
            fun open() = WaifuPicsAppSettingsBase(storeOfWrapper(root.path, "nekoSettings"))
            assertEquals(null, open().settings().galleryKeepAspectRatio)
            for (choice in listOf(false, true, false)) {
                open().updateSettings { it.copy(galleryKeepAspectRatio = choice) }
                assertEquals(choice, open().settings().galleryKeepAspectRatio)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun concurrentThemeLayoutAndCacheEditsSurviveRestart() = runBlocking {
        val root = Files.createTempDirectory("wp-settings").toFile()
        try {
            fun open() = WaifuPicsAppSettingsBase(storeOfWrapper(root.path, "nekoSettings"))
            val settings = open()
            assertEquals(ColorTheme.System, settings.settings().theme)
            coroutineScope {
                launch(Dispatchers.Default) { settings.updateSettings { it.copy(theme = ColorTheme.DarkTheme) } }
                launch(Dispatchers.Default) { settings.updateSettings { it.copy(galleryColumns = 5, galleryGroupByMonth = true) } }
                launch(Dispatchers.Default) { settings.updateSettings { it.copy(originalCacheMiB = 8) } }
            }
            val dark = ApplicationSettings(ColorTheme.DarkTheme, galleryColumns = 5,
                galleryGroupByMonth = true, originalCacheMiB = 8)
            assertEquals(dark, open().settings())
            settings.updateSettings { it.copy(theme = ColorTheme.System) }
            assertEquals(dark.copy(theme = ColorTheme.System), open().settings())
        } finally {
            root.deleteRecursively()
        }
    }
}
