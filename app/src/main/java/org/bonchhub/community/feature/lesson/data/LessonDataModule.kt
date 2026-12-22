package org.bonchhub.community.feature.lesson.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.lesson.domain.AttendanceRegistry
import dagger.Binds
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LessonDataModule {
    @Binds
    @Singleton
    abstract fun bindAttendanceRegistry(impl: CachedAttendanceRegistry): AttendanceRegistry

    companion object {
        @Provides
        @Singleton
        fun provideLessonApi(@SessionClient retrofit: Retrofit): LessonApi =
            retrofit.create(LessonApi::class.java)

        @Provides
        @Singleton
        fun provideLessonRemoteDataSource(
            mock: Lazy<MockLessonRemoteDataSource>,
            real: Lazy<RetrofitLessonRemoteDataSource>,
        ): LessonRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
    }
}
