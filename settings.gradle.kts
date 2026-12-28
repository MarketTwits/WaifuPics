
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        maven("https://maven.pkg.jetbrains.space/kotlin/p/wasm/experimental")
        maven( "https://androidx.dev/storage/compose-compiler/repository")
        maven("https://maven.pkg.jetbrains.space/kotlin/p/kotlin/dev")

    }
}
dependencyResolutionManagement {
    // Compose 1.13 uses Skiko 0.156.1. Coil 3.6.3 still requests 0.150.1.
    // Revisit this rule when moving to Coil 3.7 and the Kotlin 2.5 toolchain.
    components {
        for (target in listOf("jvm", "js", "wasm-js", "iosarm64", "iossimulatorarm64")) {
            withModule("io.coil-kt.coil3:coil-core-$target") {
                if (id.version == "3.6.3") allVariants {
                    withDependencies {
                        filter { it.group == "org.jetbrains.skiko" && it.name == "skiko" }
                            .forEach { it.version { require("0.156.1") } }
                    }
                }
            }
        }
    }

    repositories {
        google()
        mavenCentral()
        maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
        maven("https://maven.pkg.jetbrains.space/kotlin/p/wasm/experimental")
        maven( "https://androidx.dev/storage/compose-compiler/repository")
        maven("https://maven.pkg.jetbrains.space/kotlin/p/kotlin/dev")
    }
}

includeBuild("build-logic")

rootProject.name = "WaifuPics"
include(":modules:instances:app")
include(":modules:instances:benchmark")
include(":modules:instances:desktop")
include(":modules:instances:web")
include(":modules:instances:ios")
include(":modules:features:random:cloud")
include("modules:features:root")
include(":modules:features:cache-datasource")
include(":modules:features:gallery")
include(":modules:features:about")
include(":modules:features:navigation")
include(":modules:core:image-action:core")
include(":modules:core:cache")
include(":modules:core:paths")
include(":modules:core:core-ui")
include(":modules:core:communication")
include(":modules:core:theme")
include(":modules:core:cloud")
include(":modules:features:settings")
include(":modules:features:random:image")
include(":modules:features:random:report")
include(":modules:features:random:filter")
include(":modules:core:result")
