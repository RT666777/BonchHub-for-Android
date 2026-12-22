package org.bonchhub.community.feature.awards.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import com.airbnb.lottie.AsyncUpdates
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.rememberLottieAnimatable
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.awards.data.AwardStickerLibrary
import org.bonchhub.community.feature.awards.data.AwardStickersEntryPoint
import org.bonchhub.community.feature.awards.domain.AwardSticker
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class AwardMedalPlayback {
    ONCE,

    LOOP,
}

@Composable
fun AwardMedal(
    sticker: AwardSticker,
    playback: AwardMedalPlayback,
    modifier: Modifier = Modifier,
    active: Boolean = true,
) {
    if (LocalInspectionMode.current) {
        Box(modifier)
        return
    }
    val library = rememberAwardStickerLibrary()
    var composition by remember(sticker.id) { mutableStateOf(library.cached(sticker)) }
    LaunchedEffect(sticker.id) {
        if (composition == null) composition = library.composition(sticker)
    }

    var played by rememberSaveable(sticker.id) { mutableStateOf(false) }

    Box(modifier) {
        AnimatedVisibility(
            visible = composition != null,
            enter = fadeIn(BonchMotion.Effects),
            exit = fadeOut(BonchMotion.Effects),
        ) {
            composition?.let { loaded ->
                MedalAnimation(
                    composition = loaded,
                    playback = playback,
                    active = active && !(playback == AwardMedalPlayback.ONCE && played),
                    onPassFinished = { played = true },
                )
            }
        }
    }
}

@Composable
private fun MedalAnimation(
    composition: LottieComposition,
    playback: AwardMedalPlayback,
    active: Boolean,
    onPassFinished: () -> Unit,
) {
    val animatable = rememberLottieAnimatable()
    val finished by rememberUpdatedState(onPassFinished)

    LaunchedEffect(composition, active, playback) {
        if (!active) {
            animatable.snapTo(composition, progress = 0f)
            return@LaunchedEffect
        }
        when (playback) {
            AwardMedalPlayback.LOOP ->
                animatable.animate(composition, iterations = LottieConstants.IterateForever)

            AwardMedalPlayback.ONCE -> AwardPlaybackSlots.withPermit {
                animatable.animate(composition, iterations = 1)
                finished()
            }
        }
    }

    LottieAnimation(
        composition = composition,
        progress = { if (active) animatable.progress else 0f },
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = if (animatable.isPlaying) CompositingStrategy.Auto else CompositingStrategy.Offscreen
            },
        asyncUpdates = AsyncUpdates.ENABLED,
    )
}

private object AwardPlaybackSlots {
    private val slots = Semaphore(permits = 6)

    suspend fun withPermit(block: suspend () -> Unit) = slots.withPermit { block() }
}

@Composable
private fun rememberAwardStickerLibrary(): AwardStickerLibrary {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        EntryPointAccessors.fromApplication(context, AwardStickersEntryPoint::class.java).awardStickerLibrary()
    }
}
