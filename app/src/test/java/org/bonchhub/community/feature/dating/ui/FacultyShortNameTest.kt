package org.bonchhub.community.feature.dating.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FacultyShortNameTest {
    @Test
    fun `the cabinet's full name is shortened to the university's abbreviation`() {
        assertEquals("РТС", facultyShortName("Факультет радиотехнологий связи"))
        assertEquals("ИКСС", facultyShortName("Факультет инфокоммуникационных сетей и систем"))
    }

    @Test
    fun `case and stray spaces do not stop the match`() {
        assertEquals("ИТПИ", facultyShortName("  факультет  информационных технологий и программной инженерии "))
    }

    @Test
    fun `an abbreviation or an unknown name stays as it came`() {
        assertEquals("ИСиТ", facultyShortName("ИСиТ"))
        assertEquals("Гуманитарный факультет", facultyShortName("Гуманитарный факультет"))
    }
}
