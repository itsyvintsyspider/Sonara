import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Kept outside the project so it can never be committed. Without it, release builds are left unsigned. */
val signing: Properties? = providers
    .fileContents(layout.projectDirectory.file("${System.getProperty("user.home")}/.config/sonara/signing.properties"))
    .asText.orNull?.let { text -> Properties().apply { load(text.reader()) } }

android {
    namespace = "io.github.itsyvintsyspider.sonara"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.itsyvintsyspider.sonara"
        minSdk = 34
        targetSdk = 37
        versionCode = 5
        versionName = "0.5.0"
    }
    if (signing != null) {
        signingConfigs.create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("storePassword")
        }
        buildTypes.getByName("release") { signingConfig = signingConfigs.getByName("release") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.core.ktx)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
