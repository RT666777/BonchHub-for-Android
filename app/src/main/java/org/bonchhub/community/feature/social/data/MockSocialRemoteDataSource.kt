package org.bonchhub.community.feature.social.data

import org.bonchhub.community.core.account.AccountRepository
import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.network.ApiException
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.feed.data.MockFeedSocialGraph
import org.bonchhub.community.feature.feed.data.mockFeedPeople
import org.bonchhub.community.feature.social.domain.SocialAction
import org.bonchhub.community.feature.social.domain.SocialListKind
import org.bonchhub.community.feature.social.domain.SocialRequestDirection
import org.bonchhub.community.feature.wall.data.WallDenialDto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockSocialRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val accounts: AccountRepository,
    private val feedGraph: MockFeedSocialGraph,
    private val clock: AppClock,
) : SocialRemoteDataSource {
    private val mutex = Mutex()
    private var graph: MockSocialGraph? = null
    private var graphViewer: Any? = NeverBuilt

    override suspend fun summary(userId: String): SocialSummaryDto {
        university.simulateNetworkLatency()
        val viewerId = viewerId()
        val summary = graph(viewerId).summary(userId)
        return if (viewerId == null && !summary.isSelf) {
            summary.copy(followDenial = WallDenialDto("sign_in", "Войдите в профиль, чтобы добавлять в друзья."))
        } else {
            summary
        }
    }

    override suspend fun perform(userId: String, action: SocialAction): FollowAnswerDto {
        university.simulateNetworkLatency()
        val viewerId = signedIn()
        if (viewerId == userId) throw ApiException(statusCode = 422, code = "self", serverMessage = "Это ваш профиль.")
        return graph(viewerId).perform(userId, action)
    }

    override suspend fun people(userId: String, kind: SocialListKind, offset: Int, limit: Int): SocialPeoplePageDto {
        university.simulateNetworkLatency()
        return graph(viewerId()).people(userId, kind, offset, limit)
    }

    override suspend fun requests(direction: SocialRequestDirection, offset: Int, limit: Int): SocialPeoplePageDto {
        university.simulateNetworkLatency()
        return graph(signedIn()).requests(direction, offset, limit)
    }

    override suspend fun me(): SocialMeDto {
        university.simulateNetworkLatency()
        return graph(signedIn()).me()
    }

    override suspend fun markRequestsSeen(): SocialMeDto {
        university.simulateNetworkLatency()
        return graph(signedIn()).markRequestsSeen()
    }

    private suspend fun viewerId(): String? = accounts.account.first()?.userId

    private suspend fun signedIn(): String =
        viewerId() ?: throw ApiException(statusCode = 401, serverMessage = "Not authenticated")

    private suspend fun graph(viewerId: String?): MockSocialGraph = mutex.withLock {
        graph?.takeIf { graphViewer == viewerId } ?: build(viewerId).also {
            graph = it
            graphViewer = viewerId
        }
    }

    private suspend fun build(viewerId: String?): MockSocialGraph {
        feedGraph.ensureSeeded(viewerId)
        val catalog = university.catalog()
        val feedPeople = mockFeedPeople(catalog)
        val students = catalog.students
            .filter { it != catalog.demoStudent }
            .map { name ->
                val profile = catalog.studentProfile(name)
                MockSocialPerson(profile.userId, profile.fullName.ifBlank { name }, profile.username)
            }
        val communities = feedPeople.all
            .filter { it.isOfficial }
            .map { MockSocialPerson(it.userId, it.name, it.username, isStudent = false) }
        val feedAuthors = feedPeople.all.mapTo(HashSet()) { it.userId }
        return MockSocialGraph(
            viewerId = viewerId,
            viewerName = catalog.studentProfile(catalog.demoStudent).fullName,
            people = students + communities,
            seeds = students.map { it.userId }.filter { it !in feedAuthors }.take(MOCK_SOCIAL_SEEDS),
            viewerFollows = feedGraph::snapshot,
            setViewerFollows = feedGraph::setFollowing,
            now = clock::instant,
        )
    }

    private object NeverBuilt
}

internal fun demoSocialSeed(userId: String): Int =
    userId.codePoints().toArray().fold(0) { acc, scalar -> (acc * 31 + scalar) and 0xFFFF }
