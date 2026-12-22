package org.bonchhub.community.feature.social.data

import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import javax.inject.Inject
import javax.inject.Singleton

interface SocialRemoteDataSource {
    suspend fun summary(userId: String): SocialSummaryDto

    suspend fun perform(userId: String, action: SocialAction): FollowAnswerDto

    suspend fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int): SocialPeoplePageDto

    suspend fun requests(direction: SocialRequestDirection, offset: Int, limit: Int): SocialPeoplePageDto

    suspend fun me(): SocialMeDto

    suspend fun markRequestsSeen(): SocialMeDto
}

@Singleton
class RetrofitSocialRemoteDataSource @Inject constructor(
    private val api: SocialApi,
) : SocialRemoteDataSource {
    override suspend fun summary(userId: String) = api.summary(userId)

    override suspend fun perform(userId: String, action: SocialAction) = when (action) {
        SocialAction.FOLLOW -> api.follow(userId)
        SocialAction.UNFOLLOW -> api.unfollow(userId)
        SocialAction.DISMISS_REQUEST -> api.dismissRequest(userId)
        SocialAction.REMOVE_FOLLOWER -> api.removeFollower(userId)
    }

    override suspend fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int) =
        api.people(userId, kind.wireName, offset = offset, limit = limit)

    override suspend fun requests(direction: SocialRequestDirection, offset: Int, limit: Int) =
        api.requests(direction.wireName, offset = offset, limit = limit)

    override suspend fun me() = api.me()

    override suspend fun markRequestsSeen() = api.markRequestsSeen()
}
