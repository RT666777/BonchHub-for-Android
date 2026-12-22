package org.bonchhub.community.feature.teachers.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TeachersScopeTest {
    private fun teacher(id: Int, name: String) = TeacherProfile(
        id = id,
        fullName = name,
        department = "",
        avatarUrl = null,
        about = null,
        phone = null,
        email = null,
        subjects = emptyList(),
        rating = 0.0,
        reviewCount = 0,
    )

    private val belova = teacher(1, "Белова Ирина")
    private val gusev = teacher(2, "Гусев Алексей")
    private val panova = teacher(3, "Панова Людмила")
    private val directory = listOf(belova, gusev, panova)

    private fun link(teacherId: Int) = GroupTeacherLink(
        teacherId = teacherId,
        subjects = listOf("Сети связи"),
        lessonCount = 4,
    )

    @Test
    fun `the group tab says nothing while its list is still being read`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.MY_GROUP,
            links = null,
            checkFoundNothing = false,
        )

        assertNull(visible)
    }

    @Test
    fun `a check that came back with nothing means the group has nobody`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.MY_GROUP,
            links = null,
            checkFoundNothing = true,
        )

        assertEquals(emptyList<TeacherProfile>(), visible)
    }

    @Test
    fun `a group whose list is empty is empty, not unknown`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.MY_GROUP,
            links = emptyList(),
            checkFoundNothing = false,
        )

        assertEquals(emptyList<TeacherProfile>(), visible)
    }

    @Test
    fun `the group tab shows the directory filtered to its own teachers`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.MY_GROUP,
            links = listOf(link(belova.id), link(panova.id)),
            checkFoundNothing = true,
        )

        assertEquals(listOf(belova, panova), visible)
    }

    @Test
    fun `a cached list stays on screen while it is being re-checked`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.MY_GROUP,
            links = listOf(link(gusev.id)),
            checkFoundNothing = false,
        )

        assertEquals(listOf(gusev), visible)
    }

    @Test
    fun `the all tab ignores the group's list entirely`() {
        val visible = scopedTeachers(
            directory = directory,
            scope = TeachersScope.ALL,
            links = null,
            checkFoundNothing = false,
        )

        assertEquals(directory, visible)
    }

    @Test
    fun `no directory is unknown on either tab`() {
        assertNull(scopedTeachers(null, TeachersScope.ALL, null, checkFoundNothing = true))
        assertNull(scopedTeachers(null, TeachersScope.MY_GROUP, emptyList(), checkFoundNothing = true))
    }
}
