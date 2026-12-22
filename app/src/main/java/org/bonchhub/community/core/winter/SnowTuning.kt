package org.bonchhub.community.core.winter

internal object SnowTuning {
    const val FLAKE_COUNT = 124
    const val REFERENCE_AREA = 402f * 874f
    const val FLAKE_COUNT_LIMIT = 230

    const val CRYSTAL_COUNT = 6
    const val NEAR_COUNT = 3

    const val FAR_SHARE = 0.68f

    fun size(z: Float): Float = curve(z, SIZE)

    fun fallSpeed(z: Float): Float = curve(z, FALL)

    fun alpha(z: Float): Float = curve(z, ALPHA)

    fun softness(z: Float): Float = curve(z, SOFTNESS)

    fun windShare(z: Float): Float = 0.3f + 0.7f * z

    fun inertia(z: Float): Float = 0.28f + 0.55f * z

    const val GROUND_COLUMNS = 64

    const val GROUND_BASE = 4.6f
    const val GROUND_LIMIT = 14f

    const val GROUND_SETTLING = 95f

    fun curve(x: Float, points: FloatArray): Float {
        if (x <= points[0]) return points[1]
        for (i in 2 until points.size step 2) {
            if (x <= points[i]) {
                val share = (x - points[i - 2]) / (points[i] - points[i - 2])
                return points[i - 1] + (points[i + 1] - points[i - 1]) * share
            }
        }
        return points.last()
    }

    private val SIZE = floatArrayOf(0f, 1.8f, 0.35f, 3f, 0.6f, 5.6f, 0.78f, 16.5f, 1f, 34f)
    private val FALL = floatArrayOf(0f, 17f, 0.35f, 28f, 0.6f, 46f, 0.78f, 58f, 1f, 128f)
    private val ALPHA = floatArrayOf(0f, 0.45f, 0.35f, 0.7f, 0.6f, 0.9f, 0.78f, 0.95f, 0.9f, 0.24f, 1f, 0.16f)
    private val SOFTNESS = floatArrayOf(0f, 0.9f, 0.6f, 0.5f, 0.78f, 0.3f, 0.9f, 1f, 1f, 1f)
}
