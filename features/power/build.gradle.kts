plugins {
    alias(libs.plugins.neo.android.feature)
    alias(libs.plugins.neo.serialization)
}

android {
    namespace = "dev.neo.features.power"
}

dependencies {
    implementation(project(":core:widget"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.ktor.client.mock)
}
