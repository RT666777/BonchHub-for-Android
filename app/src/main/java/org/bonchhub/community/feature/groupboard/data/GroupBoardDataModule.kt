package org.bonchhub.community.feature.groupboard.data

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
object GroupBoardDataModule {
    @Provides
    @Singleton
    fun provideGroupBoardApi(@SessionClient retrofit: Retrofit): GroupBoardApi = retrofit.create(GroupBoardApi::class.java)

    @Provides
    @Singleton
    fun provideGroupBoardRemoteDataSource(
        mock: dagger.Lazy<MockGroupBoardRemoteDataSource>,
        real: dagger.Lazy<RetrofitGroupBoardRemoteDataSource>,
    ): GroupBoardRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
