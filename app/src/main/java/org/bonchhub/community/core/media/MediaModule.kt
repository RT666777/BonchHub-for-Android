package org.bonchhub.community.core.media

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.crossfade
import org.bonchhub.community.core.network.AuthClient
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import javax.inject.Singleton

private const val IMAGE_DISK_CACHE_BYTES = 24L * 1024 * 1024

private const val MESSENGER_IMAGE_DISK_CACHE_BYTES = 160L * 1024 * 1024

@Module
@InstallIn(SingletonComponent::class)
object MediaModule {
    @Provides
    @Singleton
    @MediaClient
    fun provideMediaClient(@AuthClient client: OkHttpClient): OkHttpClient =
        client.newBuilder()
            .apply { interceptors().clear() }
            .build()

    @Provides
    @Singleton
    fun provideImageLoader(
        @ApplicationContext context: Context,
        @MediaClient client: OkHttpClient,
    ): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, percent = 0.2).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("images").toOkioPath())
                .maxSizeBytes(IMAGE_DISK_CACHE_BYTES)
                .build()
        }
        .crossfade(durationMillis = 120)
        .build()

    @Provides
    @Singleton
    @PrivateImageLoader
    fun providePrivateImageLoader(
        @ApplicationContext context: Context,
        @SessionClient client: OkHttpClient,
    ): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, percent = 0.05).build() }
        .diskCachePolicy(CachePolicy.DISABLED)
        .crossfade(durationMillis = 120)
        .build()

    @Provides
    @Singleton
    @MessengerImageLoader
    fun provideMessengerImageLoader(
        @ApplicationContext context: Context,
        @SessionClient client: OkHttpClient,
    ): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, percent = 0.05).build() }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve("messaging_photos").toOkioPath())
                .maxSizeBytes(MESSENGER_IMAGE_DISK_CACHE_BYTES)
                .build()
        }
        .crossfade(durationMillis = 120)
        .build()
}
