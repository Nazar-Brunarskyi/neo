package dev.neo.core.update.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.neo.core.data.AppStartTask
import dev.neo.core.data.IoDispatcher
import dev.neo.core.update.ApkDownloader
import dev.neo.core.update.DefaultUpdateRepository
import dev.neo.core.update.InstallResultSink
import dev.neo.core.update.PackageSessionInstaller
import dev.neo.core.update.SessionInstaller
import dev.neo.core.update.UpdateAnnouncer
import dev.neo.core.update.UpdateConfig
import dev.neo.core.update.UpdateFeed
import dev.neo.core.update.UpdateNotifier
import dev.neo.core.update.UpdateRepository
import dev.neo.core.update.UpdateSettings
import dev.neo.core.update.UpdateStartTask
import dev.neo.core.update.VersionTracker
import dev.neo.core.update.updateSettings
import io.ktor.client.HttpClient
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json

@Module
@InstallIn(SingletonComponent::class)
internal abstract class UpdateModule {

    @Binds
    abstract fun bindRepository(impl: DefaultUpdateRepository): UpdateRepository

    @Binds
    abstract fun bindInstallResultSink(impl: DefaultUpdateRepository): InstallResultSink

    @Binds
    abstract fun bindSessionInstaller(impl: PackageSessionInstaller): SessionInstaller

    @Binds
    abstract fun bindAnnouncer(impl: UpdateNotifier): UpdateAnnouncer

    @Binds
    @IntoSet
    abstract fun bindStartTask(impl: UpdateStartTask): AppStartTask

    companion object {
        // One instance per process: two DataStore objects on the same file throw.
        @Provides
        @Singleton
        fun provideSettings(@ApplicationContext context: Context): UpdateSettings = updateSettings(context)

        @Provides
        fun provideFeed(client: HttpClient, json: Json, config: UpdateConfig): UpdateFeed =
            UpdateFeed(client, json, config.feedUrl)

        @Provides
        fun provideDownloader(
            client: HttpClient,
            @ApplicationContext context: Context,
            @IoDispatcher ioDispatcher: CoroutineDispatcher
        ): ApkDownloader = ApkDownloader(client, File(context.cacheDir, "update"), ioDispatcher)

        @Provides
        fun provideVersionTracker(settings: UpdateSettings, config: UpdateConfig): VersionTracker =
            VersionTracker(settings, config.versionName)
    }
}
