package com.markettwits.waifupics.settings

import kotlinx.coroutines.flow.Flow

interface WaifuPicsAppSettings {

    suspend fun settings() : ApplicationSettings

    suspend fun updateSettings(transform: (ApplicationSettings) -> ApplicationSettings)

    suspend fun observeSettings() : Flow<ApplicationSettings>

}