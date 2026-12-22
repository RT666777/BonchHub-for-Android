package org.bonchhub.community.feature.teachertags.data

import org.bonchhub.community.core.mock.MockUniversitySource
import org.bonchhub.community.core.mock.seededRandom
import org.bonchhub.community.core.time.AppClock
import org.bonchhub.community.feature.teachertags.domain.TeacherTagCategory
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimitReached
import org.bonchhub.community.feature.teachertags.domain.TeacherTagLimits
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusal
import org.bonchhub.community.feature.teachertags.domain.TeacherTagRefusedException
import org.bonchhub.community.feature.teachertags.domain.TeacherTagReportReason
import org.bonchhub.community.feature.teachertags.domain.TeacherTagTitle
import org.bonchhub.community.feature.teachertags.domain.TeacherTagVote
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MockTeacherTagsRemoteDataSource @Inject constructor(
    private val university: MockUniversitySource,
    private val clock: AppClock,
) : TeacherTagsRemoteDataSource {
    private class Custom(
        val number: Int,
        val teacherId: Int,
        val title: String,
        val author: String,
        var isApproved: Boolean,
    ) {
        val id get() = "custom.$number"
        val key get() = TeacherTagTitle.key(title)
    }

    private val lock = Any()

    private val votes = mutableMapOf<Int, MutableMap<String, MutableMap<String, TeacherTagVote>>>()
    private val customs = mutableListOf<Custom>()
    private val reported = mutableSetOf<Triple<Int, String, String>>()
    private val created = mutableMapOf<String, List<Instant>>()
    private var nextNumber = 1

    override suspend fun snapshot(teacherId: Int, viewer: String?): TeacherTagsDocument {
        university.simulateNetworkLatency()
        return synchronized(lock) { document(teacherId, viewer) }
    }

    override suspend fun replaceVotes(
        teacherId: Int,
        viewer: String,
        votes: Map<String, TeacherTagVote>,
        newCustomTitles: List<String>,
    ): TeacherTagsDocument {
        university.simulateNetworkLatency()
        return synchronized(lock) {
            plan(teacherId, viewer, votes, newCustomTitles)
            document(teacherId, viewer)
        }
    }

    override suspend fun report(
        teacherId: Int,
        viewer: String,
        tagId: String,
        reason: TeacherTagReportReason,
    ): TeacherTagsDocument {
        university.simulateNetworkLatency()
        return synchronized(lock) {
            val tag = visible(teacherId, viewer).firstOrNull { it.id == tagId }
                ?: refuse(TeacherTagRefusal.TagNotFound)
            if (tag.category != TeacherTagCategory.CUSTOM.wire || tag.status == STATUS_PENDING || tag.authoredByMe) {
                refuse(
                    TeacherTagRefusal.Refused(
                        "На этот тег нельзя пожаловаться. Если он неверен, выберите «Это не так».",
                    ),
                )
            }
            reported += Triple(teacherId, viewer, tagId)
            document(teacherId, viewer)
        }
    }

    private fun plan(
        teacherId: Int,
        viewer: String,
        requested: Map<String, TeacherTagVote>,
        newTitles: List<String>,
    ) {
        val visible = visible(teacherId, viewer)
        val visibleById = visible.associateBy { it.id }
        val mine = votesOf(teacherId, viewer)

        val desired = mutableMapOf<String, TeacherTagVote>()
        requested.forEach { (tagId, vote) ->
            val tag = visibleById[tagId] ?: return@forEach
            if (tag.status == STATUS_PENDING && vote != TeacherTagVote.AGREE) return@forEach
            desired[tagId] = vote
        }

        val creations = mutableListOf<String>()
        val seenKeys = mutableSetOf<String>()
        newTitles.forEach { raw ->
            val title = when (val check = TeacherTagTitle.validate(raw)) {
                is TeacherTagTitle.Check.Valid -> check.title
                is TeacherTagTitle.Check.Invalid -> refuse(TeacherTagRefusal.InvalidTitle(check.problem))
            }
            val key = TeacherTagTitle.key(title)
            if (!seenKeys.add(key)) return@forEach

            val existing = visible.firstOrNull { TeacherTagTitle.key(it.title) == key }
            if (existing != null) {
                desired[existing.id] = TeacherTagVote.AGREE
                return@forEach
            }
            val custom = customs.firstOrNull { it.teacherId == teacherId && it.key == key }
            when {
                custom == null -> creations += title
                !custom.isApproved -> desired[custom.id] = TeacherTagVote.AGREE
                else -> refuse(TeacherTagRefusal.TitleBlocked(title))
            }
        }

        val withdrawn = visible
            .filter { it.status == STATUS_PENDING && it.authoredByMe && desired[it.id] != TeacherTagVote.AGREE }
            .map { it.id }

        if (creations.isNotEmpty()) {
            val authored = customs.count { it.teacherId == teacherId && it.author == viewer }
            if (authored - withdrawn.size + creations.size > LIMITS.maxCustomTags) {
                refuse(TeacherTagRefusal.LimitReached(TeacherTagLimitReached.CustomTags(LIMITS.maxCustomTags)))
            }
            val now = clock.instant()
            val today = created[viewer].orEmpty().filter { it.plus(DAY).isAfter(now) }
            if (today.size + creations.size > NEW_CUSTOM_PER_DAY) {
                refuse(
                    TeacherTagRefusal.Refused(
                        "На сегодня своих тегов достаточно. Новые можно будет предложить завтра.",
                    ),
                )
            }
        }

        checkLimit(mine, visibleById, desired, creations.size, TeacherTagVote.AGREE, LIMITS.maxAgree) {
            TeacherTagLimitReached.Agree(it)
        }
        checkLimit(mine, visibleById, desired, 0, TeacherTagVote.DISAGREE, LIMITS.maxDisagree) {
            TeacherTagLimitReached.Disagree(it)
        }

        customs.removeAll { it.id in withdrawn }
        this.votes[teacherId]?.values?.forEach { byViewer -> withdrawn.forEach(byViewer::remove) }
        visibleById.keys.forEach { tagId -> if (tagId !in desired) mine.remove(tagId) }
        desired.forEach { (tagId, vote) -> if (tagId !in withdrawn) mine[tagId] = vote }
        creations.forEach { title ->
            val custom = Custom(nextNumber++, teacherId, title, viewer, isApproved = false)
            customs += custom
            mine[custom.id] = TeacherTagVote.AGREE
        }
        if (creations.isNotEmpty()) created[viewer] = created[viewer].orEmpty() + clock.instant()
    }

    private fun checkLimit(
        mine: Map<String, TeacherTagVote>,
        visibleById: Map<String, TeacherTagDto>,
        desired: Map<String, TeacherTagVote>,
        extra: Int,
        vote: TeacherTagVote,
        limit: Int,
        reached: (Int) -> TeacherTagLimitReached,
    ) {
        val before = mine.count { (id, value) -> value == vote && id in visibleById }
        val after = desired.values.count { it == vote } + extra
        if (after > limit && after > before) refuse(TeacherTagRefusal.LimitReached(reached(limit)))
    }

    private fun visible(teacherId: Int, viewer: String?): List<TeacherTagDto> {
        val mine = viewer?.let { votesOf(teacherId, it) }.orEmpty()
        val hidden = reported.filter { it.first == teacherId && it.second == viewer }.mapTo(mutableSetOf()) { it.third }

        val presets = PRESETS.map { (id, title) ->
            TeacherTagDto(id = id, title = title, category = id.substringBefore('.'))
        }
        val community = COMMUNITY_TITLES.withIndex()
            .filter { (index, _) -> seededRandom("teacher_tag_community", teacherId, index).nextInt(100) < 30 }
            .map { (index, title) ->
                TeacherTagDto(id = "custom.${COMMUNITY_NUMBER_BASE + index}", title = title, category = CUSTOM)
            }
        val own = customs
            .filter { it.teacherId == teacherId }
            .filter { it.isApproved || it.author == viewer || mine[it.id] == TeacherTagVote.AGREE }
            .map { custom ->
                TeacherTagDto(
                    id = custom.id,
                    title = custom.title,
                    category = CUSTOM,
                    status = if (custom.isApproved) STATUS_PUBLIC else STATUS_PENDING,
                    authoredByMe = custom.author == viewer,
                )
            }

        return (presets + community + own).filter { it.id !in hidden }
    }

    private fun document(teacherId: Int, viewer: String?): TeacherTagsDocument {
        val everyone = votes[teacherId].orEmpty()
        val mine = viewer?.let { everyone[it] }.orEmpty()
        return TeacherTagsDocument(
            teacherId = teacherId,
            limits = TeacherTagLimitsDto(LIMITS.maxAgree, LIMITS.maxDisagree, LIMITS.maxCustomTags),
            tags = visible(teacherId, viewer).map { tag ->
                val (seededAgree, seededDisagree) = if (tag.status == STATUS_PENDING) 0 to 0 else seeded(teacherId, tag)
                tag.copy(
                    agreeCount = seededAgree + everyone.values.count { it[tag.id] == TeacherTagVote.AGREE },
                    disagreeCount = seededDisagree + everyone.values.count { it[tag.id] == TeacherTagVote.DISAGREE },
                    myVote = mine[tag.id]?.wire,
                )
            },
        )
    }

    private fun seeded(teacherId: Int, tag: TeacherTagDto): Pair<Int, Int> {
        val random = seededRandom("teacher_tag_votes", teacherId, tag.id)
        val agree = when {
            tag.category == CUSTOM -> if (tag.title in COMMUNITY_TITLES) random.nextInt(3, 15) else 0
            random.nextInt(100) < 35 -> random.nextInt(1, 41)
            else -> 0
        }
        val disagree = if (agree > 0 && random.nextInt(100) < 30) random.nextInt(1, agree + 3) else 0
        return agree to disagree
    }

    private fun votesOf(teacherId: Int, viewer: String): MutableMap<String, TeacherTagVote> =
        votes.getOrPut(teacherId) { mutableMapOf() }.getOrPut(viewer) { mutableMapOf() }

    private fun refuse(refusal: TeacherTagRefusal): Nothing = throw TeacherTagRefusedException(refusal)

    private companion object {
        val LIMITS = TeacherTagLimits.Standard
        const val NEW_CUSTOM_PER_DAY = 10
        val DAY: Duration = Duration.ofHours(24)
        const val CUSTOM = "custom"

        const val COMMUNITY_NUMBER_BASE = 900_000

        val PRESETS = listOf(
            "attendance.in_person" to "Отмечает лично",
            "attendance.roll_call" to "Делает перекличку",
            "attendance.sign_sheet" to "Лист на подпись",
            "attendance.no_check" to "Не отмечает",
            "attendance.affects_grade" to "Пропуски влияют на балл",
            "assignments.checks_homework" to "Проверяет ДЗ",
            "assignments.pop_quizzes" to "Внезапные контрольные",
            "assignments.accepts_late" to "Принимает долги",
            "assignments.strict_deadlines" to "Строгие дедлайны",
            "assignments.in_lk" to "Задания в ЛК",
            "assessment.auto_pass" to "Автомат за работу",
            "assessment.by_tickets" to "Спрашивает по билетам",
            "assessment.written_exam" to "Экзамен письменно",
            "assessment.retakes" to "Можно пересдать",
            "classroom.laptops" to "Можно с ноутбуком",
            "classroom.shares_materials" to "Выкладывает материалы",
            "classroom.starts_late" to "Начинает позже",
            "classroom.ends_early" to "Отпускает раньше",
        )

        val COMMUNITY_TITLES = listOf(
            "Вопросы с места",
            "Бонусы за активность",
            "Истории из практики",
            "Быстро отвечает в почте",
            "Строг к опозданиям",
        )
    }
}
