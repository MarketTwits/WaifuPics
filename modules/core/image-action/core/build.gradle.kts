plugins {
    id("kotlin-multiplatform-convention")
}

kotlin{
    android {
        namespace = "com.markettwits.image_action_core"
    }

    sourceSets {
        iosMain {
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
        }
        iosArm64Main {
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
        }
        iosSimulatorArm64Main {
            languageSettings.optIn("kotlinx.cinterop.ExperimentalForeignApi")
        }
    }

    sourceSets.commonMain.dependencies {
        implementation(project(":modules:core:paths"))
        implementation(libs.koin.core)
        implementation(libs.ktor.core)
        implementation(libs.coil.mp)
        implementation(libs.kotlinx.io.core)
    }
    sourceSets.androidMain.dependencies {
        implementation(libs.core.ktx)
        implementation(libs.ktor.client.okhttp)
    }
    sourceSets.iosMain.dependencies {
        implementation(libs.ktor.client.darwin)
    }
    sourceSets.jvmMain.dependencies {
        implementation(libs.ktor.client.okhttp)
        implementation(libs.jna)
        implementation(libs.jna.platform)
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
    sourceSets.webMain.dependencies {
        implementation(libs.kotlinx.browser)
    }
}
