package org.bonchhub.community.core.designsystem.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

object BonchMotion {
    val Slide: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = SLIDE_DAMPING,
        stiffness = SLIDE_STIFFNESS,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )

    val SlideScroll: AnimationSpec<Float> = spring(
        dampingRatio = SLIDE_DAMPING,
        stiffness = SLIDE_STIFFNESS,
    )

    val Expand: FiniteAnimationSpec<IntSize> = spring(
        dampingRatio = 1f,
        stiffness = SLIDE_STIFFNESS,
        visibilityThreshold = IntSize.VisibilityThreshold,
    )

    val Rebound: AnimationSpec<Float> = spring(
        dampingRatio = REBOUND_DAMPING,
        stiffness = REBOUND_STIFFNESS,
    )

    val Effects: FiniteAnimationSpec<Float> = spring(
        dampingRatio = EFFECTS_DAMPING,
        stiffness = EFFECTS_STIFFNESS,
    )

    val EffectsColor: FiniteAnimationSpec<Color> = spring(
        dampingRatio = EFFECTS_DAMPING,
        stiffness = EFFECTS_STIFFNESS,
    )

    val Progress: FiniteAnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = SLIDE_STIFFNESS,
    )

    val Resize: FiniteAnimationSpec<Dp> = spring(
        dampingRatio = 1f,
        stiffness = SLIDE_STIFFNESS,
        visibilityThreshold = Dp.VisibilityThreshold,
    )

    val Nav: FiniteAnimationSpec<IntOffset> = spring(
        dampingRatio = NAV_DAMPING,
        stiffness = NAV_STIFFNESS,
        visibilityThreshold = IntOffset.VisibilityThreshold,
    )

    val NavScroll: AnimationSpec<Float> = spring(
        dampingRatio = NAV_DAMPING,
        stiffness = NAV_STIFFNESS,
    )

    val NavigationBar: AnimationSpec<Float> = spring(
        dampingRatio = NAV_BAR_DAMPING,
        stiffness = NAV_BAR_STIFFNESS,
    )

    val FadeThroughOut: FiniteAnimationSpec<Float> =
        tween(FADE_THROUGH_OUT_MILLIS, easing = FastOutLinearInEasing)

    const val FadeThroughOutMillis = FADE_THROUGH_OUT_MILLIS

    val FadeThroughIn: FiniteAnimationSpec<Float> = tween(
        durationMillis = FADE_THROUGH_IN_MILLIS,
        delayMillis = FADE_THROUGH_OUT_MILLIS,
        easing = LinearOutSlowInEasing,
    )

    const val FadeThroughScale = 0.99f

    val Burst: AnimationSpec<Float> = spring(
        dampingRatio = BURST_DAMPING,
        stiffness = BURST_STIFFNESS,
    )

    const val BurstHoldMillis = 450L

    val BurstAway: FiniteAnimationSpec<Float> = tween(BURST_AWAY_MILLIS, easing = FastOutLinearInEasing)

    val Sheet: AnimationSpec<Float> = spring(
        dampingRatio = SHEET_DAMPING,
        stiffness = NAV_STIFFNESS,
    )

    val Onboarding: AnimationSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = ONBOARDING_STIFFNESS,
        visibilityThreshold = ONBOARDING_THRESHOLD,
    )

    val OnboardingLeave: FiniteAnimationSpec<Float> =
        tween(ONBOARDING_LEAVE_MILLIS, easing = FastOutSlowInEasing)

    val Shake: AnimationSpec<Float> = spring(
        dampingRatio = SHAKE_DAMPING,
        stiffness = SHAKE_STIFFNESS,
    )
}

private const val ONBOARDING_STIFFNESS = 93.4f
private const val ONBOARDING_LEAVE_MILLIS = 400
private const val ONBOARDING_THRESHOLD = 0.001f
private const val SLIDE_DAMPING = 0.8f
private const val SLIDE_STIFFNESS = 200f
private const val REBOUND_DAMPING = 0.9f
private const val REBOUND_STIFFNESS = 700f
private const val EFFECTS_DAMPING = 1f
private const val EFFECTS_STIFFNESS = 1600f
private const val NAV_DAMPING = 0.8f
private const val NAV_STIFFNESS = 380f
private const val SHEET_DAMPING = 1f
private const val SHAKE_DAMPING = 0.25f
private const val SHAKE_STIFFNESS = 1500f
private const val NAV_BAR_DAMPING = 0.9f
private const val NAV_BAR_STIFFNESS = 700f
private const val FADE_THROUGH_OUT_MILLIS = 90
private const val FADE_THROUGH_IN_MILLIS = 210
private const val BURST_DAMPING = 0.55f
private const val BURST_STIFFNESS = 247f
private const val BURST_AWAY_MILLIS = 300
