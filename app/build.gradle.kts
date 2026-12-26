plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionYtdlAndroid = "0.18.1"

android {
    namespace = "pe.juancnr.ytdownloader"
    compileSdk = 35

    defaultConfig {
        applicationId = "pe.juancnr.ytdownloader"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1) + 310
        versionName = "4.1." + (System.getenv("GITHUB_RUN_NUMBER") ?: "0")

        // El Xiaomi 12 es ARM64: solo empaquetamos esa arquitectura (APK más liviano).
        // -Pemulador compila para el emulador x86_64 donde se hacen las pruebas.
        ndk { abiFilters += if (project.hasProperty("emulador")) listOf("x86_64") else listOf("arm64-v8a") }
    }

    signingConfigs {
        create("fija") {
            // Firma fija: permite instalar cada build nueva encima de la anterior
            storeFile = rootProject.file("firma/yt-downloader.keystore")
            storePassword = "ytdownloader"
            keyAlias = "ytdownloader"
            keyPassword = "ytdownloader"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fija")
        }
        debug {
            signingConfig = signingConfigs.getByName("fija")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { compose = true }

    packaging {
        jniLibs {
            // yt-dlp, Python, ffmpeg y QuickJS se ejecutan desde nativeLibraryDir
            useLegacyPackaging = true
            pickFirsts += listOf("**/libqjs.so")
        }
        resources {
            excludes += listOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }
}

dependencies {
    implementation("io.github.junkfood02.youtubedl-android:library:$versionYtdlAndroid")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$versionYtdlAndroid")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
