plugins {
     alias(libs.plugins.kotlin.multiplatform.compose.convention)
}

kotlin{
    android {
        namespace = "com.markettwits.gallery"
    }

    sourceSets.configureEach {
        if (name in setOf("androidMain", "iosMain", "jvmMain")) kotlin.srcDir("src/nonWebMain/kotlin")
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
        implementation(libs.kotlinx.coroutines.test)
    }
    sourceSets.commonMain.dependencies {
        implementation(project(path = ":modules:features:cache-datasource"))
        implementation(project(path = ":modules:features:settings"))
        implementation(project(path = ":modules:core:communication"))
        implementation(project(path = ":modules:core:core-ui"))
        implementation(project(path = ":modules:core:image-action:core"))
        implementation(libs.kotlinx.io.core)
        implementation(libs.filekit.dialogs)
        implementation(libs.compose.resources)
        implementation(libs.kotlinx.datetime)
        implementation(libs.koin.core)
    }
}
