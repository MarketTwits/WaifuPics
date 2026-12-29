package com.markettwits.waifupics.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MemoryUsageMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

private const val APP = "com.markettwits.waifupics.benchmark"
private val tiles = By.res(Pattern.compile("gallery-image-[0-9]+"))
private val ui get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

private fun find(selector: BySelector) = checkNotNull(ui.wait(Until.findObject(selector), 12_000)) {
    "Missing $selector in ${ui.currentPackageName}"
}

private fun tap(selector: BySelector) {
    // Compose exposes the text as a child of the clickable drawer row.
    val center = find(selector).visibleCenter
    ui.executeShellCommand("input tap ${center.x} ${center.y}")
}

private fun seed() {
    ui.executeShellCommand("am force-stop $APP")
    ui.executeShellCommand("am start -W -n $APP/com.markettwits.waifupics.SeedGalleryActivity")
    find(By.text("Gallery ready"))
    ui.executeShellCommand("am force-stop $APP")
}

private fun openFavorites() {
    if (!ui.hasObject(By.text("Favorites"))) {
        tap(By.desc("Open menu"))
        // The text enters the accessibility tree before the modal drawer accepts input.
        find(By.desc("Close menu"))
    }
    tap(By.text("Favorites"))
    find(tiles)
    ui.waitForIdle(1500)
}

private fun MacrobenchmarkScope.openGallery() {
    startActivityAndWait()
    openFavorites()
}

private fun scrollGallery() {
    val x = ui.displayWidth / 2
    val top = ui.displayHeight / 3
    val bottom = ui.displayHeight * 4 / 5
    val original = find(tiles).resourceName
    repeat(4) { check(ui.swipe(x, bottom, x, top, 36)) }
    check(!ui.hasObject(By.res(original))) { "Gallery did not scroll" }
    repeat(4) { check(ui.swipe(x, top, x, bottom, 36)) }
    ui.waitForIdle(1500)
    find(tiles)
}

@RunWith(AndroidJUnit4::class)
class GalleryBenchmark {
    @get:Rule val benchmark = MacrobenchmarkRule()

    @Before fun prepare() = seed()

    @Test fun coldStartup() = startup(CompilationMode.None())

    @Test fun profiledStartup() = startup(CompilationMode.Partial())

    private fun startup(mode: CompilationMode) = benchmark.measureRepeated(
        packageName = APP, metrics = listOf(StartupTimingMetric()), compilationMode = mode,
        iterations = 5, startupMode = StartupMode.COLD, setupBlock = { pressHome() }
    ) { startActivityAndWait() }

    @OptIn(ExperimentalMetricApi::class)
    @Test fun scroll() = benchmark.measureRepeated(
        packageName = APP, metrics = listOf(FrameTimingMetric(), MemoryUsageMetric(MemoryUsageMetric.Mode.Max)),
        compilationMode = CompilationMode.None(),
        iterations = 3, setupBlock = { killProcess(); openGallery() }
    ) { scrollGallery() }
}

@RunWith(AndroidJUnit4::class)
class GalleryProfile {
    @get:Rule val profile = BaselineProfileRule()

    @Before fun prepare() = seed()

    @Test fun startup() = profile.collect(
        packageName = APP, includeInStartupProfile = true, maxIterations = 5, stableIterations = 2
    ) {
        startActivityAndWait()
    }

    @Test fun gallery() = profile.collect(packageName = APP, maxIterations = 5, stableIterations = 2) {
        openGallery()
        tap(tiles)
        find(By.desc("Image information"))
        ui.pressBack()
        find(tiles)
        scrollGallery()
    }
}

/** Functional gate for CI. Do not apply timing budgets to shared runners. */
@RunWith(AndroidJUnit4::class)
class GalleryRegression {
    @Test fun viewerAndSelectionReturnToTheSameGrid() {
        seed()
        ui.executeShellCommand("am start -W -n $APP/com.markettwits.waifupics.MainActivity")
        openFavorites()
        val first = By.res("gallery-image-1")
        repeat(3) {
            tap(first)
            find(By.desc("Image information"))
            find(By.descContains("400 by 600 pixels"))
            check(!ui.hasObject(By.text("Try again"))) { "Could not load the fixture" }
            ui.waitForIdle(1500)
            ui.pressBack()
            find(first)
            ui.waitForIdle(1500)
        }
        val point = find(first).visibleCenter
        ui.executeShellCommand("input swipe ${point.x} ${point.y} ${point.x} ${point.y} 750")
        val review = By.descStartsWith("Review selection")
        find(review)
        ui.pressBack()
        check(ui.wait(Until.gone(review), 5_000))
        find(first)
    }
}

/** Manual stress run. Report memory from the app process, never from the test runner. */
@RunWith(AndroidJUnit4::class)
class GalleryEndurance {
    @Test fun browseAndReturn() {
        seed()
        ui.executeShellCommand("am start -W -n $APP/com.markettwits.waifupics.MainActivity")
        openFavorites()
        val pid = ui.executeShellCommand("pidof $APP").trim()
        check(pid.isNotBlank())
        val first = By.res("gallery-image-1")
        val viewer = By.desc("Image information")
        repeat(60) { index ->
            tap(first)
            find(viewer)
            find(By.descContains("400 by 600 pixels"))
            check(!ui.hasObject(By.text("Try again")))
            // Visit a neighbour as well as the first image, so the pager actually decodes new pages.
            if (index % 2 == 0) {
                val y = ui.displayHeight / 2
                check(ui.swipe(ui.displayWidth * 4 / 5, y, ui.displayWidth / 5, y, 35))
                find(By.textStartsWith("2 of "))
            }
            ui.waitForIdle(1000)
            ui.pressBack()
            find(first)
            ui.waitForIdle(1000)
            val cycle = index + 1
            if (cycle == 1 || cycle % 10 == 0) {
                check(ui.executeShellCommand("pidof $APP").trim() == pid) { "App restarted" }
                val report = ui.executeShellCommand("dumpsys meminfo -s $APP")
                check("TOTAL PSS" in report || "TOTAL:" in report)
                val data = android.os.Bundle().apply { putString("memory_cycle_$cycle", report) }
                InstrumentationRegistry.getInstrumentation().sendStatus(2, data)
            }
        }
    }
}
