package dev.neo.features.power.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.neo.features.power.data.DefaultPowerRepository
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.data.PowerStore
import dev.neo.features.power.data.powerStore
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PowerModule {

    @Binds
    abstract fun bindRepository(impl: DefaultPowerRepository): PowerRepository

    companion object {
        // One instance per process; the DataStore itself is not exposed through Hilt.
        @Provides
        @Singleton
        fun provideStore(@ApplicationContext context: Context): PowerStore = powerStore(context)
    }
}
