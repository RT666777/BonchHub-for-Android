package org.bonchhub.community.feature.dating.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatingDataModule {
    @Provides
    @Singleton
    fun provideDatingApi(@SessionClient retrofit: Retrofit): DatingApi = retrofit.create(DatingApi::class.java)

    @Provides
    @Singleton
    fun provideDatingRemoteDataSource(
        mock: dagger.Lazy<MockDatingRemoteDataSource>,
        real: dagger.Lazy<RetrofitDatingRemoteDataSource>,
    ): DatingRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
