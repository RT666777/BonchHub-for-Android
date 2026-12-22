package org.bonchhub.community.feature.navigator.data

import android.content.Context
import android.util.AtomicFile
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.coroutines.IoDispatcher
import org.bonchhub.community.core.network.AuthClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Query
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

internal const val OVERLAY_CAMPUS = "b22"

interface NavigatorApi {
    @GET("navigator/overlay")
    suspend fun overlay(
        @Query("campus") campus: String,
        @Header("If-None-Match") etag: String?,
    ): Response<ResponseBody>
}

sealed interface OverlayFetch {
    data object NotModified : OverlayFetch

    data class Updated(val document: String, val etag: String?) : OverlayFetch
}

interface NavigatorOverlayRemoteDataSource {
    suspend fun fetch(etag: String?): OverlayFetch
}

@Singleton
class RetrofitNavigatorOverlayRemoteDataSource @Inject constructor(
    private val api: NavigatorApi,
) : NavigatorOverlayRemoteDataSource {
    override suspend fun fetch(etag: String?): OverlayFetch {
        val response = api.overlay(OVERLAY_CAMPUS, etag?.takeIf(String::isNotEmpty))
        if (response.code() == HTTP_NOT_MODIFIED) return OverlayFetch.NotModified
        val body = response.body() ?: throw IOException("Оверлей навигатора пришёл без тела (${response.code()}).")
        if (body.contentLength() > MAXIMUM_BYTES) throw IOException("Оверлей навигатора слишком велик.")
        val document = body.string()
        if (document.length > MAXIMUM_BYTES) throw IOException("Оверлей навигатора слишком велик.")
        return OverlayFetch.Updated(document = document, etag = response.headers()["ETag"])
    }

    private companion object {
        const val HTTP_NOT_MODIFIED = 304
        const val MAXIMUM_BYTES = 4L * 1024 * 1024
    }
}

@Singleton
class MockNavigatorOverlayRemoteDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) : NavigatorOverlayRemoteDataSource {
    override suspend fun fetch(etag: String?): OverlayFetch = withContext(io) {
        if (etag == MOCK_ETAG) return@withContext OverlayFetch.NotModified
        val document = try {
            context.assets.open(MOCK_ASSET).bufferedReader().use { it.readText() }
        } catch (_: FileNotFoundException) {
            return@withContext OverlayFetch.NotModified
        }
        OverlayFetch.Updated(document, MOCK_ETAG)
    }

    private companion object {
        const val MOCK_ASSET = "mock/navigator_overlay.json"
        const val MOCK_ETAG = "\"mock\""
    }
}

@Singleton
class NavigatorOverlayStore @Inject constructor(
    @ApplicationContext context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    class Stored(val document: String, val etag: String?)

    private val directory = File(context.noBackupFilesDir, "navigator")
    private val documentFile = AtomicFile(File(directory, "overlay-$OVERLAY_CAMPUS.json"))
    private val etagFile = AtomicFile(File(directory, "overlay-$OVERLAY_CAMPUS.etag"))

    suspend fun load(): Stored? = withContext(io) {
        runCatching {
            val document = documentFile.readFully().decodeToString()
            val etag = runCatching { etagFile.readFully().decodeToString() }.getOrNull()
            Stored(document, etag?.takeIf(String::isNotEmpty))
        }.getOrNull()
    }

    suspend fun save(stored: Stored) = withContext(io) {
        runCatching {
            directory.mkdirs()
            documentFile.write(stored.document.encodeToByteArray())
            etagFile.write(stored.etag.orEmpty().encodeToByteArray())
        }
    }

    private fun AtomicFile.write(bytes: ByteArray) {
        val stream = startWrite()
        try {
            stream.write(bytes)
            finishWrite(stream)
        } catch (error: IOException) {
            failWrite(stream)
            throw error
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object NavigatorDataModule {
    @Provides
    @Singleton
    fun provideNavigatorApi(@AuthClient retrofit: Retrofit): NavigatorApi =
        retrofit.create(NavigatorApi::class.java)

    @Provides
    @Singleton
    fun provideOverlayRemoteDataSource(
        mock: dagger.Lazy<MockNavigatorOverlayRemoteDataSource>,
        real: dagger.Lazy<RetrofitNavigatorOverlayRemoteDataSource>,
    ): NavigatorOverlayRemoteDataSource =
        if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
