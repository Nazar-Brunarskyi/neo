plugins {
    alias(libs.plugins.neo.android.library)
    alias(libs.plugins.neo.android.compose)
}

android {
    namespace = "dev.neo.core.widget"
}

dependencies {
    // Every widget is written against Glance, so it is part of this module's API.
    api(libs.androidx.glance.appwidget)
}
