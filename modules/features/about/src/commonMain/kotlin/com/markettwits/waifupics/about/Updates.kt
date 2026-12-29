package com.markettwits.waifupics.about

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.markettwits.core_ui.provider.ApplicationViewModel
import com.markettwits.waifupics.settings.UpdatePreferences
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import kotlinx.coroutines.*
import kotlin.time.Clock

internal enum class Phase { Loading, Idle, Checking, Current, CheckFailed, Downloading, Failed, Ready, Opening, Permission, OpenFailed }

private fun now() = Clock.System.now().toEpochMilliseconds()

internal fun UpdatePreferences.due(time: Long) = when {
    failedAt > 0 -> time < failedAt || time - failedAt >= 15 * 60_000
    else -> checkedAt <= 0 || time < checkedAt || time - checkedAt >= DAY
}

internal fun UpdatePreferences.record(raw: String, release: Release, time: Long): UpdatePreferences {
    val previous = manifest?.let { runCatching { parseRelease(it) }.getOrNull() }
    return copy(checkedAt = time, failedAt = 0, manifest = raw,
        remindAt = if (previous?.versionCode == release.versionCode) remindAt else 0)
}

@Stable
class Updates internal constructor(
    internal val channel: Channel,
    private val store: WaifuPicsAppSettings,
    private val scope: CoroutineScope,
) {
    internal val installer = (channel as? Channel.Direct)?.installer
    internal val browser = channel as? Channel.Browser
    internal var phase by mutableStateOf(Phase.Loading)
        private set
    internal var release by mutableStateOf<Release?>(null)
        private set
    internal var welcome by mutableStateOf<Release?>(null)
    internal var prefs by mutableStateOf(UpdatePreferences())
        private set
    internal var progress by mutableFloatStateOf(0f)
        private set
    internal var sheet by mutableStateOf(false)
    private var downloadJob: Job? = null
    private var automatic = false
    private var manual by mutableStateOf(false)

    val showingPrompt get() = sheet || welcome != null

    val badge: Boolean get() = browser?.status == "available" ||
        release?.let { manual || it.visible(prefs, now()) } == true

    fun showIfAvailable() {
        if (badge) sheet = true
    }

    private suspend fun save(value: UpdatePreferences) {
        prefs = value
        try {
            store.updateSettings { it.copy(updates = value) }
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
        }
    }

    internal suspend fun start() {
        val files = installer ?: return
        val initial = try {
            store.settings().updates
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            UpdatePreferences()
        }
        val cached = initial.manifest?.let { runCatching { files.authenticate(it) }.getOrNull() }
        prefs = if (cached == null && initial.manifest != null) initial.copy(manifest = null, checkedAt = 0) else initial
        if (initial.installed in 1 until BUILD) {
            welcome = cached?.takeIf { it.versionCode == BUILD && it.version == VERSION }
        }
        if (initial.installed != BUILD) save(prefs.copy(installed = BUILD))
        release = cached?.takeIf { it.newerThan(VERSION, BUILD) }
        if (prefs.due(now())) refresh(false)
        else prepare(false, if (prefs.failedAt == 0L) Phase.Current else Phase.Idle)
    }

    internal fun foreground(reconnected: Boolean = false) {
        val files = installer ?: return
        if (phase == Phase.Permission && files.installAllowed()) {
            open()
            return
        }
        if (phase !in listOf(Phase.Idle, Phase.CheckFailed, Phase.Current, Phase.Failed, Phase.Ready)) return
        if (!sheet && (prefs.due(now()) || (reconnected && prefs.failedAt != 0L))) {
            scope.launch { refresh(false) }
        } else if (prefs.wifi && badge && phase == Phase.Idle) {
            download(true)
        }
    }

    internal fun check() {
        if (phase in listOf(Phase.Loading, Phase.Checking, Phase.Opening, Phase.Downloading)) return
        scope.launch { refresh(true) }
    }

    private suspend fun refresh(explicit: Boolean) {
        val files = installer ?: return
        phase = Phase.Checking
        val time = now()
        try {
            val raw = files.fetch()
            val result = files.authenticate(raw)
            save(prefs.record(raw, result, time))
            release = result.takeIf { it.newerThan(VERSION, BUILD) }
            manual = explicit
            prepare(explicit)
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            // Keep the last valid release usable offline. Failed launches must not hammer GitHub.
            save(prefs.copy(failedAt = time))
            prepare(false, if (explicit) Phase.CheckFailed else Phase.Idle)
        }
    }

    private suspend fun prepare(explicit: Boolean, empty: Phase = Phase.Current) {
        val files = installer ?: return
        val next = release
        try {
            files.clean(next)
            if (next == null) {
                phase = if (prefs.manifest == null && empty == Phase.Current) Phase.Idle else empty
                return
            }
            phase = if (files.ready(next)) Phase.Ready else Phase.Idle
            if (explicit) sheet = true
            if (prefs.wifi && badge && !explicit) download(true)
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            phase = Phase.Idle
        }
    }

    internal fun defer(skip: Boolean) {
        val next = release ?: return
        manual = false
        sheet = false
        scope.launch {
            save(prefs.copy(skipped = if (skip) next.versionCode else 0,
                remindAt = if (skip) 0 else now() + 3 * DAY))
        }
    }

    internal fun wifi(enabled: Boolean) {
        scope.launch {
            save(prefs.copy(wifi = enabled))
            if (enabled && badge) download(true)
            if (!enabled && automatic) cancel()
        }
    }

    internal fun cancel() { downloadJob?.cancel() }

    internal fun download(wifiOnly: Boolean = false) {
        val files = installer ?: return
        val next = release ?: return
        if (phase !in listOf(Phase.Idle, Phase.Failed) || downloadJob?.isCompleted == false) return
        if (wifiOnly && !runCatching { files.wifiAvailable() }.getOrDefault(false)) return
        progress = 0f
        automatic = wifiOnly
        phase = Phase.Downloading
        downloadJob = scope.launch {
            try {
                files.download(next, wifiOnly) { progress = it }
                phase = Phase.Ready
            } catch (cancelled: CancellationException) {
                phase = Phase.Idle
                throw cancelled
            } catch (_: Exception) {
                phase = if (wifiOnly || !isActive) Phase.Idle else Phase.Failed
            } finally {
                automatic = false
            }
        }
    }

    internal fun open() {
        val files = installer ?: return
        val next = release ?: return
        if (phase !in listOf(Phase.Ready, Phase.Permission, Phase.OpenFailed)) return
        phase = Phase.Opening
        scope.launch {
            try {
                when (files.open(next)) {
                    Launch.Permission -> phase = Phase.Permission
                    Launch.Opened -> {
                        phase = Phase.Ready
                        sheet = false
                    }
                }
            } catch (_: Exception) {
                ensureActive()
                phase = if (runCatching { files.ready(next) }.getOrDefault(false)) Phase.OpenFailed else Phase.Failed
            }
        }
    }
}

@Composable
fun rememberUpdates(): Updates {
    val store = ApplicationViewModel<WaifuPicsAppSettings>()
    val scope = rememberCoroutineScope()
    val channel = rememberChannel()
    val updates = remember(channel, store) { Updates(channel, store, scope) }
    if (updates.installer != null) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(updates, lifecycle) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) updates.foreground()
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }
        ObserveConnection(updates)
    }
    LaunchedEffect(updates) {
        withFrameNanos { }
        updates.start()
    }
    return updates
}
