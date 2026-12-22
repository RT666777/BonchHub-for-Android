package org.bonchhub.community.feature.navigator.domain

class PlaceOutline private constructor(
    val pathData: String,
    private val rings: List<FloatArray>,
    val bounds: MapRect,
) {
    fun contains(point: MapPoint): Boolean {
        if (!bounds.contains(point)) return false
        var inside = false
        for (ring in rings) {
            var j = ring.size - 2
            var i = 0
            while (i < ring.size) {
                val xi = ring[i]
                val yi = ring[i + 1]
                val xj = ring[j]
                val yj = ring[j + 1]
                if ((yi > point.y) != (yj > point.y) &&
                    point.x < (xj - xi) * (point.y - yi) / (yj - yi) + xi
                ) {
                    inside = !inside
                }
                j = i
                i += 2
            }
        }
        return inside
    }

    val area: Float get() = bounds.width * bounds.height

    companion object {
        fun parse(pathData: String): PlaceOutline? {
            val rings = SvgPathFlattener(pathData).flatten().filter { it.size >= 6 }
            if (rings.isEmpty()) return null
            var left = Float.MAX_VALUE
            var top = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var bottom = -Float.MAX_VALUE
            for (ring in rings) {
                for (i in ring.indices step 2) {
                    left = minOf(left, ring[i])
                    right = maxOf(right, ring[i])
                    top = minOf(top, ring[i + 1])
                    bottom = maxOf(bottom, ring[i + 1])
                }
            }
            return PlaceOutline(pathData, rings, MapRect(left, top, right, bottom))
        }
    }
}

private class SvgPathFlattener(private val data: String) {
    private var index = 0
    private val rings = mutableListOf<FloatArray>()
    private var current = ArrayList<Float>()

    private var x = 0f
    private var y = 0f
    private var startX = 0f
    private var startY = 0f
    private var lastControlX = 0f
    private var lastControlY = 0f

    fun flatten(): List<FloatArray> {
        var command = ' '
        while (true) {
            skipSeparators()
            if (index >= data.length) break
            val c = data[index]
            if (c.isLetter()) {
                command = c
                index++
            } else if (command == ' ' || command == 'Z' || command == 'z') {
                closeRing()
                return rings
            }
            if (!apply(command)) {
                closeRing()
                return rings
            }
            if (command == 'M') command = 'L'
            if (command == 'm') command = 'l'
        }
        closeRing()
        return rings
    }

    private fun apply(command: Char): Boolean {
        val relative = command.isLowerCase()
        val baseX = if (relative) x else 0f
        val baseY = if (relative) y else 0f
        when (command.uppercaseChar()) {
            'M' -> {
                val nx = number() ?: return false
                val ny = number() ?: return false
                closeRing()
                x = baseX + nx
                y = baseY + ny
                startX = x
                startY = y
                current.add(x); current.add(y)
                lastControlX = x; lastControlY = y
            }
            'L' -> lineTo(baseX + (number() ?: return false), baseY + (number() ?: return false))
            'H' -> lineTo(baseX + (number() ?: return false), y)
            'V' -> lineTo(x, baseY + (number() ?: return false))
            'C' -> {
                val x1 = baseX + (number() ?: return false)
                val y1 = baseY + (number() ?: return false)
                val x2 = baseX + (number() ?: return false)
                val y2 = baseY + (number() ?: return false)
                val ex = baseX + (number() ?: return false)
                val ey = baseY + (number() ?: return false)
                cubicTo(x1, y1, x2, y2, ex, ey)
            }
            'S' -> {
                val x1 = 2 * x - lastControlX
                val y1 = 2 * y - lastControlY
                val x2 = baseX + (number() ?: return false)
                val y2 = baseY + (number() ?: return false)
                val ex = baseX + (number() ?: return false)
                val ey = baseY + (number() ?: return false)
                cubicTo(x1, y1, x2, y2, ex, ey)
            }
            'Q' -> {
                val cx = baseX + (number() ?: return false)
                val cy = baseY + (number() ?: return false)
                val ex = baseX + (number() ?: return false)
                val ey = baseY + (number() ?: return false)
                quadTo(cx, cy, ex, ey)
            }
            'T' -> {
                val cx = 2 * x - lastControlX
                val cy = 2 * y - lastControlY
                val ex = baseX + (number() ?: return false)
                val ey = baseY + (number() ?: return false)
                quadTo(cx, cy, ex, ey)
            }
            'A' -> {
                repeat(5) { number() ?: return false }
                lineTo(baseX + (number() ?: return false), baseY + (number() ?: return false))
            }
            'Z' -> {
                x = startX
                y = startY
                closeRing()
                current.add(x); current.add(y)
            }
            else -> return false
        }
        return true
    }

    private fun lineTo(nx: Float, ny: Float) {
        x = nx
        y = ny
        current.add(x); current.add(y)
        lastControlX = x; lastControlY = y
    }

    private fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, ex: Float, ey: Float) {
        val sx = x
        val sy = y
        for (step in 1..CURVE_STEPS) {
            val t = step / CURVE_STEPS.toFloat()
            val u = 1 - t
            current.add(u * u * u * sx + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t * t * t * ex)
            current.add(u * u * u * sy + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t * t * t * ey)
        }
        x = ex
        y = ey
        lastControlX = x2
        lastControlY = y2
    }

    private fun quadTo(cx: Float, cy: Float, ex: Float, ey: Float) {
        val sx = x
        val sy = y
        for (step in 1..CURVE_STEPS) {
            val t = step / CURVE_STEPS.toFloat()
            val u = 1 - t
            current.add(u * u * sx + 2 * u * t * cx + t * t * ex)
            current.add(u * u * sy + 2 * u * t * cy + t * t * ey)
        }
        x = ex
        y = ey
        lastControlX = cx
        lastControlY = cy
    }

    private fun closeRing() {
        if (current.size >= 6) rings += current.toFloatArray()
        current = ArrayList()
    }

    private fun skipSeparators() {
        while (index < data.length && (data[index].isWhitespace() || data[index] == ',')) index++
    }

    private fun number(): Float? {
        skipSeparators()
        val start = index
        if (index < data.length && (data[index] == '-' || data[index] == '+')) index++
        var seenDot = false
        var seenDigit = false
        while (index < data.length) {
            val c = data[index]
            when {
                c.isDigit() -> seenDigit = true
                c == '.' && !seenDot -> seenDot = true
                else -> break
            }
            index++
        }
        if (index < data.length && (data[index] == 'e' || data[index] == 'E')) {
            val mark = index
            index++
            if (index < data.length && (data[index] == '-' || data[index] == '+')) index++
            if (index < data.length && data[index].isDigit()) {
                while (index < data.length && data[index].isDigit()) index++
            } else {
                index = mark
            }
        }
        if (!seenDigit) {
            index = start
            return null
        }
        return data.substring(start, index).toFloatOrNull()
    }

    private companion object {
        const val CURVE_STEPS = 6
    }
}
