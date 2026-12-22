package org.bonchhub.community

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.bonchhub.community.core.appentry.AppEntryReporter
import org.bonchhub.community.core.appentry.AppPresenceReporter
import org.bonchhub.community.core.designsystem.theme.BonchHubTheme
import org.bonchhub.community.core.notifications.BonchNotifier
import org.bonchhub.community.core.notifications.push.PushTokenRegistrar
import org.bonchhub.community.core.winter.LocalWinterWeather
import org.bonchhub.community.core.winter.rememberWinterWeather
import org.bonchhub.community.feature.identitylink.domain.identityLinkCodeOf
import org.bonchhub.community.feature.onboarding.ui.OnboardingGate
import org.bonchhub.community.feature.onboarding.ui.OnboardingViewModel
import org.bonchhub.community.feature.username.domain.usernameLinkOf
import org.bonchhub.community.feature.notifications.data.LessonReminderScheduler
import org.bonchhub.community.feature.widgets.data.WidgetUpdateScheduler
import org.bonchhub.community.core.settings.AppSettings
import org.bonchhub.community.core.ui.LocalHaptics
import org.bonchhub.community.core.ui.applySystemBarStyle
import org.bonchhub.community.core.ui.holdDrawingUntil
import org.bonchhub.community.core.ui.isDark
import org.bonchhub.community.core.ui.rememberBonchHaptics
import org.bonchhub.community.core.ui.withAppLocale
import org.bonchhub.community.navigation.BonchHubApp
import org.bonchhub.community.navigation.followedAppLinkOf
import org.bonchhub.community.navigation.resolveAppLink
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appEntryReporter: AppEntryReporter

    @Inject
    lateinit var appPresenceReporter: AppPresenceReporter

    @Inject
    lateinit var pushTokenRegistrar: PushTokenRegistrar

    @Inject
    lateinit var reminderScheduler: LessonReminderScheduler

    @Inject
    lateinit var calendarSync: org.bonchhub.community.feature.calendarsync.data.CalendarSyncService

    @Inject
    lateinit var widgetScheduler: WidgetUpdateScheduler

    private val shellViewModel: AppShellViewModel by viewModels()

    private val onboardingViewModel: OnboardingViewModel by viewModels()

    private var pushLinks by androidx.compose.runtime.mutableStateOf<List<String>?>(null)

    private var identityLinkCode by androidx.compose.runtime.mutableStateOf<String?>(null)

    private var usernameLink by androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withAppLocale())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        holdFirstFrameUntilSettingsAreRead()
        if (savedInstanceState == null) {
            pushLinks = pushLinksOf(intent)
            identityLinkCode = linkCodeOf(intent)
            usernameLink = usernameOf(intent)
            showOnboardingIfRequested(intent)
        } else {
            pushLinks = savedInstanceState.getStringArray(STATE_PUSH_LINKS)?.toList()
            identityLinkCode = savedInstanceState.getString(STATE_IDENTITY_LINK_CODE)
            usernameLink = savedInstanceState.getString(STATE_USERNAME_LINK)
        }

        setContent {
            val settings by shellViewModel.settings.collectAsStateWithLifecycle()
            val onboarding by onboardingViewModel.gate.collectAsStateWithLifecycle()
            val resolved = settings ?: AppSettings()
            val darkTheme = resolved.theme.isDark()
            val darkBars = darkTheme || onboarding is OnboardingGate.Shown

            DisposableEffect(darkBars) {
                applySystemBarStyle(darkBehindStatusBar = darkBars, darkBehindNavigationBar = darkBars)
                onDispose {}
            }

            BonchHubTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(
                    LocalHaptics provides rememberBonchHaptics(resolved.hapticsEnabled),
                    LocalWinterWeather provides rememberWinterWeather(resolved.snowEnabled),
                ) {
                    BonchHubApp(
                        pushLink = pushLinks?.let(::resolveAppLink),
                        onPushLinkHandled = { pushLinks = null },
                        identityLinkCode = identityLinkCode,
                        onIdentityLinkHandled = { identityLinkCode = null },
                        usernameLink = usernameLink,
                        onUsernameLinkHandled = { usernameLink = null },
                        tabOrder = resolved.tabOrder,
                        onTabOrderChanged = shellViewModel::onTabOrderChanged,
                        feedTabEnabled = resolved.feedTabEnabled,
                    )
                }
            }
        }
    }

    private fun holdFirstFrameUntilSettingsAreRead() {
        findViewById<View>(android.R.id.content).holdDrawingUntil {
            shellViewModel.settings.value != null && onboardingViewModel.gate.value != OnboardingGate.Undecided
        }
    }

    override fun onStart() {
        super.onStart()
        appEntryReporter.reportOnce()
        pushTokenRegistrar.syncIfNeeded()
        reminderScheduler.reschedule()
        calendarSync.scheduleUpdate()
        widgetScheduler.refresh(fetch = true)
        appPresenceReporter.onForeground()
    }

    override fun onStop() {
        super.onStop()
        appPresenceReporter.onBackground()
        widgetScheduler.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pushLinksOf(intent)?.let { pushLinks = it }
        linkCodeOf(intent)?.let { identityLinkCode = it }
        usernameOf(intent)?.let { usernameLink = it }
        showOnboardingIfRequested(intent)
    }

    private fun showOnboardingIfRequested(intent: Intent?) {
        if (BuildConfig.DEBUG && intent?.getBooleanExtra(EXTRA_ONBOARDING_DEMO, false) == true) {
            onboardingViewModel.presentDemo()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pushLinks?.let { outState.putStringArray(STATE_PUSH_LINKS, it.toTypedArray()) }
        identityLinkCode?.let { outState.putString(STATE_IDENTITY_LINK_CODE, it) }
        usernameLink?.let { outState.putString(STATE_USERNAME_LINK, it) }
    }

    private fun pushLinksOf(intent: Intent?): List<String>? =
        (
            intent?.getStringArrayExtra(BonchNotifier.EXTRA_LINKS)?.toList()
                ?: followedLinkOf(intent)?.let(::listOf)
                ?: calendarEventLinkOf(intent)?.let(::listOf)
            )
            ?.takeIf { resolveAppLink(it) != null }

    private fun calendarEventLinkOf(intent: Intent?): String? {
        if (intent?.action != android.provider.CalendarContract.ACTION_HANDLE_CUSTOM_EVENT) return null
        return org.bonchhub.community.navigation.calendarEventLinkOf(
            intent.getStringExtra(android.provider.CalendarContract.EXTRA_CUSTOM_APP_URI),
        )
    }

    private fun followedLinkOf(intent: Intent?): String? {
        if (intent == null || (intent.action != null && intent.action != Intent.ACTION_VIEW)) return null
        return followedAppLinkOf(intent.dataString, BuildConfig.LINK_SCHEME)
    }

    private fun linkCodeOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        return identityLinkCodeOf(intent.dataString)
    }

    private fun usernameOf(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        return usernameLinkOf(intent.dataString)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        window.requestFastestRefreshRate()
    }
}

private const val STATE_PUSH_LINKS = "pending.pushLinks"
private const val STATE_IDENTITY_LINK_CODE = "pending.identityLinkCode"
private const val STATE_USERNAME_LINK = "pending.usernameLink"
private const val EXTRA_ONBOARDING_DEMO = "onboarding_demo"

private fun Window.requestFastestRefreshRate() {
    val display = decorView.display ?: return
    val current = display.mode
    val fastest = display.supportedModes
        .filter {
            it.physicalWidth == current.physicalWidth &&
                it.physicalHeight == current.physicalHeight
        }
        .maxByOrNull { it.refreshRate }
        ?: return

    if (fastest.modeId != current.modeId) {
        attributes = attributes.apply { preferredDisplayModeId = fastest.modeId }
    }
}
