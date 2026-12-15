// kotlinx.serialization for a module. The Kotlin plugin itself is only reachable through build-logic,
// so modules apply this wrapper instead of the plugin id.
plugins {
    id("org.jetbrains.kotlin.plugin.serialization")
}

val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    "implementation"(libs.findLibrary("kotlinx-serialization-json").get())
}
