package org.bonchhub.community.feature.diary.data

import org.bonchhub.community.core.lkdirect.LkAccess
import org.bonchhub.community.core.lkdirect.LkDirectCabinet
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import javax.inject.Inject
import javax.inject.Singleton

interface DiaryApi {
    @POST("get_journal")
    suspend fun journal(@Body request: JournalRequest): JournalResponse
}

@Serializable
data class JournalRequest(
    @SerialName("userId") val userId: String,
)

@Serializable
data class JournalResponse(
    val status: String = "",
    val data: List<JournalEntryDto> = emptyList(),
    @SerialName("is_cached") val isCached: Boolean? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@Singleton
class RetrofitDiaryRemoteDataSource @Inject constructor(
    private val api: DiaryApi,
    private val access: LkAccess,
    private val cabinet: LkDirectCabinet,
) : DiaryRemoteDataSource {
    override suspend fun fetchJournal(userId: String): JournalDto {
        val response = access.perform(
            resource = "journal",
            server = { api.journal(JournalRequest(userId)) },
            phone = { credentials ->
                JournalResponse(
                    status = "success",
                    data = cabinet.journal(credentials).map { JournalEntryDto(it.date, it.subject, it.mark) },
                    isCached = false,
                )
            },
            isStale = { access.isStale(it.isCached, it.updatedAt) },
        )
        return JournalDto(entries = response.data)
    }
}
