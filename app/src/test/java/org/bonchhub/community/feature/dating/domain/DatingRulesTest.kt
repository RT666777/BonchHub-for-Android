package org.bonchhub.community.feature.dating.domain

import org.bonchhub.community.core.time.UniversityZone
import org.bonchhub.community.feature.dating.domain.DatingRules.CardBlock
import org.bonchhub.community.feature.dating.domain.DatingRules.Issue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class DatingRulesTest {
    private fun msk(year: Int, month: Int, day: Int, hour: Int = 12, minute: Int = 0): Instant =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, UniversityZone).toInstant()

    private fun moscowDay(instant: Instant): LocalDate = ZonedDateTime.ofInstant(instant, UniversityZone).toLocalDate()

    private fun ageAt(birth: LocalDate, instant: Instant): Int = DatingRules.age(birth, moscowDay(instant))

    private val birth = LocalDate.of(2008, 11, 14)

    @Test
    fun `the eve of the eighteenth birthday is still seventeen`() {
        assertEquals(17, ageAt(birth, msk(2026, 11, 13)))
    }

    @Test
    fun `at midnight of the birthday it is eighteen, and all that day`() {
        assertEquals(18, ageAt(birth, msk(2026, 11, 14, 0, 0)))
        assertEquals(18, ageAt(birth, msk(2026, 11, 14, 23, 59)))
    }

    @Test
    fun `a year on, a day short of the next birthday, it is still eighteen`() {
        assertEquals(18, ageAt(birth, msk(2027, 11, 13)))
    }

    @Test
    fun `the age is Moscow's even while it is still the day before in London`() {
        val moment = msk(2026, 11, 14, 1, 0)
        assertEquals(LocalDate.of(2026, 11, 13), ZonedDateTime.ofInstant(moment, ZoneId.of("Europe/London")).toLocalDate())
        assertEquals(18, ageAt(birth, moment))
    }

    @Test
    fun `born on 29 February, the birthday of a common year is 1 March`() {
        val leap = LocalDate.of(2004, 2, 29)
        assertEquals(21, ageAt(leap, msk(2026, 2, 28)))
        assertEquals(22, ageAt(leap, msk(2026, 3, 1)))
        assertEquals(24, ageAt(leap, msk(2028, 2, 29)))
    }

    @Test
    fun `the dates that can be picked run from forty-five to eighteen full years`() {
        val bounds = DatingRules.birthDateBounds(LocalDate.of(2026, 11, 15))
        assertEquals(LocalDate.of(1980, 11, 16), bounds.start)
        assertEquals(45, DatingRules.age(bounds.start, LocalDate.of(2026, 11, 15)))
        assertEquals(LocalDate.of(2008, 11, 15), bounds.endInclusive)
        assertEquals(18, DatingRules.age(bounds.endInclusive, LocalDate.of(2026, 11, 15)))
    }

    private val photo = DatingPhoto(id = "p1", url = "https://example.com/1.jpg")
    private val ready = DatingProfileDraft(modes = listOf(DatingMode.FRIENDSHIP), birthDate = birth, photos = listOf(photo))

    @Test
    fun `a profile without a photo is not published`() {
        assertEquals(listOf(Issue.NoPhotos), DatingRules.issues(ready.copy(photos = emptyList())))
    }

    @Test
    fun `a profile with a photo is published`() {
        assertTrue(DatingRules.canPublish(ready))
    }

    @Test
    fun `the relationship mode asks for the sex and whom to show`() {
        val relationship = ready.copy(modes = listOf(DatingMode.FRIENDSHIP, DatingMode.RELATIONSHIP))
        assertEquals(listOf(Issue.NoGender, Issue.NoAudience), DatingRules.issues(relationship))
        assertTrue(DatingRules.canPublish(relationship.copy(gender = DatingGender.FEMALE, audience = DatingAudience.MEN)))
    }

    @Test
    fun `an empty answer is not published`() {
        val draft = ready.copy(answers = listOf(DatingPromptAnswer("song", "   ")))
        assertEquals(listOf(Issue.EmptyAnswer("song")), DatingRules.issues(draft))
    }

    @Test
    fun `an answer over 150 characters is not published`() {
        val draft = ready.copy(answers = listOf(DatingPromptAnswer("song", "а".repeat(151))))
        assertEquals(listOf(Issue.AnswerTooLong("song")), DatingRules.issues(draft))
    }

    @Test
    fun `an about over 300 characters is not published`() {
        assertEquals(listOf(Issue.AboutTooLong), DatingRules.issues(ready.copy(about = "б".repeat(301))))
    }

    @Test
    fun `characters are counted as a person counts them, an emoji being one`() {
        assertTrue(DatingRules.canPublish(ready.copy(about = "🙂".repeat(300))))
        assertEquals("🙂🙂", DatingRules.clamp("🙂🙂🙂", 2))
    }

    @Test
    fun `without the relationship mode the sex is not kept`() {
        val normalized = DatingRules.normalized(
            ready.copy(modes = listOf(DatingMode.STUDY), gender = DatingGender.FEMALE, audience = DatingAudience.MEN, about = "  привет  "),
        )
        assertNull(normalized.gender)
        assertNull(normalized.audience)
        assertEquals("привет", normalized.about)
    }

    @Test
    fun `modes are kept in the catalogue's order`() {
        val normalized = DatingRules.normalized(
            ready.copy(modes = listOf(DatingMode.STUDY, DatingMode.RELATIONSHIP, DatingMode.FRIENDSHIP)),
        )
        assertEquals(listOf(DatingMode.RELATIONSHIP, DatingMode.FRIENDSHIP, DatingMode.STUDY), normalized.modes)
    }

    private fun person(
        id: String,
        modes: List<DatingMode>,
        gender: DatingGender? = null,
        audience: DatingAudience? = null,
        age: Int = 20,
        group: String? = null,
        hides: Boolean = false,
        verified: Boolean = false,
        course: Int? = null,
        paused: Boolean = false,
    ) = DatingRules.Candidate(
        profile = DatingProfile(
            id = id, firstName = id, age = age, modes = modes, photos = listOf(photo), about = "",
            answers = emptyList(), interestIds = emptyList(),
            academic = course?.let { DatingAcademic("ИКСС", it) },
            isVerifiedStudent = verified,
        ),
        gender = gender, audience = audience, groupId = group, hidesFromClassmates = hides, isPaused = paused,
    )

    private val she = person("she", listOf(DatingMode.RELATIONSHIP, DatingMode.FRIENDSHIP), DatingGender.FEMALE, DatingAudience.MEN)
    private val he = person("he", listOf(DatingMode.RELATIONSHIP), DatingGender.MALE, DatingAudience.WOMEN)
    private val heForMen = person("he2", listOf(DatingMode.RELATIONSHIP), DatingGender.MALE, DatingAudience.MEN)
    private val friend = person("friend", listOf(DatingMode.FRIENDSHIP))
    private val noFilters = DatingFilters()

    @Test
    fun `in the relationship mode two fit when each is among whom the other shows`() {
        assertTrue(DatingRules.compatible(she, he, DatingMode.RELATIONSHIP))
        assertTrue(DatingRules.compatible(he, she, DatingMode.RELATIONSHIP))
    }

    @Test
    fun `a man looking for men is not shown to her, nor she to him`() {
        assertFalse(DatingRules.compatible(she, heForMen, DatingMode.RELATIONSHIP))
        assertFalse(DatingRules.compatible(heForMen, she, DatingMode.RELATIONSHIP))
    }

    @Test
    fun `in friendship the sex is no filter, but both must have switched it on`() {
        assertTrue(DatingRules.compatible(she, friend, DatingMode.FRIENDSHIP))
        assertFalse(DatingRules.compatible(he, friend, DatingMode.FRIENDSHIP))
    }

    @Test
    fun `the mode two share is the first that fits`() {
        assertEquals(DatingMode.FRIENDSHIP, DatingRules.sharedMode(she, friend, null))
        assertEquals(DatingMode.RELATIONSHIP, DatingRules.sharedMode(she, he, DatingMode.FRIENDSHIP))
        assertNull(DatingRules.sharedMode(he, friend, null))
    }

    @Test
    fun `a deck with no mode covers every mode of one's profile`() {
        assertTrue(DatingRules.isVisible(friend, she, null, noFilters))
    }

    @Test
    fun `a deck in the relationship mode has no friends in it`() {
        assertFalse(DatingRules.isVisible(friend, she, DatingMode.RELATIONSHIP, noFilters))
    }

    @Test
    fun `one is not in one's own deck`() {
        assertFalse(DatingRules.isVisible(she, she, null, noFilters))
    }

    @Test
    fun `a paused profile is not seen`() {
        assertFalse(DatingRules.isVisible(friend.copy(isPaused = true), she, null, noFilters))
    }

    @Test
    fun `the age filter is inclusive at both ends`() {
        val filters = DatingFilters(ageMin = 21, ageMax = 23)
        assertFalse(DatingRules.matches(person("a", listOf(DatingMode.STUDY), age = 20).profile, filters))
        assertTrue(DatingRules.matches(person("a", listOf(DatingMode.STUDY), age = 23).profile, filters))
    }

    @Test
    fun `verified only leaves out anyone without a cabinet`() {
        val filters = DatingFilters(verifiedOnly = true)
        assertFalse(DatingRules.matches(friend.profile, filters))
        assertTrue(DatingRules.matches(person("v", listOf(DatingMode.STUDY), verified = true).profile, filters))
    }

    @Test
    fun `the course filter keeps the chosen courses and leaves out an unknown one`() {
        val filters = DatingFilters(courses = setOf(1, 2))
        assertTrue(DatingRules.matches(person("c", listOf(DatingMode.STUDY), course = 2).profile, filters))
        assertFalse(DatingRules.matches(person("c", listOf(DatingMode.STUDY), course = 3).profile, filters))
        assertFalse(DatingRules.matches(person("c", listOf(DatingMode.STUDY)).profile, filters))
    }

    @Test
    fun `stored filters from an older build are brought inside today's ages`() {
        val clamped = DatingRules.clampFilters(DatingFilters(ageMin = 16, ageMax = 60))
        assertEquals(DatingRules.FILTER_AGE_MIN, clamped.ageMin)
        assertEquals(DatingRules.FILTER_AGE_MAX, clamped.ageMax)
    }

    private val mate1 = person("m1", listOf(DatingMode.FRIENDSHIP), group = "ИКПИ-31", hides = true)
    private val mate2 = person("m2", listOf(DatingMode.FRIENDSHIP), group = "ИКПИ-31")
    private val other = person("o", listOf(DatingMode.FRIENDSHIP), group = "ИКПИ-32")

    @Test
    fun `someone who hid is not seen by a groupmate`() {
        assertFalse(DatingRules.isVisible(mate1, mate2, null, noFilters))
    }

    @Test
    fun `and does not see groupmates either`() {
        assertFalse(DatingRules.isVisible(mate2, mate1, null, noFilters))
    }

    @Test
    fun `another group sees them`() {
        assertTrue(DatingRules.isVisible(mate1, other, null, noFilters))
    }

    @Test
    fun `without the switch groupmates see each other`() {
        assertTrue(DatingRules.isVisible(mate2, person("m3", listOf(DatingMode.FRIENDSHIP), group = "ИКПИ-31"), null, noFilters))
    }

    private val lateEvening = msk(2026, 11, 14, 23, 30)
    private val likes = (0 until 28).map { lateEvening.minusSeconds(it * 60L) } + msk(2026, 11, 13, 22)

    @Test
    fun `yesterday's likes are not counted`() {
        assertEquals(2, DatingRules.quota(likes, lateEvening).remaining)
    }

    @Test
    fun `the allowance turns over at the Moscow midnight`() {
        assertEquals(msk(2026, 11, 15, 0, 0), DatingRules.quota(likes, lateEvening).resetsAt)
        assertEquals(30, DatingRules.quota(likes, msk(2026, 11, 15, 0, 1)).remaining)
    }

    @Test
    fun `from another zone the day is still Moscow's`() {
        val vladivostokMorning = ZonedDateTime.of(2026, 11, 15, 6, 45, 0, 0, ZoneId.of("Asia/Vladivostok")).toInstant()
        val quota = DatingRules.quota(likes, vladivostokMorning)
        assertEquals(2, quota.remaining)
        assertEquals(msk(2026, 11, 15, 0, 0), quota.resetsAt)
    }

    @Test
    fun `thirty likes exhaust the day`() {
        assertTrue(DatingRules.quota(List(30) { lateEvening }, lateEvening).isExhausted)
    }

    @Test
    fun `the next reset is the Moscow midnight after the moment`() {
        assertEquals(msk(2026, 11, 15, 0, 0), DatingRules.nextReset(msk(2026, 11, 14, 0, 0)))
        assertEquals(msk(2026, 11, 15, 0, 0), DatingRules.nextReset(lateEvening))
    }

    @Test
    fun `one photo and nothing else is the hero alone`() {
        assertEquals(listOf(CardBlock.Hero), DatingRules.cardBlocks(photoCount = 1, answerCount = 0, hasAbout = false, hasFacts = false))
    }

    @Test
    fun `one photo with an about puts it straight after the facts`() {
        assertEquals(
            listOf(CardBlock.Hero, CardBlock.Facts, CardBlock.About),
            DatingRules.cardBlocks(photoCount = 1, answerCount = 0, hasAbout = true, hasFacts = true),
        )
    }

    @Test
    fun `six photos and three answers go by turns, the about after the second photo`() {
        assertEquals(
            listOf(
                CardBlock.Hero, CardBlock.Facts, CardBlock.Prompt(0), CardBlock.Photo(1), CardBlock.About,
                CardBlock.Prompt(1), CardBlock.Photo(2), CardBlock.Prompt(2), CardBlock.Photo(3),
                CardBlock.Photo(4), CardBlock.Photo(5),
            ),
            DatingRules.cardBlocks(photoCount = 6, answerCount = 3, hasAbout = true, hasFacts = true),
        )
    }

    @Test
    fun `only photos follow one another`() {
        assertEquals(
            listOf(CardBlock.Hero, CardBlock.Facts, CardBlock.Photo(1), CardBlock.Photo(2)),
            DatingRules.cardBlocks(photoCount = 3, answerCount = 0, hasAbout = false, hasFacts = true),
        )
    }

    @Test
    fun `the catalogue has at least twenty questions and sixty interests`() {
        assertTrue(DatingCatalog.promptIds.size >= 20)
        assertTrue(DatingCatalog.interests.size >= 60)
    }

    @Test
    fun `no question and no interest is listed twice`() {
        assertEquals(DatingCatalog.interests.size, DatingCatalog.interests.map { it.id }.toSet().size)
        assertEquals(DatingCatalog.promptIds.size, DatingCatalog.promptIds.toSet().size)
    }

    @Test
    fun `a retired question is never offered but is still known`() {
        assertTrue(DatingCatalog.retiredPromptIds.none { it in DatingCatalog.promptIds })
        assertTrue(DatingCatalog.retiredPromptIds.all(DatingCatalog::isKnownPrompt))
    }

}
