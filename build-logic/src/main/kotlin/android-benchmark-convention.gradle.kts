import extension.model.ApkConfig

plugins {
    id("com.android.test")
}

android {
    compileSdk {
        version = release(ApkConfig.COMPILE_SDK_VERSION) { minorApiLevel = ApkConfig.COMPILE_SDK_MINOR }
    }
    defaultConfig {
        minSdk = 28
        targetSdk = ApkConfig.TARGET_SDK_VERSION
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    experimentalProperties["android.experimental.self-instrumenting"] = true
    buildTypes.create("benchmark") {
        isDebuggable = true
        signingConfig = signingConfigs.getByName("debug")
        matchingFallbacks += "release"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents.beforeVariants { it.enable = it.buildType == "benchmark" }
