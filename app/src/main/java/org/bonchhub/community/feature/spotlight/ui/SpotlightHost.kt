package org.bonchhub.community.feature.spotlight.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import org.bonchhub.community.core.ui.openUrl
import org.bonchhub.community.feature.announcements.ui.AnnouncementLinkTarget
import org.bonchhub.community.feature.announcements.ui.announcementLinkTarget
import org.bonchhub.community.feature.spotlight.domain.SpotlightCenter
import org.bonchhub.community.feature.spotlight.domain.SpotlightOutcome
import org.bonchhub.community.feature.spotlight.domain.SpotlightPresentation
import org.bonchhub.community.navigation.AppLink
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SpotlightViewModel @Inject constructor(val center: SpotlightCenter) : ViewModel()

@Composable
fun spotlightPresentation(viewModel: SpotlightViewModel = hiltViewModel()): State<SpotlightPresentation?> =
    viewModel.center.presentation.collectAsStateWithLifecycle()

@Composable
fun SpotlightHost(
    tabSlug: String?,
    obstructed: Boolean,
    onOpenAppLink: (AppLink) -> Unit,
    viewModel: SpotlightViewModel = hiltViewModel(),
) {
    val center = viewModel.center
    val presentation by spotlightPresentation(viewModel)

    val focused = LocalWindowInfo.current.isWindowFocused
    val resumed = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
        .isAtLeast(Lifecycle.State.RESUMED)
    val presentable = focused && resumed && !obstructed
    DisposableEffect(presentable) {
        center.setPresentable(presentable)
        onDispose { center.setPresentable(false) }
    }

    LaunchedEffect(Unit) { center.start() }

    DisposableEffect(center) {
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = center.onForeground()

            override fun onStop(owner: LifecycleOwner) = center.onBackground()
        }
        val lifecycle = ProcessLifecycleOwner.get().lifecycle
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tabSlug) { tabSlug?.let(center::tabOpened) }

    val context = LocalContext.current
    presentation?.let { shown ->
        val spotlight = shown.spotlight
        val target = announcementLinkTarget(spotlight.action?.link)
        key(spotlight.id) {
            SpotlightSheet(
                presentation = shown,
                hasAction = target != null,
                onSubmit = { answers -> center.submit(spotlight.id, answers) },
                onFinished = { outcome ->
                    center.finished(spotlight.id, outcome)
                    if (outcome == SpotlightOutcome.ACTION) {
                        when (target) {
                            is AnnouncementLinkTarget.InApp -> onOpenAppLink(target.link)
                            is AnnouncementLinkTarget.Web -> context.openUrl(target.url)
                            null -> Unit
                        }
                    }
                },
            )
        }
    }
}
