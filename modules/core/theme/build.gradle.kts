plugins {
    alias(libs.plugins.kotlin.multiplatform.compose.convention)
}

kotlin {
    android {
        namespace = "com.markettwits.waifupics.theme"
    }

    sourceSets.configureEach {
        if (name in setOf("iosMain", "jvmMain", "webMain")) kotlin.srcDir("src/nonAndroidMain/kotlin")
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.koin.core)
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.ui)
            api(libs.compose.lifecycle.viewmodel)
            implementation(libs.compose.resources)
            implementation(project(path = ":modules:features:settings"))
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
