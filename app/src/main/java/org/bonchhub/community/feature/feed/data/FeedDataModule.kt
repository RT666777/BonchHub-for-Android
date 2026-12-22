package org.bonchhub.community.feature.feed.data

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
object FeedDataModule {
    @Provides
    @Singleton
    fun provideFeedApi(@SessionClient retrofit: Retrofit): FeedApi = retrofit.create(FeedApi::class.java)

    @Provides
    @Singleton
    fun provideFeedRemoteDataSource(
        mock: dagger.Lazy<MockFeedRemoteDataSource>,
        real: dagger.Lazy<RetrofitFeedRemoteDataSource>,
    ): FeedRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
