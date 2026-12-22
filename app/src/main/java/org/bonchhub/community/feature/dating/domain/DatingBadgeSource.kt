package org.bonchhub.community.feature.dating.domain

import kotlinx.coroutines.flow.Flow

interface DatingBadgeSource {
    fun observeUnseenLikes(): Flow<Int>
}
