package org.bonchhub.community.feature.awards.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AwardsDataModule {
    @Provides
    @Singleton
    fun provideAwardsApi(@SessionClient retrofit: Retrofit): AwardsApi =
        retrofit.create(AwardsApi::class.java)

    @Provides
    @Singleton
    fun provideAwardsRemoteDataSource(
        mock: dagger.Lazy<MockAwardsRemoteDataSource>,
        real: dagger.Lazy<RetrofitAwardsRemoteDataSource>,
    ): AwardsRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    fun provideAwardStickerPrefetcher(library: AwardStickerLibrary): AwardStickerPrefetcher = library

    @Provides
    @Singleton
    fun provideAwardStickerSource(
        mock: dagger.Lazy<AssetAwardStickerSource>,
        real: dagger.Lazy<HttpAwardStickerSource>,
    ): AwardStickerSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface AwardStickersEntryPoint {
    fun awardStickerLibrary(): AwardStickerLibrary

    fun cardStickerArtwork(): CardStickerArtwork
}
