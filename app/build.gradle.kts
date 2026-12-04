// app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.jeevault.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jeevault.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "8.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Compose UI & Foundation (HorizontalPager, LazyVerticalStaggeredGrid)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Compose Material 3 1.5.0+ (Expressive APIs)
    implementation("androidx.compose.material3:material3:1.5.0-alpha11")
    implementation("androidx.compose.material:material-icons-extended")

    // Real GPU Backdrop Blur (Frosted Glass matching CSS backdrop-filter)
    implementation("dev.chrisbanes.haze:haze:1.6.10")

    // Room (Offline Vault Cache replacing IndexedDB)
    implementation("androidx.room:room-runtime:2.7.0")
    implementation("androidx.room:room-ktx:2.7.0")
    ksp("androidx.room:room-compiler:2.7.0")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.2")

    // OkHttp + Kotlinx Serialization (GitHub Gist + Gemini API)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
}
