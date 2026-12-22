package org.bonchhub.community.feature.teachers.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class TeacherSortTest {
    private fun teacher(name: String, rating: Double = 0.0, reviews: Int = 0) = TeacherProfile(
        id = name.hashCode(),
        fullName = name,
        department = "",
        avatarUrl = null,
        about = null,
        phone = null,
        email = null,
        subjects = emptyList(),
        rating = rating,
        reviewCount = reviews,
    )

    private val rated = teacher("Белова Ирина", rating = 4.2, reviews = 10)
    private val topRated = teacher("Ковалёва Наталья", rating = 4.9, reviews = 3)
    private val poorlyRated = teacher("Гусев Алексей", rating = 3.1, reviews = 20)
    private val unrated = teacher("Абрамов Семён")

    private val all = listOf(unrated, poorlyRated, topRated, rated)

    @Test
    fun `sorting by name ignores the rating entirely`() {
        val names = TeacherSort.NAME_ASC.sort(all).map { it.fullName }

        assertEquals(
            listOf("Абрамов Семён", "Белова Ирина", "Гусев Алексей", "Ковалёва Наталья"),
            names,
        )
    }

    @Test
    fun `sorting by name backwards reverses it`() {
        val forwards = TeacherSort.NAME_ASC.sort(all).map { it.fullName }
        val backwards = TeacherSort.NAME_DESC.sort(all).map { it.fullName }

        assertEquals(forwards.reversed(), backwards)
    }

    @Test
    fun `the best rated comes first`() {
        val result = TeacherSort.RATING_DESC.sort(all)

        assertEquals(topRated.fullName, result.first().fullName)
    }

    @Test
    fun `unrated teachers stay last when sorting worst first`() {
        val result = TeacherSort.RATING_ASC.sort(all)

        assertEquals(poorlyRated.fullName, result.first().fullName)
        assertEquals(unrated.fullName, result.last().fullName)
    }

    @Test
    fun `unrated teachers stay last when sorting best first too`() {
        val result = TeacherSort.RATING_DESC.sort(all)

        assertEquals(unrated.fullName, result.last().fullName)
    }

    @Test
    fun `equal ratings are broken by how many people said so`() {
        val fewVoices = teacher("Аров", rating = 4.5, reviews = 2)
        val manyVoices = teacher("Яров", rating = 4.5, reviews = 40)

        val result = TeacherSort.RATING_DESC.sort(listOf(fewVoices, manyVoices))

        assertEquals(manyVoices.fullName, result.first().fullName)
    }

    @Test
    fun `search ignores case`() {
        val result = listOf(rated, unrated).matching("белова")

        assertEquals(listOf(rated.fullName), result.map { it.fullName })
    }

    @Test
    fun `search treats ё and е as the same letter`() {
        val result = listOf(topRated).matching("ковалева")

        assertEquals(listOf(topRated.fullName), result.map { it.fullName })

        val other = listOf(unrated).matching("семен")
        assertEquals(listOf(unrated.fullName), other.map { it.fullName })
    }

    @Test
    fun `an empty query keeps the list as it is`() {
        assertEquals(all, all.matching("   "))
    }
}
