plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

// The Church Drive UI kit, vendored: src/ is a VERBATIM copy of uikit/src in J45PER/church-drive-cards (companion/android/uikit), the real app files, so the
// Entrance panel draws exactly what the Church Drive apps draw. Never edit src/ here: change the original in church-drive-cards and run scripts/sync-uikit.sh.
// Only this build file differs (this project's Gradle catalog and minSdk 24).
android {
    namespace = "com.churchdrive.uikit"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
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

dependencies {
    api(platform(libs.compose.bom))
    api(libs.compose.foundation)
    api(libs.compose.material3)
    api(libs.compose.runtime)
    implementation(libs.lifecycle.runtime.compose)
    api(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
