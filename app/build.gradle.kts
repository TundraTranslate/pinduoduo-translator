plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val build = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "ph.tundra.translate"
    compileSdk = 35
    defaultConfig {
        applicationId = "ph.tundra.translate"
        minSdk = 30 // AccessibilityService.takeScreenshot needs Android 11
        targetSdk = 34
        versionCode = build
        versionName = "0.1.$build"
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "TARGET_PACKAGE", "\"com.xunmeng.pinduoduo\"")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
        debug {
            // Debug builds are for the emulator test only and watch the demo shop.
            buildConfigField("String", "TARGET_PACKAGE", "\"ph.tundra.demoshop\"")
            ndk { abiFilters += listOf("x86_64") }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:translate:17.0.3")
    testImplementation("junit:junit:4.13.2")
}
