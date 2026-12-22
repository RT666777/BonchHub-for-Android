package org.bonchhub.community.core.report

import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.SessionClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import retrofit2.Retrofit
import retrofit2.http.Body
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class ReportRequest(
    val subject: String,
    val description: String,
    @SerialName("location_type") val locationType: String,
    @SerialName("location_id") val locationId: String?,
    val metadata: JsonObject?,
)

interface ReportsApi {
    @POST("reports/create")
    suspend fun create(@Body request: ReportRequest)
}

interface ReportsRemoteDataSource {
    suspend fun create(request: ReportRequest)
}

@Singleton
class RetrofitReportsRemoteDataSource @Inject constructor(private val api: ReportsApi) : ReportsRemoteDataSource {
    override suspend fun create(request: ReportRequest) = api.create(request)
}

@Singleton
class MockReportsRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
) : ReportsRemoteDataSource {
    override suspend fun create(request: ReportRequest) = university.simulateNetworkLatency()
}

@Module
@InstallIn(SingletonComponent::class)
object ReportsModule {
    @Provides
    @Singleton
    fun provideReportsApi(@SessionClient retrofit: Retrofit): ReportsApi = retrofit.create(ReportsApi::class.java)

    @Provides
    @Singleton
    fun provideReportsRemoteDataSource(
        mock: dagger.Lazy<MockReportsRemoteDataSource>,
        real: dagger.Lazy<RetrofitReportsRemoteDataSource>,
    ): ReportsRemoteDataSource = if (BuildConfig.USE_MOCK_DATA) mock.get() else real.get()
}
