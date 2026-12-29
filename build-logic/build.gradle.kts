plugins {
    `kotlin-dsl`
}

repositories {
    google {
        content {
            includeGroupByRegex("androidx[.].*")
            includeGroupByRegex("com[.]android([.].*)?")
            includeGroupByRegex("com[.]google[.].*")
        }
    }
    mavenCentral()
    gradlePluginPortal()
}


dependencies {
    implementation(libs.android.gradle.plugin)
    implementation(libs.android.kotlin.multiplatform.library)
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.compose.gradle.plugin)
    implementation(libs.kotlin.multiplatform.gradle.plugin)
    implementation(libs.kotlin.compose.gradle.plugin)
    // Workaround for https://github.com/gradle/gradle/issues/15383
    implementation(files(libs.javaClass.superclass.protectionDomain.codeSource.location))
}
