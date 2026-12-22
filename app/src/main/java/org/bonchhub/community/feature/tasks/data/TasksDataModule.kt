package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.BonchHubDatabase
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.tasks.data.local.TasksDao
import org.bonchhub.community.feature.tasks.domain.TaskBadgeSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TasksDataModule {
    @Provides
    @Singleton
    fun provideTasksApi(@SessionClient retrofit: Retrofit): TasksApi = retrofit.create(TasksApi::class.java)

    @Provides
    fun provideTasksDao(database: BonchHubDatabase): TasksDao = database.tasksDao()

    @Provides
    @Singleton
    fun provideTasksRemoteDataSource(
        mock: dagger.Lazy<MockTasksRemoteDataSource>,
        real: dagger.Lazy<RetrofitTasksRemoteDataSource>,
    ): TasksRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class TaskBadgesModule {
    @Binds
    abstract fun bindTaskBadgeSource(impl: TaskBadges): TaskBadgeSource
}
