plugins {
    alias(libs.plugins.neo.android.feature)
    alias(libs.plugins.neo.serialization)
}

android {
    namespace = "dev.neo.features.settings"
}

dependencies {
    implementation(project(":core:update"))

    implementation(libs.androidx.activity.compose) // install-permission and settings launchers
    implementation(libs.androidx.core.ktx)
}
