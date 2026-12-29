package com.markettwits.waifupics.about

import androidx.compose.runtime.*
import com.markettwits.core_ui.components.guide.GuideState
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
fun rememberAppGuide(): GuideState {
    val store = ApplicationViewModel<WaifuPicsAppSettings>()
    val scope = rememberCoroutineScope()
    val guide = remember(store) {
        val writes = Mutex()
        GuideState { mask ->
            scope.launch {
                try {
                    writes.withLock { store.updateSettings { it.copy(guideMask = mask) } }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the guide usable in memory if persistence is unavailable.
                }
            }
        }
    }
    LaunchedEffect(guide) {
        try {
            guide.restore(store.settings().guideMask)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            guide.restore(-1)
        }
    }
    return guide
}
