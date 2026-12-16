pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NeO"

include(":app")
include(":core:data")
include(":core:ui")
include(":core:update")
include(":core:widget")

include(":features:home")
include(":features:power")
include(":features:settings")
