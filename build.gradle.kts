// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // Tahap 2: plugin Google Services didaftarkan di sini (apply false),
    // lalu benar-benar dipasang di app/build.gradle.kts.
    alias(libs.plugins.google.services) apply false
}
