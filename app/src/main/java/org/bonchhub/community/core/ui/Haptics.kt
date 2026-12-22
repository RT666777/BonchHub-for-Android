package org.bonchhub.community.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Stable
class BonchHaptics internal constructor(private val feedback: HapticFeedback?) {
    fun tick() = perform(HapticFeedbackType.SegmentTick)

    fun toggle(enabled: Boolean) =
        perform(if (enabled) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)

    fun confirm() = perform(HapticFeedbackType.Confirm)

    fun threshold() = perform(HapticFeedbackType.GestureThresholdActivate)

    fun reject() = perform(HapticFeedbackType.Reject)

    private fun perform(type: HapticFeedbackType) {
        feedback?.performHapticFeedback(type)
    }

    companion object {
        val Silent = BonchHaptics(feedback = null)
    }
}

val LocalHaptics = staticCompositionLocalOf { BonchHaptics.Silent }

@Composable
fun rememberBonchHaptics(enabled: Boolean): BonchHaptics {
    val feedback = LocalHapticFeedback.current
    return remember(enabled, feedback) {
        if (enabled) BonchHaptics(feedback) else BonchHaptics.Silent
    }
}
