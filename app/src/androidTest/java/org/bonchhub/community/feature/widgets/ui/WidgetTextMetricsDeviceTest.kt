package org.bonchhub.community.feature.widgets.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetTextMetricsDeviceTest {
    @Test
    fun estimatesAreNeverUnderAndNotFarOverTheRealWidth() {
        val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
        val failures = mutableListOf<String>()
        Samples.forEach { text ->
            listOf(false, true).forEach { bold ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    textSize = 16 * density
                }
                val real = paint.measureText(text) / density
                val estimate = textWidth(text, 16.sp, 1f, bold)
                val ratio = estimate / real
                Log.i("WidgetTextMetrics", "%.3f bold=%s %s".format(ratio, bold, text))
                if (ratio < 1f || ratio > MAX_OVERESTIMATE) failures += "%.3f bold=%s «%s»".format(ratio, bold, text)
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun dumpAdvances() {
        val chars = Alphabet
        listOf(false, true).forEach { bold ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                textSize = 1000f
            }
            val widths = FloatArray(chars.length)
            paint.getTextWidths(chars, widths)
            Log.i("WidgetAdvances", (if (bold) "B " else "R ") + chars.indices.joinToString(" ") { "${chars[it]}=${widths[it].toInt()}" })
        }
    }

    private companion object {
        const val Alphabet = "абвгдеёжзийклмнопрстуфхцчшщъыьэюяАБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ" +
            "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789" +
            ".,:;!?-–—·/()№«»'\"+%"

        const val MAX_OVERESTIMATE = 1.1f

        val Samples = listOf(
            "10:45", "0:00:00", "–12:20", "513/1", "116/1", "№3",
            "Отметьтесь", "Можно отметиться", "Отмечено", "Автоотметка",
            "Завтра, чт 17 сент. · 2 пара", "До начала · 10:45", "Сегодня", "ср, 16 сент.",
            "Философия", "Управление данными", "Базы данных", "Теория вероятностей",
            "Лабораторная · Лебедев К. О.", "Практика · Романова Т. А.", "Лекция",
            "Физическая культура и спорт", "Иностранный язык", "ИКТ-11", "ИСТ-2522",
            "Расписание ещё не загружено", "Откройте приложение, чтобы обновить",
            "Ещё 2 пары · до 18:05", "Прошли 2 пары",
            "ЖШЩЮ жшщюмы", "Экзамен", "Консультация",
        )
    }
}
