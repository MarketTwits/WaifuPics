package com.markettwits.waifupics.navigation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import com.markettwits.waifupics.settings.params.ColorTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface NavigationViewModel {
    val themeWriteFailed: StateFlow<Boolean>
    fun setTheme(theme: ColorTheme)

    class Base(private val settings: WaifuPicsAppSettings) : NavigationViewModel, ViewModel() {
        private val failed = MutableStateFlow(false)
        override val themeWriteFailed = failed.asStateFlow()

        override fun setTheme(theme: ColorTheme) {
            viewModelScope.launch {
                failed.value = false
                try {
                    settings.updateSettings { it.copy(theme = theme) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    failed.value = true
                }
            }
        }
    }
}
