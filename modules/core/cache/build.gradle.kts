plugins {
    alias(libs.plugins.kotlin.multiplatform.convention)
    alias(libs.plugins.kotlin.serialization)
}

kotlin{
    android {
        namespace = "com.markettwits.waifupics.cache"
    }

    sourceSets.commonMain.dependencies {
        implementation(libs.koin.core)
        implementation(libs.kstore)
        implementation(libs.kotlinx.io.core)
        implementation(libs.kotlinx.serialization.json)
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.kstore.file)
    }
    sourceSets.jvmMain.dependencies {
        implementation(libs.kstore.file)
    }
    sourceSets.wasmJsMain.dependencies {
        implementation(libs.kstore.storage)
        implementation(libs.kotlinx.browser)
    }
    sourceSets.jsMain.dependencies {
        implementation(libs.kstore.storage)
        implementation(libs.kotlinx.browser)
    }
    sourceSets.iosMain.dependencies {
        implementation(libs.kstore.file)
    }
}