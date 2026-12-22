package org.bonchhub.community.feature.groupboard.data

import org.bonchhub.community.core.report.ReportRequest
import org.bonchhub.community.core.report.ReportsRemoteDataSource
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GroupBoardReports @Inject constructor(private val reports: ReportsRemoteDataSource) {
    suspend fun report(
        subject: String,
        description: String,
        postId: Long,
        groupId: Long,
        title: String,
        body: String?,
        authorId: String?,
    ) = reports.create(
        ReportRequest(
            subject = subject,
            description = description,
            locationType = LOCATION_TYPE,
            locationId = postId.toString(),
            metadata = buildJsonObject {
                put("post_id", postId)
                put("group_id", groupId)
                put("post_author", authorId.orEmpty())
                put("post_title", title.take(PREVIEW_LENGTH))
                put("post_text_preview", body.orEmpty().take(PREVIEW_LENGTH))
            },
        ),
    )

    private companion object {
        const val LOCATION_TYPE = "group_post"
        const val PREVIEW_LENGTH = 500
    }
}
