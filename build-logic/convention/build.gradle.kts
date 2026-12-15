plugins {
    `kotlin-dsl`
}

// Every Gradle plugin the project uses is pinned here, through the version catalog.
// The Kotlin plugins also set the Kotlin version AGP's built-in Kotlin compiles with.
dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.kotlin.compose.gradlePlugin)
    implementation(libs.kotlin.serialization.gradlePlugin)
    implementation(libs.ksp.gradlePlugin)
    implementation(libs.hilt.gradlePlugin)
}
