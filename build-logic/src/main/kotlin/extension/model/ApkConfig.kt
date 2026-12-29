package extension.model

import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.Project

object ApkConfig {
    const val APPLICATION_ID = "com.markettwits.waifupics"

    const val MIN_SDK_VERSION = 24

    const val TARGET_SDK_VERSION = 36
    const val COMPILE_SDK_VERSION = 37
    const val COMPILE_SDK_MINOR = 1

    val Project.VERSION_CODE
        get() = providers.gradleProperty("version_code").orNull?.toInt() ?: catalogVersion("versionCode").toInt()

    val Project.VERSION_NAME
        get() = providers.gradleProperty("version_name").orNull
            ?: catalogVersion("versionName")
}

private fun Project.catalogVersion(name: String): String =
    extensions.getByType(VersionCatalogsExtension::class.java)
        .named("libs")
        .findVersion(name)
        .orElseThrow { IllegalStateException("$name is missing from the libs version catalog") }
        .requiredVersion
