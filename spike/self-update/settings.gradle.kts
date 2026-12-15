// THROWAWAY SPIKE: proves that an app can silently update itself on the Galaxy S24 Ultra.
// Not the real NeO project structure.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "neo-spike-self-update"
include(":app")
