package com.markettwits.waifupics.about

import com.markettwits.waifupics.settings.ApplicationSettings
import com.markettwits.waifupics.settings.UpdatePreferences
import com.markettwits.waifupics.settings.WaifuPicsAppSettings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.*
import kotlin.time.Clock

internal fun fixture(version: String = "99.0.0", code: Int = 9999, size: Long = 3,
                     digest: String = "a".repeat(64)): Release {
    fun asset(target: Target) = Asset(size, digest,
        "$RELEASES/download/waifupics-v$version/WaifuPics-v$version-${target.suffix}")
    return Release(version, code, "2026-12-28", listOf("Sharper images"),
        asset(Target.Android), asset(Target.MacArm), asset(Target.MacIntel), asset(Target.Windows))
}

class UpdatesTest {
    private val feed = Json.encodeToString(fixture())

    @Test
    fun onlyExpectedPublicArtifactsAreAccepted() {
        assertEquals(fixture(), parseRelease(feed))
        for (invalid in listOf(
            feed.replace("https:", "http:"), feed.replace("github.com", "elsewhere.example"),
            feed.replace("arm64", "x64"), feed.replace("2026-12", "2026-16"),
            feed.replace("a".repeat(64), "bad"), feed + " ".repeat(5000),
            Json.encodeToString(fixture(size = 0)), Json.encodeToString(fixture(version = "1.2.3-beta")),
        )) assertFails { parseRelease(invalid) }
        assertFalse(fixture("1.2.3", 9).newerThan("1.2.10", 8))
        assertFalse(fixture("1.2.3", 8).newerThan("1.2.3", 8))
        assertTrue(fixture("1.3.0", 9).newerThan("1.3.0", 8))
        assertTrue(fixture("1.10.0", 10).newerThan("1.9.9", 9))
        assertEquals("3.37 MB", megabytes(3365527))
    }

    @Test
    fun checksAndRemindersExpireAndNewVersionsOverrideSkip() {
        val prefs = UpdatePreferences(checkedAt = DAY, manifest = feed, remindAt = 3 * DAY)
        assertFalse(prefs.due(2 * DAY - 1))
        assertTrue(prefs.due(2 * DAY))
        assertTrue(prefs.due(1))
        assertFalse(fixture().visible(prefs, DAY))
        assertTrue(fixture().visible(prefs, 3 * DAY))
        val skipped = prefs.copy(skipped = 9999)
        assertFalse(fixture().visible(skipped, 4 * DAY))
        val next = fixture(code = 10000)
        assertTrue(next.visible(skipped.record(Json.encodeToString(next), next, DAY), DAY))
    }

    private class Store(var value: ApplicationSettings = ApplicationSettings.defaultApplicationSettings) : WaifuPicsAppSettings {
        override suspend fun settings() = value
        override suspend fun observeSettings() = flowOf(value)
        override suspend fun updateSettings(transform: (ApplicationSettings) -> ApplicationSettings) {
            value = transform(value)
        }
    }

    private inner class Files : Installer {
        override val target = Target.Android
        var online = true
        var wifi = false
        var checks = 0
        var downloads = 0
        var opens = 0
        var wait = false
        override fun authenticate(raw: String) = parseRelease(raw)
        override fun wifiAvailable() = wifi
        override suspend fun fetch(): String {
            checks++
            check(online)
            return feed
        }
        override suspend fun clean(keep: Release?) {}
        override suspend fun ready(release: Release) = false
        override suspend fun download(release: Release, wifiOnly: Boolean, progress: (Float) -> Unit) {
            downloads++
            if (wait) awaitCancellation()
            progress(1f)
        }
        override suspend fun open(release: Release): Launch {
            opens++
            return if (opens == 1) Launch.Permission else Launch.Opened
        }
    }

    @Test
    fun manualCheckOverridesSkipAndInstallationIsAlwaysExplicit() = runTest {
        val files = Files()
        val store = Store()
        val updates = Updates(Channel.Direct(files), store, this)
        updates.start()
        assertTrue(updates.badge)
        assertFalse(updates.sheet)
        updates.defer(true)
        yield()
        assertFalse(updates.badge)
        updates.check()
        yield()
        assertTrue(updates.sheet)
        updates.wifi(true)
        yield()
        assertEquals(0, files.downloads)
        files.wifi = true
        files.wait = true
        updates.download()
        yield()
        updates.cancel()
        yield()
        assertEquals(Phase.Idle, updates.phase)
        files.wait = false
        updates.download()
        yield()
        assertEquals(Phase.Ready, updates.phase)
        assertEquals(0, files.opens)
        updates.open()
        yield()
        assertEquals(Phase.Permission, updates.phase)
        updates.open()
        yield()
        assertEquals(2, files.opens)
        assertFalse(updates.sheet)
    }

    @Test
    fun reconnectChecksAgainAndWifiPreparesWithoutInstalling() = runTest {
        val files = Files().apply { online = false }
        val store = Store()
        val updates = Updates(Channel.Direct(files), store, this)
        updates.start()
        assertEquals(0L, store.value.updates.checkedAt)
        updates.wifi(true)
        yield()
        files.online = true
        updates.foreground(reconnected = true)
        yield()
        assertEquals(2, files.checks)
        assertTrue(store.value.updates.checkedAt > 0)
        files.wifi = true
        updates.foreground()
        yield()
        assertEquals(1, files.downloads)
        assertEquals(0, files.opens)
    }

    @Test
    fun silentOfflineAndDailyThrottle() = runTest {
        val files = Files().apply { online = false }
        val store = Store()
        val updates = Updates(Channel.Direct(files), store, this)
        updates.start()
        assertEquals(Phase.Idle, updates.phase)
        assertFalse(updates.sheet)
        updates.start()
        assertEquals(1, files.checks)
        updates.check()
        yield()
        assertEquals(Phase.CheckFailed, updates.phase)
        assertEquals(2, files.checks)
    }

    @Test
    fun cachedNotesAppearOnceAndOnlyAfterUpgrade() = runTest {
        val channel = Channel.Direct(Files())
        val prefs = UpdatePreferences(checkedAt = Clock.System.now().toEpochMilliseconds(),
            manifest = Json.encodeToString(fixture(VERSION, BUILD)), installed = BUILD - 1)
        val store = Store(ApplicationSettings.defaultApplicationSettings.copy(updates = prefs))
        val first = Updates(channel, store, this)
        first.start()
        assertNotNull(first.welcome)
        assertFalse(first.badge)
        val second = Updates(channel, store, this)
        second.start()
        assertNull(second.welcome)
    }
}
