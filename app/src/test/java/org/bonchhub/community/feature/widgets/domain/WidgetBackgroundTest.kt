package org.bonchhub.community.feature.widgets.domain

import androidx.compose.ui.graphics.Color
import org.bonchhub.community.core.designsystem.theme.DarkAccentPalette
import org.bonchhub.community.core.designsystem.theme.DarkColorScheme
import org.bonchhub.community.core.designsystem.theme.LightAccentPalette
import org.bonchhub.community.core.designsystem.theme.DarkLessonPalette
import org.bonchhub.community.core.designsystem.theme.LessonPalette
import org.bonchhub.community.core.designsystem.theme.LightColorScheme
import org.bonchhub.community.core.designsystem.theme.LightLessonPalette
import org.bonchhub.community.core.settings.ThemeChoice
import org.bonchhub.community.feature.widgets.ui.HIGHLIGHT_TINT
import org.bonchhub.community.feature.widgets.ui.tintedWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class WidgetBackgroundTest {
    @Test
    fun `every style survives being written and read back`() {
        WidgetBackground.entries.forEach { assertEquals(it, widgetBackgroundOf(it.name)) }
    }

    @Test
    fun `nothing stored, or a name this build does not know, is the solid card`() {
        assertEquals(WidgetBackground.SOLID, widgetBackgroundOf(null))
        assertEquals(WidgetBackground.SOLID, widgetBackgroundOf("BLURRED"))
        assertEquals(WidgetBackground.SOLID, widgetBackgroundOf("transparent"))
    }

    @Test
    fun `on a card the app's theme decides, whatever the wallpaper`() {
        listOf(WidgetBackground.SOLID, WidgetBackground.TRANSLUCENT).forEach { background ->
            assertFalse(auto(background, ThemeChoice.LIGHT, systemIsNight = true, WallpaperTone.DARK))
            assertTrue(auto(background, ThemeChoice.DARK, systemIsNight = false, WallpaperTone.LIGHT))
            assertTrue(auto(background, ThemeChoice.SYSTEM, systemIsNight = true, WallpaperTone.LIGHT))
        }
    }

    @Test
    fun `with no card the wallpaper decides, over the app's theme`() {
        assertTrue(auto(WidgetBackground.TRANSPARENT, ThemeChoice.LIGHT, systemIsNight = false, WallpaperTone.DARK))
        assertFalse(auto(WidgetBackground.TRANSPARENT, ThemeChoice.DARK, systemIsNight = true, WallpaperTone.LIGHT))
    }

    @Test
    fun `with no card and an unreadable wallpaper the theme is the fallback`() {
        assertTrue(auto(WidgetBackground.TRANSPARENT, ThemeChoice.DARK, systemIsNight = false, wallpaper = null))
        assertFalse(auto(WidgetBackground.TRANSPARENT, ThemeChoice.SYSTEM, systemIsNight = false, wallpaper = null))
    }

    @Test
    fun `colours fixed for one widget win over the wallpaper and the app's theme`() {
        WidgetBackground.entries.forEach { background ->
            assertTrue(
                widgetUsesDarkScheme(background, WidgetTheme.DARK, ThemeChoice.LIGHT, systemIsNight = false, WallpaperTone.LIGHT),
            )
            assertFalse(
                widgetUsesDarkScheme(background, WidgetTheme.LIGHT, ThemeChoice.DARK, systemIsNight = true, WallpaperTone.DARK),
            )
        }
    }

    @Test
    fun `the wallpaper is read only where its tone can change the drawing`() {
        assertTrue(WidgetConfig(background = WidgetBackground.TRANSPARENT).readsWallpaper())
        assertFalse(WidgetConfig(background = WidgetBackground.TRANSPARENT, theme = WidgetTheme.DARK).readsWallpaper())
        assertFalse(WidgetConfig(background = WidgetBackground.TRANSLUCENT).readsWallpaper())
    }

    private fun auto(
        background: WidgetBackground,
        theme: ThemeChoice,
        systemIsNight: Boolean,
        wallpaper: WallpaperTone?,
    ) = widgetUsesDarkScheme(background, WidgetTheme.APP, theme, systemIsNight, wallpaper)

    @Test
    fun `the translucent card keeps its text legible over the worst wallpaper for each scheme`() {
        val cases = listOf(
            Triple(LightColorScheme, LightAccentPalette, Color.Black),
            Triple(DarkColorScheme, DarkAccentPalette, Color.White),
        )
        cases.forEach { (scheme, _, backdrop) ->
            val card = composite(scheme.surfaceContainer, backdrop, TRANSLUCENT_CARD_ALPHA)
            assertAtLeast(4.5, contrast(scheme.onSurface, card), "onSurface")
            assertAtLeast(4.5, contrast(scheme.onSurfaceVariant, card), "onSurfaceVariant")
        }
    }

    @Test
    fun `every lesson type's highlighted row keeps its text legible`() {
        val cases = listOf(
            LightColorScheme to LightLessonPalette,
            DarkColorScheme to DarkLessonPalette,
        )
        cases.forEach { (scheme, palette) ->
            palette.families().forEach { (name, accent) ->
                val row = scheme.surfaceContainerHigh.tintedWith(accent, HIGHLIGHT_TINT)
                assertAtLeast(4.5, contrast(scheme.onSurface, row), "$name onSurface")
                assertAtLeast(4.5, contrast(scheme.onSurfaceVariant, row), "$name onSurfaceVariant")
            }
        }
    }

    private fun LessonPalette.families() = listOf(
        "lecture" to lecture.accent,
        "practice" to practice.accent,
        "lab" to lab.accent,
        "exam" to exam.accent,
        "consultation" to consultation.accent,
        "other" to other.accent,
    )

    @Test
    fun `the alpha is the floor rather than a preference`() {
        val card = composite(LightColorScheme.surfaceContainer, Color.Black, TRANSLUCENT_CARD_ALPHA - 0.03f)
        assertTrue(contrast(LightColorScheme.onSurfaceVariant, card) < 4.5)
    }

    private fun assertAtLeast(expected: Double, actual: Double, role: String) {
        assertTrue("$role: $actual < $expected", actual >= expected)
    }

    private fun composite(foreground: Color, backdrop: Color, alpha: Float): Color {
        fun channel(f: Float, b: Float) = ((f * alpha + b * (1 - alpha)) * 255).roundToInt() / 255f
        return Color(
            red = channel(foreground.red, backdrop.red),
            green = channel(foreground.green, backdrop.green),
            blue = channel(foreground.blue, backdrop.blue),
        )
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(color: Color): Double {
        fun linear(c: Float): Double =
            if (c <= 0.04045f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }
}
