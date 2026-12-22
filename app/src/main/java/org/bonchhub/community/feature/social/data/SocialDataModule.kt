package org.bonchhub.community.feature.social.data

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
object SocialDataModule {
    @Provides
    @Singleton
    fun provideSocialApi(@SessionClient retrofit: Retrofit): SocialApi = retrofit.create(SocialApi::class.java)

    @Provides
    @Singleton
    fun provideSocialRemoteDataSource(
        mock: dagger.Lazy<MockSocialRemoteDataSource>,
        real: dagger.Lazy<RetrofitSocialRemoteDataSource>,
    ): SocialRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
