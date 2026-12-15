package dev.neo.features.home.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dev.neo.core.data.AppStartTask
import dev.neo.features.home.work.HomeStartTask

@Module
@InstallIn(SingletonComponent::class)
internal abstract class HomeModule {

    @Binds
    @IntoSet
    abstract fun bindStartTask(impl: HomeStartTask): AppStartTask
}
