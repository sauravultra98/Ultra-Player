plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The What's New card in About shows the newest three versions of CHANGELOG.md.
val whatsNew: String = rootProject.file("CHANGELOG.md").readText()
    .split(Regex("(?m)^## ")).drop(1).take(3)
    .joinToString("\n\n") { it.trim().replace(Regex("(?m)^- "), "• ") }

android {
    namespace = "com.sauravultra.ultramx"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sauravultra.ultramx"
        minSdk = 26
        targetSdk = 35
        versionCode = 302
        versionName = "1.31.7"

        buildConfigField("String", "OTA_URL", "\"https://github.com/sauravultra98/Ultra-Player/releases/latest/download/update.json\"")
        buildConfigField("String", "GITHUB_REPO", "\"sauravultra98/Ultra-Player\"")
        buildConfigField(
            "String", "WHATS_NEW",
            "\"" + whatsNew.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + "\""
        )
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("RELEASE_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank() && file(ksPath).exists()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("RELEASE_STORE_PASSWORD") ?: "ultramx123"
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "ultramx"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: "ultramx123"
            } else {
                val debugCfg = signingConfigs.getByName("debug")
                storeFile = debugCfg.storeFile
                storePassword = debugCfg.storePassword
                keyAlias = debugCfg.keyAlias
                keyPassword = debugCfg.keyPassword
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.media3.common.util.UnstableApi")
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("androidx.dynamicanimation:dynamicanimation-ktx:1.0.0-alpha03")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    val media3Version = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")
}
