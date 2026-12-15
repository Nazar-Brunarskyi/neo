plugins {
    alias(libs.plugins.neo.android.library)
    alias(libs.plugins.neo.hilt)
    alias(libs.plugins.neo.serialization)
}

android {
    namespace = "dev.neo.core.update"
}

dependencies {
    implementation(project(":core:data"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler) // needed by @HiltWorker

    testImplementation(libs.ktor.client.mock)
}
