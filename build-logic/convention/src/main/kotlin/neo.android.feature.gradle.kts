// A feature module: Android library + Compose + Hilt, wired to the shared core modules.
plugins {
    id("neo.android.library")
    id("neo.android.compose")
    id("neo.hilt")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    "implementation"(project(":core:ui"))
    "implementation"(project(":core:data"))
    "implementation"(libs.findLibrary("androidx-lifecycle-runtime-compose").get())
    "implementation"(libs.findLibrary("androidx-lifecycle-viewmodel-compose").get())
    "implementation"(libs.findLibrary("androidx-hilt-lifecycle-viewmodel-compose").get())
    "implementation"(libs.findLibrary("androidx-navigation3-runtime").get())
}
