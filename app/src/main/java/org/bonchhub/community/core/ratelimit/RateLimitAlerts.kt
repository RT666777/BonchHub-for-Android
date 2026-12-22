package org.bonchhub.community.core.ratelimit

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import org.bonchhub.community.core.network.ApiException
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RateLimitAlerts @Inject constructor(private val visibility: AppVisibility) {
    private val _notice = MutableStateFlow<RateLimitNotice?>(null)
    val notice: StateFlow<RateLimitNotice?> = _notice.asStateFlow()

    fun report(notice: RateLimitNotice) {
        if (notice.presentation != RateLimitPresentation.ALERT || !visibility.isForeground) return
        _notice.update { current -> mergedNotice(current, notice) }
    }

    fun dismiss(shown: RateLimitNotice) {
        _notice.compareAndSet(shown, null)
    }
}

internal fun mergedNotice(current: RateLimitNotice?, incoming: RateLimitNotice): RateLimitNotice {
    if (current == null || current.scope != incoming.scope) return incoming
    val currentRetry = current.retryAt ?: return incoming
    val incomingRetry = incoming.retryAt ?: return incoming
    return if (currentRetry > incomingRetry) incoming.copy(retryAt = currentRetry) else incoming
}

val Throwable.isShownAsRateLimitAlert: Boolean
    get() = (this as? ApiException)?.rateLimit?.presentation == RateLimitPresentation.ALERT

interface AppVisibility {
    val isForeground: Boolean
}

@Singleton
class ProcessAppVisibility @Inject constructor() : AppVisibility {
    override val isForeground: Boolean
        get() = ProcessLifecycleOwner.get().lifecycle.currentStateFlow.value.isAtLeast(Lifecycle.State.STARTED)
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RateLimitModule {
    @Binds
    abstract fun bindAppVisibility(impl: ProcessAppVisibility): AppVisibility
}
