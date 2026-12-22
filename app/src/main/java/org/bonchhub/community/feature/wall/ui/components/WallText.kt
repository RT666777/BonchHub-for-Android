package org.bonchhub.community.feature.wall.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.bonchhub.community.R
import org.bonchhub.community.core.video.data.VideoPreparationException
import org.bonchhub.community.core.video.data.VideoUploadException
import org.bonchhub.community.feature.wall.data.AttachmentsUploadException
import org.bonchhub.community.feature.wall.domain.PhotoPreparationException
import org.bonchhub.community.feature.wall.domain.WallDateLabel
import org.bonchhub.community.feature.wall.domain.WallException
import org.bonchhub.community.feature.wall.domain.wallDateLabel
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RussianLocale = Locale.forLanguageTag("ru-RU")
private val TimeFormatter = DateTimeFormatter.ofPattern("HH:mm", RussianLocale)
private val DayMonthFormatter = DateTimeFormatter.ofPattern("d MMMM", RussianLocale)

private val DayMonthYearFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", RussianLocale)

@Composable
fun wallDateText(instant: Instant, now: Instant): String {
    val label = wallDateLabel(instant, now)
    val time = TimeFormatter.format(label.at)
    return when (label) {
        is WallDateLabel.Today -> stringResource(R.string.wall_date_today, time)
        is WallDateLabel.Yesterday -> stringResource(R.string.wall_date_yesterday, time)
        is WallDateLabel.ThisYear -> stringResource(R.string.wall_date_on, DayMonthFormatter.format(label.at), time)
        is WallDateLabel.Earlier -> stringResource(R.string.wall_date_on, DayMonthYearFormatter.format(label.at), time)
    }
}

@Composable
fun wallErrorText(error: Throwable): String = wallErrorMessage(error, LocalContext.current)

fun wallErrorMessage(error: Throwable, context: Context): String = when (error) {
    is WallException.Refused -> error.serverMessage
    is WallException.NotFound -> context.getString(R.string.wall_error_not_found)
    is WallException.SignInRequired -> context.getString(R.string.wall_error_sign_in)
    is WallException.PhotoUnavailable -> context.getString(R.string.wall_error_photo_unavailable)
    is AttachmentsUploadException -> error.reason?.let { videoFailureMessage(it, context) }
        ?: context.getString(R.string.wall_error_photos_upload)
    is PhotoPreparationException -> context.getString(R.string.wall_error_photo_prepare)
    else -> context.getString(R.string.wall_error_network)
}

fun videoFailureMessage(error: Throwable, context: Context): String? = when (error) {
    is VideoPreparationException -> context.getString(
        when (error.reason) {
            VideoPreparationException.Reason.UNREADABLE -> R.string.video_error_unreadable
            VideoPreparationException.Reason.TOO_LONG -> R.string.video_error_too_long
            VideoPreparationException.Reason.DISK_FULL -> R.string.video_error_disk_full
        },
    )
    is VideoUploadException.Refused -> error.serverMessage
    is VideoUploadException.Unavailable -> context.getString(R.string.video_error_upload)
    else -> null
}
