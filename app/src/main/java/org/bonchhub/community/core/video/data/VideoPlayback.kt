package org.bonchhub.community.core.video.data

import android.content.Context
import androidx.core.net.toUri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class VideoClient

private const val VIDEO_CACHE_BYTES = 256L * 1024 * 1024

private const val COPY_BUFFER = 256 * 1024

@OptIn(UnstableApi::class)
@Singleton
class VideoPlayback @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:VideoClient private val client: OkHttpClient,
) {
    private val cache by lazy {
        SimpleCache(
            File(context.cacheDir, "video_cache"),
            LeastRecentlyUsedCacheEvictor(VIDEO_CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    private val dataSourceFactory by lazy {
        val upstream = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(client))
        CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheKeyFactory { spec ->
                spec.key ?: spec.uri.buildUpon().clearQuery().build().toString()
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private val mediaSourceFactory by lazy {
        DefaultMediaSourceFactory(context).setDataSourceFactory(dataSourceFactory)
    }

    fun copy(uri: String, output: OutputStream) {
        DataSourceInputStream(dataSourceFactory.createDataSource(), DataSpec(uri.toUri())).use { input ->
            input.copyTo(output, COPY_BUFFER)
        }
    }

    fun viewerPlayer(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
             true,
        )
        .setHandleAudioBecomingNoisy(true)
        .build()

    fun tilePlayer(): ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(AudioAttributes.DEFAULT,  false)
        .build()
        .apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
        }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface VideoPlaybackEntryPoint {
    fun videoPlayback(): VideoPlayback
}

fun Context.videoPlayback(): VideoPlayback =
    EntryPointAccessors.fromApplication(applicationContext, VideoPlaybackEntryPoint::class.java).videoPlayback()
