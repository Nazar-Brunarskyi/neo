// Apply after an Android plugin: the Hilt plugin refuses a project that has none.
plugins {
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
val kotlinVersion = libs.findVersion("kotlin").get().requiredVersion

// Hilt 2.61 ships a Kotlin metadata reader that stops at Kotlin 2.4 and fails on classes compiled by 2.5
// ("Provided Metadata instance has version 2.5.0"). The reader is an ordinary dependency of the
// annotation processor, so it is raised to the compiler's version. Drop this once Hilt catches up.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion(kotlinVersion)
            because("Hilt's bundled metadata reader is older than the Kotlin compiler in use")
        }
    }
}

dependencies {
    "implementation"(libs.findLibrary("hilt-android").get())
    "ksp"(libs.findLibrary("hilt-compiler").get())
}
