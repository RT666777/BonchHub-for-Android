package org.bonchhub.community.feature.teachers.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeacherDepartmentTest {
    @Test
    fun `the abbreviation in brackets is taken off the name`() {
        val department = TeacherDepartment.of(
            "Кафедра программной инженерии и вычислительной техники (ПИиВТ)",
        )!!
        assertEquals("Кафедра программной инженерии и вычислительной техники", department.title)
        assertEquals("ПИиВТ", department.abbreviation)
        assertEquals("ПИиВТ", department.shortTitle)
    }

    @Test
    fun `an abbreviation may have spaces in it`() {
        assertEquals("СС и ПД", TeacherDepartment.of("Кафедра сетей связи и передачи данных (СС и ПД)")!!.abbreviation)
    }

    @Test
    fun `brackets that do not look like an abbreviation stay in the name`() {
        val lower = TeacherDepartment.of("Кафедра физики (основная)")!!
        assertEquals("Кафедра физики (основная)", lower.title)
        assertNull(lower.abbreviation)

        val long = TeacherDepartment.of("Отдел (Учебно-методическое управление)")!!
        assertNull(long.abbreviation)
    }

    @Test
    fun `without an abbreviation the short title is the name`() {
        val department = TeacherDepartment.of("Кафедра общевоенной подготовки")!!
        assertNull(department.abbreviation)
        assertEquals("Кафедра общевоенной подготовки", department.shortTitle)
    }

    @Test
    fun `whitespace is collapsed, and that is the identity`() {
        val a = TeacherDepartment.of("  Кафедра  высшей\nматематики (ВМ) ")!!
        val b = TeacherDepartment.of("Кафедра высшей математики (ВМ)")!!
        assertEquals(a.id, b.id)
        assertEquals("Кафедра высшей математики (ВМ)", a.id)
    }

    @Test
    fun `nothing is no department`() {
        assertNull(TeacherDepartment.of(null))
        assertNull(TeacherDepartment.of(""))
        assertNull(TeacherDepartment.of("   "))
    }

    @Test
    fun `a capital after Кафедра is lowered, an abbreviation is not`() {
        assertEquals("Кафедра электроники", TeacherDepartment.of("Кафедра Электроники")!!.title)
        assertEquals("Кафедра ИКС", TeacherDepartment.of("Кафедра ИКС")!!.title)
    }

    @Test
    fun `kinds are told apart by how the name begins`() {
        assertEquals(TeacherDepartment.Kind.DEPARTMENT, TeacherDepartment.of("Кафедра ВМ")!!.kind)
        assertEquals(
            TeacherDepartment.Kind.BASE_DEPARTMENT,
            TeacherDepartment.of("Базовая кафедра «Телеком»")!!.kind,
        )
        assertEquals(TeacherDepartment.Kind.OTHER, TeacherDepartment.of("Факультет ИКСС")!!.kind)
    }

    @Test
    fun `search finds a department by its name or its abbreviation, any case, ё as е`() {
        val department = TeacherDepartment.of(
            "Кафедра программной инженерии и вычислительной техники (ПИиВТ)",
        )!!
        assertTrue(department.matches("пиивт"))
        assertTrue(department.matches("инженер"))
        assertFalse(department.matches("математ"))
        assertTrue(TeacherDepartment.of("Кафедра тёплых сетей")!!.matches("теплых"))
    }

    @Test
    fun `the catalogue counts teachers per department and says how many are known`() {
        val catalog = TeacherDepartmentCatalog.of(
            listOf(
                teacher(1, "Кафедра высшей математики (ВМ)"),
                teacher(2, "Кафедра  высшей математики (ВМ)"),
                teacher(3, "Кафедра физики (Ф)"),
                teacher(4, ""),
            ),
        )
        assertEquals(listOf("Кафедра высшей математики" to 2, "Кафедра физики" to 1), catalog.entries.map {
            it.department.title to it.teacherCount
        })
        assertEquals(3, catalog.knownCount)
        assertEquals(4, catalog.totalCount)
    }

    @Test
    fun `sections put ordinary departments before base ones and the rest`() {
        val catalog = TeacherDepartmentCatalog.of(
            listOf(
                teacher(1, "Базовая кафедра «Альфа»"),
                teacher(2, "Факультет ИКСС"),
                teacher(3, "Кафедра физики (Ф)"),
                teacher(4, "Кафедра высшей математики (ВМ)"),
            ),
        )
        val sections = catalog.sections("")
        assertEquals(
            listOf(
                TeacherDepartment.Kind.DEPARTMENT,
                TeacherDepartment.Kind.BASE_DEPARTMENT,
                TeacherDepartment.Kind.OTHER,
            ),
            sections.map { it.kind },
        )
        assertEquals(
            listOf("Кафедра высшей математики", "Кафедра физики"),
            sections.first().entries.map { it.department.title },
        )
        assertEquals(listOf(TeacherDepartment.Kind.DEPARTMENT), catalog.sections("физ").map { it.kind })
        assertTrue(catalog.sections("нет такой").isEmpty())
    }

    @Test
    fun `filtering by department keeps exactly its teachers`() {
        val teachers = listOf(
            teacher(1, "Кафедра физики (Ф)"),
            teacher(2, "Кафедра  физики (Ф)"),
            teacher(3, "Кафедра высшей математики (ВМ)"),
        )
        assertEquals(listOf(1, 2), teachers.inDepartment("Кафедра физики (Ф)").map { it.id })
        assertEquals(teachers, teachers.inDepartment(null))
    }

    private fun teacher(id: Int, department: String) = TeacherProfile(
        id = id,
        fullName = "Преподаватель $id",
        department = department,
        avatarUrl = null,
        about = null,
        phone = null,
        email = null,
        subjects = emptyList(),
        rating = 0.0,
        reviewCount = 0,
    )
}
