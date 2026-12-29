import extension.model.ApkConfig

plugins {
    id("android-application-convention")
    id("org.jetbrains.kotlin.plugin.compose")
}

android.namespace = ApkConfig.APPLICATION_ID

// Keep the synthetic benchmark library separate from installed release and debug builds.
if (providers.gradleProperty("galleryProfile").orNull == "true") {
    android.buildTypes.getByName("debug").applicationIdSuffix = ".galleryprofile"
}

dependencies {
    implementation(libs.filekit.dialogs)
    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.compose.activity)
    implementation(libs.core.splashscreen)
    implementation(project(path = ":modules:core:core-ui"))
    implementation(project(path = ":modules:core:image-action:core"))
    implementation(project(path = ":modules:features:root"))
}

android.buildTypes.getByName("release") {
    isMinifyEnabled = true
    isShrinkResources = true
    proguardFiles(android.getDefaultProguardFile("proguard-android-optimize.txt"))
}

// Same code and optimizations as release. Benchmark data lives in a separate sandbox.
android.buildTypes.create("benchmark") {
    initWith(android.buildTypes.getByName("release"))
    // ART records DEX names. Only profile collection needs unmodified Kotlin symbols.
    if (providers.gradleProperty("collectBaselineProfile").orNull.toBoolean()) {
        isMinifyEnabled = false
        isShrinkResources = false
    }
    applicationIdSuffix = ".benchmark"
    signingConfig = android.signingConfigs.getByName("debug")
    matchingFallbacks += "release"
}
