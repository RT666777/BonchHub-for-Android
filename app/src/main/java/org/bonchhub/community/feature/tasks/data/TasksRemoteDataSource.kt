package org.bonchhub.community.feature.tasks.data

import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.ratelimit.isShownAsRateLimitAlert
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface TasksRemoteDataSource {
    val isLive: Boolean

    suspend fun snapshot(since: Long?): TaskSnapshotDto
    suspend fun create(body: JsonObject): TaskDto
    suspend fun update(serverId: Long, body: JsonObject): TaskDto

    suspend fun delete(serverId: Long): List<TaskDto>
}

@Singleton
class RetrofitTasksRemoteDataSource @Inject constructor(
    private val api: TasksApi,
) : TasksRemoteDataSource {
    override val isLive: Boolean = true

    override suspend fun snapshot(since: Long?) = call { api.snapshot(since) }

    override suspend fun create(body: JsonObject) = call { api.create(body) }

    override suspend fun update(serverId: Long, body: JsonObject) = call { api.update(serverId, body) }

    override suspend fun delete(serverId: Long) = call { api.delete(serverId).deleted }

    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        throw tasksFailure(error)
    }
}

sealed class TasksException(message: String? = null, cause: Throwable? = null) : Exception(message, cause) {
    class SignInRequired : TasksException()
    class NotFound : TasksException()
    class Refused(val code: String, val serverMessage: String?) : TasksException(serverMessage)
    class Unavailable(cause: Throwable? = null) : TasksException(cause = cause)

    val isPermanent: Boolean get() = this is NotFound || this is Refused
}

internal fun tasksFailure(error: Exception): Exception = when {
    error is TasksException -> error
    error.isShownAsRateLimitAlert -> TasksException.Unavailable(error)
    error is ApiException -> {
        val code = error.code
        when {
            code == "task_not_found" -> TasksException.NotFound()
            code != null && !error.serverMessage.isNullOrBlank() -> TasksException.Refused(code, error.serverMessage)
            error.statusCode == 401 -> TasksException.SignInRequired()
            error.statusCode == 404 -> TasksException.NotFound()
            error.statusCode in 400..499 && error.statusCode != 408 && error.statusCode != 429 ->
                TasksException.Refused("http_${error.statusCode}", null)
            else -> TasksException.Unavailable(error)
        }
    }
    error is IOException || error is SerializationException || error is IllegalArgumentException ->
        TasksException.Unavailable(error)
    else -> TasksException.Unavailable(error)
}
