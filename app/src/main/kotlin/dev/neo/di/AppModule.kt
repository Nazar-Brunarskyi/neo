package dev.neo.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.neo.BuildConfig
import dev.neo.core.update.UpdateConfig

@Module
@InstallIn(SingletonComponent::class)
internal object AppModule {

    // Only the app module knows its own version and where its releases live.
    @Provides
    fun provideUpdateConfig(): UpdateConfig = UpdateConfig(
        feedUrl = BuildConfig.UPDATE_FEED_URL,
        versionCode = BuildConfig.VERSION_CODE,
        versionName = BuildConfig.VERSION_NAME
    )
}
