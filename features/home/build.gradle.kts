plugins {
    alias(libs.plugins.neo.android.feature)
    alias(libs.plugins.neo.serialization)
}

android {
    namespace = "dev.neo.features.home"
}

dependencies {
    implementation(project(":core:update"))
    implementation(project(":core:widget"))

    implementation(libs.androidx.activity.compose) // permission and settings launchers
    implementation(libs.androidx.core.ktx)
}
