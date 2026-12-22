package org.bonchhub.community.feature.schedule.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.preferences.AccountPreferencesSync
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.schedule.domain.GroupSync
import org.bonchhub.community.feature.schedule.data.remote.MockScheduleChangesRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.MockScheduleRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.RetrofitScheduleChangesRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.RetrofitScheduleRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.ScheduleApi
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangesApi
import org.bonchhub.community.feature.schedule.data.remote.ScheduleChangesRemoteDataSource
import org.bonchhub.community.feature.schedule.data.remote.ScheduleRemoteDataSource
import org.bonchhub.community.feature.schedule.domain.ScheduleRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ScheduleDataModule {
    @Binds
    @Singleton
    abstract fun bindScheduleRepository(impl: ScheduleRepositoryImpl): ScheduleRepository

    companion object {
        @Provides
        @Singleton
        fun provideScheduleApi(@SessionClient retrofit: Retrofit): ScheduleApi =
            retrofit.create(ScheduleApi::class.java)

        @Provides
        @Singleton
        fun provideScheduleChangesApi(@SessionClient retrofit: Retrofit): ScheduleChangesApi =
            retrofit.create(ScheduleChangesApi::class.java)

        @Provides
        @Singleton
        fun provideGroupSync(preferences: AccountPreferencesSync): GroupSync = object : GroupSync {
            override suspend fun push(groupId: String) = preferences.requestSync()
        }

        @Provides
        @Singleton
        fun provideScheduleRemoteDataSource(
            mock: dagger.Lazy<MockScheduleRemoteDataSource>,
            real: dagger.Lazy<RetrofitScheduleRemoteDataSource>,
        ): ScheduleRemoteDataSource =
            if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

        @Provides
        @Singleton
        fun provideScheduleChangesRemoteDataSource(
            mock: dagger.Lazy<MockScheduleChangesRemoteDataSource>,
            real: dagger.Lazy<RetrofitScheduleChangesRemoteDataSource>,
        ): ScheduleChangesRemoteDataSource =
            if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
    }
}
