plugins {
    alias(libs.plugins.kotlin.multiplatform.compose.convention)
    alias(libs.plugins.kotlin.serialization)
}

val generateUpdateVersion = tasks.register("generateUpdateVersion") {
    val versionDir = layout.buildDirectory.dir("generated/updateVersion")
    val name = providers.gradleProperty("version_name").getOrElse(libs.versions.versionName.get())
    val code = providers.gradleProperty("version_code").getOrElse(libs.versions.versionCode.get()).toInt()
    inputs.property("versionName", name)
    inputs.property("versionCode", code)
    outputs.dir(versionDir)
    doLast {
        require(name.matches(Regex("""\d+\.\d+\.\d+""")) && code > 0)
        versionDir.get().file("UpdateVersion.kt").asFile.apply {
            parentFile.mkdirs()
            writeText("""
                package com.markettwits.waifupics.about
                internal const val VERSION = "$name"
                internal const val BUILD = $code
            """.trimIndent())
        }
    }
}

kotlin {
    android {
        namespace = "com.markettwits.about"
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateUpdateVersion)
            dependencies {
                implementation(project(":modules:core:core-ui"))
                implementation(project(":modules:features:settings"))
                implementation(libs.compose.resources)
            }
        }
        // Both platforms already ship OkHttp via Ktor and use java.io for streaming.
        androidMain { kotlin.srcDir("src/installer/kotlin") }
        androidMain.dependencies { implementation(libs.core.ktx) }
        jvmMain { kotlin.srcDir("src/installer/kotlin") }
        webMain.dependencies { implementation(libs.kotlinx.browser) }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
