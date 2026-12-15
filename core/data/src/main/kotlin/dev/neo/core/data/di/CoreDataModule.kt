package dev.neo.core.data.di

import android.util.Log
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import dev.neo.core.data.AppStartTask
import dev.neo.core.data.ApplicationScope
import dev.neo.core.data.IoDispatcher
import dev.neo.core.data.NeoJson
import dev.neo.core.data.neoApplicationScope
import dev.neo.core.data.neoHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json

@Module
@InstallIn(SingletonComponent::class)
internal object CoreDataModule {

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        neoApplicationScope { error -> Log.e("NeoApplication", "Background job failed", error) }

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun provideJson(): Json = NeoJson

    @Provides
    @Singleton
    fun provideHttpClient(json: Json): HttpClient = neoHttpClient(OkHttp.create(), json)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class AppStartModule {

    // Declares the set so the app starts even when no module contributes a task.
    @Multibinds
    abstract fun appStartTasks(): Set<AppStartTask>
}
