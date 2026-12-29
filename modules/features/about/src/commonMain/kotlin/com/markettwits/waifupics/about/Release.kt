package com.markettwits.waifupics.about

import androidx.compose.runtime.Composable
import com.markettwits.waifupics.settings.UpdatePreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Instant

internal const val RELEASES = "https://github.com/MarketTwits/WaifuPics/releases"
internal const val DAY = 86_400_000L

internal enum class Target(val suffix: String, val action: String) {
    Android("android-universal.apk", "Install update"),
    MacArm("macos-arm64.dmg", "Open disk image"),
    MacIntel("macos-x64.dmg", "Open disk image"),
    Windows("windows-x64.exe", "Open installer"),
}

@Serializable
internal data class Asset(val size: Long, val sha256: String, val url: String)

@Serializable
internal data class Release(
    val version: String,
    val versionCode: Int,
    val releaseDate: String,
    val changelog: List<String>,
    val android: Asset,
    val macArm64: Asset,
    val macX64: Asset,
    val windows: Asset,
) {
    fun asset(target: Target) = when (target) {
        Target.Android -> android
        Target.MacArm -> macArm64
        Target.MacIntel -> macX64
        Target.Windows -> windows
    }

    fun newerThan(name: String, code: Int): Boolean {
        val installed = name.split('.').map { it.toInt() }
        val proposed = version.split('.').map { it.toInt() }
        val index = installed.indices.firstOrNull { installed[it] != proposed[it] }
        return versionCode > code && (index == null || proposed[index] > installed[index])
    }

    fun visible(prefs: UpdatePreferences, now: Long) =
        prefs.skipped != versionCode && now >= prefs.remindAt
}

private val feed = Json { ignoreUnknownKeys = true }

internal fun parseRelease(raw: String): Release {
    require(raw.length <= 5000 && raw.encodeToByteArray().size <= 5000)
    return feed.decodeFromString<Release>(raw).apply {
        require(version.matches(Regex("""\d{1,9}\.\d{1,9}\.\d{1,9}""")) && versionCode > 0)
        val midnight = releaseDate + "T00:00:00Z"
        require(Instant.parse(midnight).toString() == midnight)
        require(changelog.size <= 5 && changelog.all { it.isNotBlank() && it.length <= 320 })
        for (target in Target.entries) {
            val file = asset(target)
            require(file.size in 1..536_870_912L && file.sha256.matches(Regex("[a-f0-9]{64}")))
            require(file.url == "$RELEASES/download/waifupics-v$version/WaifuPics-v$version-${target.suffix}")
        }
    }
}

internal enum class Launch { Opened, Permission }

internal interface Installer {
    val target: Target
    fun authenticate(raw: String): Release
    fun installAllowed(): Boolean = false
    fun wifiAvailable(): Boolean = false
    suspend fun fetch(): String
    suspend fun clean(keep: Release?)
    suspend fun ready(release: Release): Boolean
    suspend fun download(release: Release, wifiOnly: Boolean, progress: (Float) -> Unit)
    suspend fun open(release: Release): Launch
}

internal sealed interface Channel {
    class Direct(val installer: Installer) : Channel
    class External(val label: String, val url: String) : Channel
    interface Browser : Channel {
        val status: String
        fun check()
        fun restart()
    }
}

@Composable
internal expect fun rememberChannel(): Channel

@Composable
internal expect fun ObserveConnection(updates: Updates)
