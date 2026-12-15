plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Build two versions of the same app with: ./gradlew assembleDebug -PspikeVersion=2
val spikeVersion = (findProperty("spikeVersion") as String?)?.toInt() ?: 1

android {
    namespace = "dev.neo.spike"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.neo.spike"
        minSdk = 34
        // Silent self-update needs a recent target: API 34+ on Android 16, API 35+ on Android 17.
        targetSdk = 36
        versionCode = spikeVersion
        versionName = "spike-$spikeVersion"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
}
