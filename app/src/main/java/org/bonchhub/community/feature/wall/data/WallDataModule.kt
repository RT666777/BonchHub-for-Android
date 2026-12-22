package org.bonchhub.community.feature.wall.data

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
object WallDataModule {
    @Provides
    @Singleton
    fun provideWallApi(@SessionClient retrofit: Retrofit): WallApi = retrofit.create(WallApi::class.java)

    @Provides
    @Singleton
    fun provideWallRemoteDataSource(
        mock: dagger.Lazy<MockWallRemoteDataSource>,
        real: dagger.Lazy<RetrofitWallRemoteDataSource>,
    ): WallRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
