plugins {
    alias(libs.plugins.neo.android.application)
}

android {
    namespace = "dev.neo"

    defaultConfig {
        applicationId = "dev.neo"

        // Where the app looks for update.json; empty means "updates are not set up yet".
        val updateFeedUrl = providers.gradleProperty("neo.updateFeedUrl").getOrElse("")
        buildConfigField("String", "UPDATE_FEED_URL", "\"$updateFeedUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":core:update"))
    implementation(project(":features:home"))
    implementation(project(":features:power"))
    implementation(project(":features:settings"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.hilt.work)
}
