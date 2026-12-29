import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnPlugin
import org.jetbrains.kotlin.gradle.targets.wasm.yarn.WasmYarnRootExtension

plugins {
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.kmp.compose) apply false
    alias(libs.plugins.kotlin.kmp) apply false
    alias(libs.plugins.kotlin.parcelize) apply false
    alias(libs.plugins.org.jetbrains.kotlin.jvm) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
}

// Kotlin 2.5 web tooling pins ws and uses older ranges in Mocha and Karma.
// Keep the overrides scoped so Karma's callback-based glob API stays on v7.
val wasmResolutions = mapOf("ws" to "8.23.4")
val jsResolutions = wasmResolutions + mapOf(
    "**/mocha/diff" to "8.0.4",
    "**/mocha/serialize-javascript" to "7.1.7",
    "**/mocha/glob" to "15.0.19",
    "**/mocha/minimatch" to "11.0.30",
    "**/karma-webpack/minimatch" to "11.0.30",
)
plugins.withType<YarnPlugin> {
    rootProject.extensions.configure<YarnRootExtension> {
        jsResolutions.forEach { (path, version) -> resolution(path, version) }
    }
}
plugins.withType<WasmYarnPlugin> {
    rootProject.extensions.configure<WasmYarnRootExtension> {
        wasmResolutions.forEach { (path, version) -> resolution(path, version) }
    }
}

// Changing resolutions alone doesn't invalidate Kotlin's generated root package.json.
tasks.matching { it.name == "rootPackageJson" || it.name == "wasmRootPackageJson" }.configureEach {
    inputs.property("yarnResolutions", if (name == "rootPackageJson") jsResolutions else wasmResolutions)
}

tasks.withType<Wrapper>().configureEach {
    distributionType = Wrapper.DistributionType.BIN
    gradleVersion = libs.versions.gradle.get()
}
