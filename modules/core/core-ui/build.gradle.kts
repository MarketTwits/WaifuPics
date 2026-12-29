plugins {
    alias(libs.plugins.kotlin.multiplatform.compose.convention)
    alias(libs.plugins.kotlin.serialization)
}

// Pull the Apache-licensed source files we actually use. The full extended library
// would otherwise be an input to every Android dexer and Kotlin/Native linker.
val iconSources = configurations.create("iconSources") {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies {
    iconSources("org.jetbrains.compose.material:material-icons-extended:${libs.compose.material.icons.core.get().version}:sources@jar")
}
val extractIcons = tasks.register<Sync>("extractIcons") {
    from(zipTree(iconSources.elements.map { it.single().asFile })) {
        fun icons(style: String, names: String) {
            for (name in names.split(" ")) include("commonMain/**/icons/$style/$name.kt")
        }
        icons("automirrored/filled", "OpenInNew")
        icons("automirrored/outlined", "OpenInNew Sort ViewQuilt")
        icons("filled", "ArrowBackIosNew Brightness1 DarkMode DensityMedium LightMode Remove Save")
        icons("outlined", "AddPhotoAlternate AspectRatio BrokenImage ChevronRight Circle CloudDownload ContentCopy")
        icons("outlined", "DeleteOutline Deselect Download ExpandMore FileDownload FileUpload FilterList")
        icons("outlined", "Fullscreen FullscreenExit GridOn GridView Image Link MoreHoriz PersonOutline")
        icons("outlined", "Photo PhotoLibrary PushPin RadioButtonUnchecked RemoveCircleOutline SelectAll")
        icons("outlined", "Storage SwapHoriz Tag Tune VisibilityOff ZoomIn ZoomOutMap")
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("generated/extendedIcons"))
}

kotlin {
    sourceSets.commonMain { kotlin.srcDir(extractIcons) }
    android {
        namespace = "com.markettwits.waifupics.core_ui"
    }

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            api(libs.ktor.client.okhttp)
        }
        commonMain.dependencies {
            implementation(project(":modules:core:image-action:core"))
            implementation(libs.compose.resources)
            api(libs.koin.compose)
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            api(libs.compose.material.icons.core)
            api(libs.compose.ui)
            implementation(libs.navigationevent.compose)
            api(libs.compose.ui.tooling.preview)
            api(libs.compose.lifecycle.viewmodel)
            api(libs.ktor.core)
            api(libs.coil.compose.core)
            api(libs.coil.compose)
            api(libs.coil.mp)
            api(libs.coil.network.ktor)
            api(libs.kotlinx.serialization.json)
            api(project(path = ":modules:core:theme"))
        }
        jvmMain.dependencies {
            api(libs.ktor.client.okhttp)
        }
        webMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
        wasmJsMain.dependencies {
            api(libs.ktor.client.js)
        }
        jsMain.dependencies {
            api(libs.ktor.client.js)
        }
    }
}
