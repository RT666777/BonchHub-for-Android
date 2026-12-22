package org.bonchhub.community.feature.comparison.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparisonDaySlotsTest {
    @Test
    fun `a group that has gone home gets a way home and leaves the list`() {
        val own = listOf(pair("a", 3, "Алгоритмы", "205/2"), pair("b", 4, "Криптография", "203/2"))
        val other = loaded("g", pair("x", 3, "Иностранный язык", "412/1"), pair("y", 4, "Физкультура"), pair("z", 5, "Криптография", "203/2"))

        assertEquals(
            listOf("3[L:a,g:x]", "4[L:b,g:y]", "H16:20:own", "5[g:z]", "H18:05:g"),
            slots(own, other).kinds(),
        )
    }

    @Test
    fun `before its first pair a group's day has not started rather than being free`() {
        val own = listOf(pair("a", 1, "ТВиМС"), pair("b", 2, "ВМиС"))
        val other = loaded("g", pair("x", 5, "АиСД"), pair("y", 6, "АиСД"))

        assertEquals(
            listOf("1[L:a,>g@16:30]", "2[L:b,>g@16:30]", "H12:20:own", "5[g:x]", "6[g:y]", "H19:50:g"),
            slots(own, other).kinds(),
        )
    }

    @Test
    fun `a shared break and leaving together are the green parts of the day`() {
        val own = listOf(pair("a", 1, "Физкультура"), pair("b", 3, "Эргономика"), pair("d", 4, "УД"), pair("c", 5, "Крипто", "513/2"))
        val other = loaded("g", pair("x", 1, "Физкультура"), pair("y", 3, "УД"), pair("w", 4, "Крипто"), pair("z", 5, "Крипто", "513/2"))

        assertEquals(
            listOf("1[L:a+g]", "W10:35", "3[L:b,g:y]", "4[L:d,g:w]", "5[L:c+g]", "H*18:05:own+g"),
            slots(own, other).kinds(),
        )
    }

    @Test
    fun `while a group is loading the ends are unknown and nobody is hidden`() {
        val own = listOf(pair("a", 1, "Физика"))
        val day = comparisonDaySlots(
            "own",
            own,
            listOf(loaded("g", pair("x", 4, "Химия")), ComparedGroupDay("h", "Х", GroupDay.Loading)),
        )

        assertEquals(listOf("1[L:a,>g@14:45,?h]", "4[-own,g:x,?h]"), day.kinds())
        assertNull(day.summary.end)
        assertTrue(day.windows.isEmpty())
    }

    @Test
    fun `a joint pair is one line wearing the group's colour, a free group says no pair`() {
        val own = listOf(pair("a", 1, "Физика", "120/1"), pair("b", 4, "Химия"))
        val day = comparisonDaySlots(
            "own",
            own,
            listOf(loaded("g1", pair("x", 1, "Физика (лекция)", "120/1")), ComparedGroupDay("g2", "Б", GroupDay.Loading)),
        )

        assertEquals(listOf("1[L:a+g1,?g2]", "4[L:b,-g1,?g2]"), day.kinds())
    }

    @Test
    fun `a shifted pair of another group joins the own slot and stretches it`() {
        val own = listOf(pair("a", 3, "Физика"))
        val shifted = ComparedPair("s", at(13, 30), at(15, 0), "Физкультура", "")

        val slot = (slots(own, ComparedGroupDay("g", "Г", GroupDay.Loaded(listOf(shifted)))).sections.first() as ComparisonSection.Slot).slot

        assertEquals(2, slot.entries.size)
        assertEquals(at(15, 0), slot.span?.end)
    }

    @Test
    fun `no own pairs - no own no-pair lines and no breaks`() {
        val day = slots(emptyList(), loaded("g", pair("x", 1, "Физика"), pair("y", 4, "Химия")))

        assertTrue(day.ownIsFree)
        assertEquals(listOf("1[g:x]", "4[g:y]", "H16:20:g"), day.kinds())
    }

    @Test
    fun `finishing at the same minute is together, a lone pair elsewhere makes no break`() {
        val together = slots(listOf(pair("a", 1, "Физика"), pair("b", 4, "Химия")), loaded("g", pair("x", 4, "Химия")))

        assertEquals(true, together.summary.end?.isTogether)
        assertEquals(listOf("own", "g"), together.summary.end?.finishes?.map { it.id })
        assertTrue(together.windows.isEmpty())
    }

    @Test
    fun `other groups finishing together on one's own day off is not leaving together`() {
        val day = slots(emptyList(), loaded("g", pair("x", 2, "Физика")), loaded("h", pair("y", 2, "Химия")))

        assertEquals(false, day.summary.end?.isTogether)
        assertEquals("H12:20:g+h", day.kinds().last())
    }

    @Test
    fun `different ends and a day off for a third group are not together`() {
        val apart = comparisonDaySlots(
            "own",
            listOf(pair("a", 3, "Физика")),
            listOf(loaded("g", pair("x", 5, "Химия")), loaded("h")),
        )

        assertEquals(false, apart.summary.end?.isTogether)
        assertEquals(listOf("h"), apart.summary.end?.idleGroupIds)
    }

    @Test
    fun `a group that failed is left out of the windows and the end, and says so in its slot`() {
        val own = listOf(pair("a", 1, "Физика"), pair("b", 4, "Химия"))
        val day = comparisonDaySlots(
            "own",
            own,
            listOf(loaded("g1", pair("x", 1, "Физика")), ComparedGroupDay("g2", "Б", GroupDay.Failed)),
        )

        assertTrue(day.windows.isEmpty())
        assertEquals(at(16, 20), day.summary.end?.at)
        assertEquals(listOf("1[L:a+g1,!g2]", "H10:35:g1", "4[L:b,!g2]", "H16:20:own"), day.kinds())
    }

    @Test
    fun `an own pair with no time is a slot of its own behind the pair before it`() {
        val untimed = ComparedPair("u", null, null, "Экзамен", "", number = "2")
        val day = slots(listOf(pair("a", 1, "Физика"), untimed), loaded("g", pair("x", 1, "Химия")))

        assertEquals("2[L:u]", day.kinds()[1])
    }

    @Test
    fun `nobody has a pair - the day is empty for everyone`() {
        val day = slots(emptyList(), loaded("g"))

        assertTrue(day.isEmptyForEveryone)
        assertTrue(day.sections.isEmpty())
    }

    @Test
    fun `a day with own pairs is not free`() {
        assertFalse(slots(listOf(pair("a", 1, "Физика")), loaded("g")).ownIsFree)
    }

    @Test
    fun `a joint pair needs the same hour and the same room, in any order of its parts`() {
        val own = pair("a", 3, "Физика (лекция)", "Динамит; Ч13В")

        assertTrue(isJointPair(pair("x", 3, "Физика", "Ч13В; Динамит"), own))
        assertFalse(isJointPair(pair("x", 3, "Физика", "315/1"), own))
        assertFalse(isJointPair(ComparedPair("x", at(13, 30), at(15, 0), "Физика", "Ч13В; Динамит"), own))
    }

    @Test
    fun `at the same time shows only the overlapping pairs and marks the joint one`() {
        val own = pair("a", 3, "Физика (лекция)", "120/1")
        val group = loaded("g", pair("x", 3, "Физика", "120/1"), pair("y", 4, "Химия", "315/1"))

        val state = concurrentWith(group, own).state as ConcurrentState.Pairs

        assertEquals(listOf("x"), state.pairs.map { it.id })
        assertTrue(state.pairs.single().isJoint)
        assertEquals(ConcurrentState.Free, concurrentWith(loaded("g", pair("y", 5, "Химия")), own).state)
    }

    private fun slots(own: List<ComparedPair>, vararg groups: ComparedGroupDay) =
        comparisonDaySlots("own", own, groups.toList())

    private fun pair(id: String, number: Int, subject: String, room: String = "") =
        ComparedPair(id, bell(number).start, bell(number).end, subject, room, number.toString())

    private fun loaded(id: String, vararg pairs: ComparedPair) =
        ComparedGroupDay(id, id.uppercase(), GroupDay.Loaded(pairs.toList()))

    private fun ComparisonDaySlots.kinds(): List<String> = sections.map { section ->
        when (section) {
            is ComparisonSection.Slot -> {
                val entries = section.slot.entries.joinToString(",") { entry ->
                    when (entry) {
                        is SlotEntry.Own -> "L:${entry.lessonId}" +
                            if (entry.jointGroupIds.isEmpty()) "" else "+" + entry.jointGroupIds.joinToString("+")
                        is SlotEntry.GroupPair -> "${entry.groupId}:${entry.pair.id}"
                        is SlotEntry.Free -> "-${entry.groupId ?: "own"}"
                        is SlotEntry.NotYet -> ">${entry.groupId ?: "own"}@${entry.start}"
                        is SlotEntry.Loading -> "?${entry.groupId}"
                        is SlotEntry.Failed -> "!${entry.groupId}"
                    }
                }
                "${section.slot.number}[$entries]"
            }
            is ComparisonSection.Window -> "W${section.span.start}"
            is ComparisonSection.Home -> {
                val who = (if (section.home.includesOwn) listOf("own") else emptyList()) + section.home.groupIds
                "H${if (section.home.isEveryone) "*" else ""}${section.home.at}:${who.joinToString("+")}"
            }
        }
    }
}
