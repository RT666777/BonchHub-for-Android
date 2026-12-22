package org.bonchhub.community.core.video.data

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.media.MediaClient
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object VideoModule {
    @Provides
    @Singleton
    fun provideVideoUploadApi(@SessionClient client: OkHttpClient, json: Json): VideoUploadApi = Retrofit.Builder()
        .baseUrl(BuildConfig.BASE_URL)
        .client(
            client.newBuilder()
                .writeTimeout(90, TimeUnit.SECONDS)
                .readTimeout(130, TimeUnit.SECONDS)
                .callTimeout(150, TimeUnit.SECONDS)
                .build(),
        )
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(VideoUploadApi::class.java)

    @Provides
    @Singleton
    @VideoClient
    fun provideVideoClient(@MediaClient client: OkHttpClient): OkHttpClient = client.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()
}
