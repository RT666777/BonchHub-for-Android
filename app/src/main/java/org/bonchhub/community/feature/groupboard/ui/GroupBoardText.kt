package org.bonchhub.community.feature.groupboard.ui

import android.content.res.Resources
import org.bonchhub.community.R
import org.bonchhub.community.feature.groupboard.domain.GroupAttachment
import org.bonchhub.community.feature.groupboard.domain.GroupPost
import org.bonchhub.community.feature.groupboard.domain.GroupRole
import org.bonchhub.community.feature.tasks.domain.TaskShared

object GroupBoardText {
    fun role(resources: Resources, role: String?): String = resources.getString(
        if (role == GroupRole.ASSISTANT) R.string.group_board_role_assistant else R.string.group_board_role_starosta,
    )

    fun headerName(resources: Resources, post: GroupPost): String = when {
        post.isMine -> resources.getString(R.string.group_board_me)
        else -> post.author?.name?.takeIf(String::isNotBlank) ?: role(resources, post.author?.role)
    }

    fun sharedCaption(resources: Resources, shared: TaskShared, isMine: Boolean = false): String = buildList {
        add(
            resources.getString(
                when {
                    isMine -> R.string.group_board_from_you
                    shared.authorRole == GroupRole.ASSISTANT -> R.string.group_board_from_assistant
                    else -> R.string.group_board_from_starosta
                },
            ),
        )
        shared.subgroup?.let { add(resources.getString(R.string.group_board_subgroup_line, it).lowercase()) }
        addAll(attachmentWords(resources, shared.attachments))
    }.joinToString(resources.getString(R.string.group_board_meta_separator))

    fun attachmentWords(resources: Resources, attachments: List<GroupAttachment>): List<String> = buildList {
        val photos = attachments.count(GroupAttachment::isPhoto)
        val files = attachments.size - photos
        if (photos > 0) add(resources.getString(R.string.group_board_photos, photos))
        if (files > 0) add(resources.getQuantityString(R.plurals.group_board_files, files, files))
    }

    fun audience(resources: Resources, memberCount: Int, subgroup: Int): String {
        if (subgroup != 0) return resources.getString(R.string.group_board_audience_subgroup_line, subgroup)
        val count = (memberCount - 1).coerceAtLeast(0)
        return resources.getQuantityString(R.plurals.group_board_audience, count, count)
    }

    fun audienceChoice(resources: Resources, subgroup: Int): String =
        if (subgroup == 0) {
            resources.getString(R.string.group_board_audience_all)
        } else {
            resources.getString(R.string.group_board_audience_subgroup, subgroup)
        }
}
