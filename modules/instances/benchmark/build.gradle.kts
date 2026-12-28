plugins {
    id("android-benchmark-convention")
}

android {
    namespace = "com.markettwits.waifupics.performance"
    targetProjectPath = ":modules:instances:app"
}

dependencies {
    implementation(libs.androidx.benchmark.macro)
    implementation(libs.androidx.test.junit)
    implementation(libs.androidx.test.uiautomator)
}
