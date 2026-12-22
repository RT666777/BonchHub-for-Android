package org.bonchhub.community.feature.messenger.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.database.BonchHubDatabase
import org.bonchhub.community.core.database.cache.DocumentCache
import org.bonchhub.community.core.database.cache.DocumentSection
import org.bonchhub.community.core.network.AuthClient
import org.bonchhub.community.core.network.SessionClient
import org.bonchhub.community.feature.messenger.data.local.MessengerDao
import org.bonchhub.community.feature.messenger.data.mock.MockMessengerRealtime
import org.bonchhub.community.feature.messenger.data.mock.MockRealtimeTopics
import org.bonchhub.community.feature.messenger.data.mock.MockMessengerRemoteDataSource
import org.bonchhub.community.feature.messenger.data.realtime.MessengerRealtime
import org.bonchhub.community.feature.messenger.data.realtime.RealtimeTopics
import org.bonchhub.community.feature.messenger.data.realtime.MessengerSocket
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlin.time.Duration.Companion.minutes

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MessengerSocketClient

@Module
@InstallIn(SingletonComponent::class)
object MessengerDataModule {
    @Provides
    fun provideMessengerDao(database: BonchHubDatabase): MessengerDao = database.messengerDao()

    @Provides
    @Singleton
    fun provideMessengerApi(@SessionClient retrofit: Retrofit): MessengerApi =
        retrofit.create(MessengerApi::class.java)

    @Provides
    @Singleton
    @MessengerSocketClient
    fun provideMessengerSocketClient(@AuthClient client: OkHttpClient): OkHttpClient =
        client.newBuilder()
            .apply { interceptors().clear() }
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()

    @Provides
    @Singleton
    fun provideMessengerRemoteDataSource(
        mock: Lazy<MockMessengerRemoteDataSource>,
        real: Lazy<RetrofitMessengerRemoteDataSource>,
    ): MessengerRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    @Singleton
    fun provideMessengerRealtime(
        mock: Lazy<MockMessengerRealtime>,
        real: Lazy<MessengerSocket>,
    ): MessengerRealtime = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    @Singleton
    fun provideRealtimeTopics(
        mock: Lazy<MockRealtimeTopics>,
        real: Lazy<MessengerSocket>,
    ): RealtimeTopics = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()

    @Provides
    @Singleton
    fun provideMessengerRelationsSection(
        cache: DocumentCache,
        remote: MessengerRemoteDataSource,
    ): DocumentSection<MessengerRelationsDto, MessengerRelations> = DocumentSection(
        cache = cache,
        serializer = MessengerRelationsDto.serializer(),
        keyPrefix = "messenger_relations",
        freshness = 30.minutes,
        fetch = {
            MessengerRelationsDto(
                blocked = remote.blockedUserIds().toList(),
                muted = remote.mutedUserIds().toList(),
            )
        },
        toDomain = MessengerRelationsDto::toDomain,
    )
}
