package org.bonchhub.community.core.winter

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

val LocalWinterWeather = staticCompositionLocalOf<WinterWeather?> { null }

@Stable
class WinterWeather internal constructor() {
    var isWinter by mutableStateOf(false)
        private set
    var isSnowing by mutableStateOf(false)
        private set
    internal var sky by mutableStateOf(WinterSky.at(LocalTime.now().hour))
        private set
    internal var sprites by mutableStateOf<SnowSprites?>(null)
        private set
    private var spriteDensity = 0f

    internal var snow: SnowSimulation? = null
        private set

    internal var frame = 0L
        private set
    private var lastFrameNanos = 0L
    private var lastShakeNanos = 0L

    internal fun update(isWinter: Boolean, allowsMotion: Boolean) {
        this.isWinter = isWinter
        isSnowing = isWinter && allowsMotion
    }

    internal fun refreshSky() {
        sky = WinterSky.at(LocalTime.now().hour)
    }

    internal suspend fun prepare(density: Float) {
        if (sprites != null && spriteDensity == density) return
        val made = withContext(Dispatchers.Default) { SnowSprites(density) }
        spriteDensity = density
        sprites = made
    }

    internal fun advance(nanos: Long, width: Float, height: Float) {
        val elapsed = nanos - lastFrameNanos
        if (elapsed in 0 until MIN_FRAME_NANOS || width <= 0f || height <= 0f) return
        lastFrameNanos = nanos
        val current = snow ?: SnowSimulation(width, height).also { snow = it }
        current.resize(width, height)
        current.step((elapsed / NANOS).coerceIn(0f, MAX_STEP_SECONDS))
        frame++
    }

    fun gust(towardStart: Boolean) {
        if (isSnowing) snow?.addGust(if (towardStart) -GESTURE_GUST else GESTURE_GUST)
    }

    fun puff(x: Float, y: Float, spread: Float) {
        if (isSnowing) snow?.puff(x, y, spread)
    }

    fun shakeGround() {
        val now = System.nanoTime()
        if (!isSnowing || now - lastShakeNanos < SHAKE_PAUSE_NANOS) return
        lastShakeNanos = now
        snow?.shakeGround()
    }

    companion object {
        internal val shared = WinterWeather()

        fun isAvailable(date: LocalDate = LocalDate.now()): Boolean = isWinterSeason(date)

        private const val NANOS = 1e9f
        private const val MIN_FRAME_NANOS = 10_000_000L
        private const val MAX_STEP_SECONDS = 0.05f
        private const val GESTURE_GUST = 230f
        private const val SHAKE_PAUSE_NANOS = 1_200_000_000L
    }
}

@Composable
fun rememberWinterWeather(isEnabled: Boolean): WinterWeather {
    val weather = remember { WinterWeather.shared }
    val context = LocalContext.current.applicationContext
    var isSeason by remember { mutableStateOf(WinterWeather.isAvailable()) }
    var allowsMotion by remember { mutableStateOf(allowsMotion(context)) }

    LifecycleStartEffect(context) {
        val refresh = {
            isSeason = WinterWeather.isAvailable()
            allowsMotion = allowsMotion(context)
            weather.refreshSky()
        }
        refresh()
        val power = context.getSystemService(PowerManager::class.java)
        val accessibility = context.getSystemService(AccessibilityManager::class.java)
        val saver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        val thermal = PowerManager.OnThermalStatusChangedListener { refresh() }
        val touch = AccessibilityManager.TouchExplorationStateChangeListener { refresh() }
        ContextCompat.registerReceiver(
            context,
            saver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        power?.addThermalStatusListener(context.mainExecutor, thermal)
        accessibility?.addTouchExplorationStateChangeListener(touch)
        onStopOrDispose {
            context.unregisterReceiver(saver)
            power?.removeThermalStatusListener(thermal)
            accessibility?.removeTouchExplorationStateChangeListener(touch)
        }
    }

    SideEffect { weather.update(isSeason && isEnabled, allowsMotion) }
    return weather
}

private fun allowsMotion(context: Context): Boolean {
    if (!ValueAnimator.areAnimatorsEnabled()) return false
    if (context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true) return false
    val power = context.getSystemService(PowerManager::class.java) ?: return true
    return !power.isPowerSaveMode && power.currentThermalStatus < PowerManager.THERMAL_STATUS_MODERATE
}
