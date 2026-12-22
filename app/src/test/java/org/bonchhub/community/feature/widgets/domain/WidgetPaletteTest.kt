package org.bonchhub.community.feature.widgets.domain

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.bonchhub.community.core.designsystem.theme.DarkColorScheme
import org.bonchhub.community.core.designsystem.theme.DarkLessonPalette
import org.bonchhub.community.core.designsystem.theme.LessonPalette
import org.bonchhub.community.core.designsystem.theme.LightColorScheme
import org.bonchhub.community.core.designsystem.theme.LightLessonPalette
import org.bonchhub.community.feature.widgets.ui.HIGHLIGHT_TINT
import org.bonchhub.community.feature.widgets.ui.tintedWith
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class WidgetPaletteTest {
    @Test
    fun `the light preview colours are the light scheme`() {
        assertPalette("values", LightColorScheme, LightLessonPalette)
    }

    @Test
    fun `the dark preview colours are the dark scheme`() {
        assertPalette("values-night", DarkColorScheme, DarkLessonPalette)
    }

    private fun assertPalette(valuesDir: String, scheme: ColorScheme, lessons: LessonPalette) {
        val declared = readColors(valuesDir)
        val expected = mapOf(
            "widget_preview_surface_container" to scheme.surfaceContainer,
            "widget_preview_on_surface" to scheme.onSurface,
            "widget_preview_on_surface_variant" to scheme.onSurfaceVariant,
            "widget_preview_outline_variant" to scheme.outlineVariant,
            "widget_preview_lecture" to lessons.lecture.accent,
            "widget_preview_practice" to lessons.practice.accent,
            "widget_preview_lab" to lessons.lab.accent,
            "widget_preview_lecture_highlight" to
                scheme.surfaceContainerHigh.tintedWith(lessons.lecture.accent, HIGHLIGHT_TINT),
        ).mapValues { it.value.toHex() }
        assertEquals(expected.toSortedMap().toString(), declared.toSortedMap().toString())
        assertEquals(expected.keys, declared.keys)
    }

    private fun readColors(valuesDir: String): Map<String, String> {
        val file = File(moduleDir, "src/main/res/$valuesDir/colors_widget.xml")
        val pattern = Regex("""<color name="([^"]+)">#([0-9A-Fa-f]{8})</color>""")
        return pattern.findAll(file.readText())
            .associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    private fun Color.toHex(): String = "%08X".format(value.shr(32).toInt())

    private val moduleDir: File
        get() = generateSequence(File(System.getProperty("user.dir").orEmpty())) { it.parentFile }
            .map { if (it.name == "app") it else File(it, "app") }
            .first { File(it, "src/main/res").isDirectory }
}
