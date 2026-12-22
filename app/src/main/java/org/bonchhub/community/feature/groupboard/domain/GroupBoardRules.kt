package org.bonchhub.community.feature.groupboard.domain

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.tasks.domain.TaskLessonLink
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object GroupBoardRules {
    fun bannerAnnouncements(posts: Collection<GroupPost>, now: Instant): List<GroupPost> = posts
        .filter { it.isAnnouncement && it.isPublished && !it.isRead && !it.isMine && it.isActive(now) }
        .sortedWith(
            compareByDescending<GroupPost> { it.isImportant }
                .thenBy { it.createdAt }
                .thenBy { it.id },
        )

    fun menuBadge(posts: Collection<GroupPost>, isStaff: Boolean, now: Instant): GroupMenuBadge = GroupMenuBadge(
        unread = bannerAnnouncements(posts, now).size,
        proposals = if (isStaff) posts.count { it.status == GroupPostStatus.PROPOSED } else 0,
    )

    fun defaultExpiry(lesson: TaskLessonLink?, now: Instant, zone: ZoneId = UniversityZone): Instant {
        val day = lesson?.day ?: now.atZone(zone).toLocalDate().plusDays(DEFAULT_EXPIRY_DAYS)
        val endOfDay = day.atTime(LAST_MINUTE).atZone(zone).toInstant()
        return maxOf(endOfDay, now.plus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MINUTES))
    }

    fun announcementHistory(posts: Collection<GroupPost>): List<GroupPost> = posts
        .filter { it.isAnnouncement && it.isPublished }
        .sortedWith(NewestFirst)

    fun proposals(posts: Collection<GroupPost>): List<GroupPost> =
        posts.filter { it.status == GroupPostStatus.PROPOSED }.sortedWith(NewestFirst)

    fun rejected(posts: Collection<GroupPost>, isStaff: Boolean, today: LocalDate): List<GroupPost> =
        if (isStaff) {
            emptyList()
        } else {
            posts.filter { it.status == GroupPostStatus.REJECTED && (it.lesson?.day ?: LocalDate.MAX) >= today }
                .sortedWith(NewestFirst)
        }

    fun homework(posts: Collection<GroupPost>, today: LocalDate): HomeworkLayout {
        val published = posts.filter { it.isHomework && it.isPublished }
        val visible = published.filterNot(GroupPost::isHidden)
        val (upcoming, past) = visible.partition { (it.lesson?.day ?: LocalDate.MAX) >= today }
        val days = upcoming
            .sortedWith(compareBy<GroupPost> { it.lesson?.startsAt ?: Instant.MAX }.thenBy { it.id })
            .groupBy { it.lesson?.day ?: today }
            .map { (day, items) -> HomeworkDay(day, items) }
        return HomeworkLayout(
            days = days,
            past = past.sortedWith(compareByDescending<GroupPost> { it.lesson?.startsAt ?: it.createdAt }.thenByDescending { it.id }),
            hidden = published.filter(GroupPost::isHidden).sortedWith(compareBy<GroupPost> { it.lesson?.startsAt ?: it.createdAt }),
        )
    }

    private val NewestFirst = compareByDescending<GroupPost> { it.createdAt }.thenByDescending { it.id }

    private const val DEFAULT_EXPIRY_DAYS = 7L
    private val LAST_MINUTE: LocalTime = LocalTime.of(23, 59)
}

data class HomeworkDay(val day: LocalDate, val posts: List<GroupPost>)

data class HomeworkLayout(val days: List<HomeworkDay>, val past: List<GroupPost>, val hidden: List<GroupPost>) {
    val isEmpty: Boolean get() = days.isEmpty() && past.isEmpty() && hidden.isEmpty()
}

data class GroupBannerHead(val post: GroupPost, val position: Int, val total: Int)

fun groupBannerHead(queue: List<GroupPost>): GroupBannerHead? =
    queue.firstOrNull()?.let { GroupBannerHead(it, position = 1, total = queue.size) }
