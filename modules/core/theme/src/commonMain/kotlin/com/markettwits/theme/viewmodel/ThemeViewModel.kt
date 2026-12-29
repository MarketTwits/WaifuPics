package com.markettwits.theme.viewmodel

import androidx.lifecycle.ViewModel
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import com.markettwits.waifupics.settings.params.ColorTheme
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

interface ThemeViewModel {

    fun theme(): StateFlow<ColorTheme>

    class Base(
        private val settings: WaifuPicsAppSettings
    ) : ThemeViewModel, ViewModel() {

        private val theme = MutableStateFlow<ColorTheme>(ColorTheme.Empty)

        init {
            viewModelScope.launch {
                settings.observeSettings().catch { theme.value = ColorTheme.System }.collect {
                    theme.value = it.theme
                }
            }
        }

        override fun theme(): StateFlow<ColorTheme> = theme

    }
}