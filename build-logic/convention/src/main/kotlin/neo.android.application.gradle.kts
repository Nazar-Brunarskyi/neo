import java.util.Properties

plugins {
    id("com.android.application")
    id("neo.android.compose")
    id("neo.hilt")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

// The app version lives in one file so the release command can bump it without touching build scripts.
val versionProps = Properties().apply {
    rootProject.file("version.properties").inputStream().use(::load)
}

// One key signs every build, debug and release, so a build installed from the Mac and a build
// downloaded by the app can replace each other. Locally it comes from keystore.properties
// (see scripts/create-signing-key.sh), on CI from environment variables.
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

fun signingValue(property: String, environment: String): String? =
    keystoreProps.getProperty(property) ?: providers.environmentVariable(environment).orNull

val keystorePath = signingValue("storeFile", "NEO_KEYSTORE_FILE")

android {
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 34
        // Self-update without an extra system prompt needs a recent target on Android 17.
        targetSdk = 36
        // -Pneo.versionCode / -Pneo.versionName build a "next" version for a local update test
        // without touching version.properties (see scripts/local-update-test.sh).
        versionCode = providers.gradleProperty("neo.versionCode").orNull?.toInt()
            ?: versionProps.getProperty("versionCode").toInt()
        versionName = providers.gradleProperty("neo.versionName").orNull
            ?: versionProps.getProperty("versionName")
    }

    signingConfigs {
        if (keystorePath != null) {
            create("neo") {
                storeFile = file(keystorePath)
                storePassword = signingValue("storePassword", "NEO_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "NEO_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "NEO_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // Without the key (a fresh checkout) both types fall back to the standard debug key.
        val neoSigning = signingConfigs.findByName("neo") ?: signingConfigs.getByName("debug")
        getByName("debug") { signingConfig = neoSigning }
        getByName("release") {
            signingConfig = neoSigning
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    "implementation"(libs.findLibrary("kotlinx-coroutines-android").get())
    "testImplementation"(libs.findLibrary("junit").get())
    "testImplementation"(libs.findLibrary("kotlinx-coroutines-test").get())
}
