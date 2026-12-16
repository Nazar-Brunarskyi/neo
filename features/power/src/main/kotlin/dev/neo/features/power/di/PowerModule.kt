package dev.neo.features.power.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.neo.core.data.AppStartTask
import dev.neo.features.power.data.DefaultPowerRepository
import dev.neo.features.power.data.PowerRepository
import dev.neo.features.power.data.PowerStore
import dev.neo.features.power.data.powerStore
import dev.neo.features.power.work.DefaultPowerNotifier
import dev.neo.features.power.work.DefaultPowerSurfaces
import dev.neo.features.power.work.PowerNotifier
import dev.neo.features.power.work.PowerStartTask
import dev.neo.features.power.work.PowerSurfaces
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class PowerModule {

    @Binds
    abstract fun bindRepository(impl: DefaultPowerRepository): PowerRepository

    @Binds
    abstract fun bindSurfaces(impl: DefaultPowerSurfaces): PowerSurfaces

    @Binds
    abstract fun bindNotifier(impl: DefaultPowerNotifier): PowerNotifier

    @Binds
    @IntoSet
    abstract fun bindStartTask(impl: PowerStartTask): AppStartTask

    companion object {
        // One instance per process; the DataStore itself is not exposed through Hilt.
        @Provides
        @Singleton
        fun provideStore(@ApplicationContext context: Context): PowerStore = powerStore(context)
    }
}
