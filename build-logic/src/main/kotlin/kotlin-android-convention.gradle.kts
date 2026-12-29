import com.android.build.api.dsl.ApplicationExtension
import extension.projectJavaVersion
import extension.model.ApkConfig
import extension.model.ApkConfig.VERSION_CODE
import extension.model.ApkConfig.VERSION_NAME

configure<ApplicationExtension> {

    compileSdk {
        version = release(ApkConfig.COMPILE_SDK_VERSION) { minorApiLevel = ApkConfig.COMPILE_SDK_MINOR }
    }

    defaultConfig {
        minSdk = ApkConfig.MIN_SDK_VERSION
        targetSdk = ApkConfig.TARGET_SDK_VERSION
        versionName = project.VERSION_NAME
        versionCode = project.VERSION_CODE
    }

    compileOptions {
        sourceCompatibility = projectJavaVersion
        targetCompatibility = projectJavaVersion
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

}
