package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface GroupBoardRemoteDataSource {
    val isLive: Boolean

    suspend fun overview(): GroupOverviewDto
    suspend fun posts(since: Long?, groupId: Long?): GroupPostsSnapshotDto
    suspend fun lessonHomework(date: String, pairNumber: String): List<GroupPostDto>
    suspend fun create(body: JsonObject): GroupPostDto
    suspend fun update(postId: Long, body: JsonObject): GroupPostDto
    suspend fun delete(postId: Long)
    suspend fun resolve(postId: Long, body: JsonObject): GroupPostDto
    suspend fun markRead(ids: List<Long>)
    suspend fun restore(postId: Long): GroupPostDto
    suspend fun setSubgroup(subgroup: Int?): GroupOverviewDto
    suspend fun members(): List<GroupMemberDto>
    suspend fun setAssistant(userId: String, isAssistant: Boolean): GroupOverviewDto
    suspend fun upload(bytes: ByteArray, fileName: String, mimeType: String): GroupAttachmentDto
}

@Singleton
class RetrofitGroupBoardRemoteDataSource @Inject constructor(
    private val api: GroupBoardApi,
) : GroupBoardRemoteDataSource {
    override val isLive: Boolean = true

    override suspend fun overview() = call { api.overview() }

    override suspend fun posts(since: Long?, groupId: Long?) = call { api.posts(since, groupId) }

    override suspend fun lessonHomework(date: String, pairNumber: String) =
        call { api.lessonHomework(date, pairNumber).posts }

    override suspend fun create(body: JsonObject) = call { api.create(body) }

    override suspend fun update(postId: Long, body: JsonObject) = call { api.update(postId, body) }

    override suspend fun delete(postId: Long) = call { api.delete(postId) }

    override suspend fun resolve(postId: Long, body: JsonObject) = call { api.resolve(postId, body) }

    override suspend fun markRead(ids: List<Long>) = call { api.markRead(GroupReadRequest(ids)) }

    override suspend fun restore(postId: Long) = call { api.restore(postId) }

    override suspend fun setSubgroup(subgroup: Int?) = call { api.setSubgroup(GroupSubgroupRequest(subgroup ?: 0)) }

    override suspend fun members() = call { api.members().members }

    override suspend fun setAssistant(userId: String, isAssistant: Boolean) = call {
        if (isAssistant) api.addAssistant(userId) else api.removeAssistant(userId)
    }

    override suspend fun upload(bytes: ByteArray, fileName: String, mimeType: String) = call {
        val part = MultipartBody.Part.createFormData(
            name = "file",
            filename = "upload",
            body = bytes.toRequestBody(mimeType.toMediaTypeOrNull()),
        )
        api.upload(part, fileName.toRequestBody(PlainText))
    }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw groupBoardFailure(error)
    }

    private companion object {
        val PlainText = "text/plain; charset=utf-8".toMediaTypeOrNull()
    }
}

sealed class GroupBoardException(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class SignInRequired : GroupBoardException()
    class NotFound : GroupBoardException()
    class Refused(val code: String, val serverMessage: String?) : GroupBoardException(serverMessage)
    class Unavailable(cause: Throwable? = null) : GroupBoardException(cause = cause)

    val isPermanent: Boolean get() = this is NotFound || this is Refused
}

internal fun groupBoardFailure(error: Exception): Exception = when {
    error is GroupBoardException -> error
    error.isShownAsRateLimitAlert -> error
    error is ApiException -> {
        val code = error.code
        when {
            code == "post_not_found" -> GroupBoardException.NotFound()
            code != null && !error.serverMessage.isNullOrBlank() -> GroupBoardException.Refused(code, error.serverMessage)
            error.statusCode == 401 -> GroupBoardException.SignInRequired()
            error.statusCode == 404 -> GroupBoardException.NotFound()
            error.statusCode == 413 -> GroupBoardException.Refused("file_too_large", null)
            error.statusCode in 400..499 && error.statusCode != 408 && error.statusCode != 429 ->
                GroupBoardException.Refused("http_${error.statusCode}", null)
            else -> GroupBoardException.Unavailable(error)
        }
    }
    error is IOException || error is SerializationException || error is IllegalArgumentException ->
        GroupBoardException.Unavailable(error)
    else -> GroupBoardException.Unavailable(error)
}
