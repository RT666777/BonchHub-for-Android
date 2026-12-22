package org.bonchhub.community.feature.widgets.ui.config

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import org.bonchhub.community.feature.widgets.domain.WidgetKind
import org.bonchhub.community.feature.widgets.domain.WidgetSnapshot
import org.bonchhub.community.feature.widgets.ui.BonchGlanceTheme
import org.bonchhub.community.feature.widgets.ui.NextLessonContent
import org.bonchhub.community.feature.widgets.ui.TodayContent
import kotlinx.coroutines.CancellationException
import kotlin.math.min

@Composable
internal fun WidgetPreview(
    kind: WidgetKind,
    snapshot: WidgetSnapshot,
    size: DpSize,
    maxWidth: Dp,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var views by remember { mutableStateOf<RemoteViews?>(null) }
    LaunchedEffect(kind, snapshot, size) {
        views = try {
            SnapshotWidget(kind, snapshot).compose(context = context, size = size)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            views
        }
    }

    val scale = min(1f, min(maxWidth / size.width, maxHeight / size.height))
    Box(
        modifier = modifier.size(size.width * scale, size.height * scale),
        contentAlignment = Alignment.Center,
    ) {
        val current = views ?: return@Box
        AndroidView(
            factory = ::PreviewFrame,
            update = { frame ->
                runCatching { current.apply(frame.context, frame) }.onSuccess { view ->
                    frame.removeAllViews()
                    frame.addView(view)
                }
            },
            modifier = Modifier
                .requiredSize(size)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
    }
}

private class SnapshotWidget(
    private val kind: WidgetKind,
    private val snapshot: WidgetSnapshot,
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            BonchGlanceTheme(snapshot.theme, snapshot.config, snapshot.wallpaper) {
                when (kind) {
                    WidgetKind.NEXT_LESSON -> NextLessonContent(snapshot)
                    WidgetKind.TODAY -> TodayContent(snapshot)
                }
            }
        }
    }
}

private class PreviewFrame(context: Context) : FrameLayout(context) {
    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = true
}
