plugins {
    alias(libs.plugins.neo.android.library)
    alias(libs.plugins.neo.hilt)
    alias(libs.plugins.neo.serialization)
}

android {
    namespace = "dev.neo.core.data"
}

dependencies {
    // Features call HttpClient and Json directly, so both are part of this module's API.
    api(libs.ktor.client.core)
    api(libs.kotlinx.serialization.json)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)

    testImplementation(libs.ktor.client.mock)
}
