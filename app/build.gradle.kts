plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Tahap 2: membaca app/google-services.json dan membuat resource
    // konfigurasi Firebase (project ID, app ID, API key) saat build.
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.moneytracker"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.moneytracker"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Tambahan Tahap 1
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Tambahan Tahap 2: Firebase (versi diatur BoM, jadi tanpa nomor versi)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.coroutines.play.services)

    // Tambahan Tahap 3: "Lanjutkan dengan Google" (Credential Manager + Google ID)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // Tambahan Tahap 7: Scan Struk (Firebase AI Logic + App Check; versi diatur BoM)
    implementation(libs.firebase.ai)
    // Play Integrity HANYA untuk build release (app/src/release/.../AppCheckSetup.kt).
    releaseImplementation(libs.firebase.appcheck.playintegrity)
    // Debug provider HANYA untuk build debug: tidak ikut ke APK rilis.
    debugImplementation(libs.firebase.appcheck.debug)

    testImplementation(libs.junit)
    // Tahap 4: menguji TransactionViewModel dengan coroutine & repository palsu
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
