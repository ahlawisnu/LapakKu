import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

/**
 * Konfigurasi signing (debug & release TERPISAH).
 *
 * Prioritas sumber kredensial:
 *  1. Variabel environment (dipakai CI/GitHub Actions dari Secrets)
 *  2. File signing.properties (lokal, TIDAK di-commit)
 *
 * Bila kredensial release tidak tersedia, build release tetap bisa jalan
 * tetapi menghasilkan APK UNSIGNED (atau memakai debug key bila fallback aktif).
 */
val signingPropsFile = rootProject.file("signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) signingPropsFile.inputStream().use { load(it) }
}

fun signingValue(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

// --- Kredensial DEBUG ---
// Catatan: path relatif di-resolve terhadap ROOT proyek (bukan folder app/).
val debugStoreFile = signingValue("DEBUG_KEYSTORE_PATH", "debug.storeFile")?.let { rootProject.file(it) }
val debugStorePassword = signingValue("DEBUG_KEYSTORE_PASSWORD", "debug.storePassword")
val debugKeyAlias = signingValue("DEBUG_KEY_ALIAS", "debug.keyAlias")
val debugKeyPassword = signingValue("DEBUG_KEY_PASSWORD", "debug.keyPassword")

// --- Kredensial RELEASE ---
val releaseStoreFile = signingValue("RELEASE_KEYSTORE_PATH", "release.storeFile")?.let { rootProject.file(it) }
val releaseStorePassword = signingValue("RELEASE_KEYSTORE_PASSWORD", "release.storePassword")
val releaseKeyAlias = signingValue("RELEASE_KEY_ALIAS", "release.keyAlias")
val releaseKeyPassword = signingValue("RELEASE_KEY_PASSWORD", "release.keyPassword")

val hasDebugSigning = debugStoreFile?.exists() == true &&
        listOf(debugStorePassword, debugKeyAlias, debugKeyPassword).all { !it.isNullOrBlank() }

val hasReleaseSigning = releaseStoreFile?.exists() == true &&
        listOf(releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }

android {
    namespace = "com.lapakku.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lapakku.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.9"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Signing DEBUG terpisah (keystore debug tersendiri)
        if (hasDebugSigning) {
            create("debugConfig") {
                storeFile = debugStoreFile
                storePassword = debugStorePassword
                keyAlias = debugKeyAlias
                keyPassword = debugKeyPassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
        // Signing RELEASE terpisah (keystore release tersendiri)
        if (hasReleaseSigning) {
            create("releaseConfig") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isMinifyEnabled = false
            if (hasDebugSigning) {
                signingConfig = signingConfigs.getByName("debugConfig")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("releaseConfig")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

/**
 * Task bantu: tampilkan status konfigurasi signing agar mudah diaudit.
 */
tasks.register("signingInfo") {
    doLast {
        println("=== Konfigurasi Signing LapakKu ===")
        println("Debug   signing: ${if (hasDebugSigning) "AKTIF  (${debugStoreFile?.name}, alias=${debugKeyAlias})" else "TIDAK AKTIF (pakai default Android debug key)"}")
        println("Release signing: ${if (hasReleaseSigning) "AKTIF  (${releaseStoreFile?.name}, alias=${releaseKeyAlias})" else "TIDAK AKTIF (APK akan unsigned)"}")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
}
