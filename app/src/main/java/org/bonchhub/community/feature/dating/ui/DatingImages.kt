package org.bonchhub.community.feature.dating.ui

import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import coil3.ImageLoader
import coil3.asImage
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.request.crossfade
import coil3.size.pxOrElse
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.feature.dating.data.DATING_DEMO_SCHEME
import org.bonchhub.community.feature.dating.domain.DatingPhoto
import org.bonchhub.community.feature.messenger.ui.components.rememberMessengerImageLoader
import kotlin.math.max
import kotlin.math.min

@Composable
fun rememberDatingImageLoader(): ImageLoader {
    val messenger = rememberMessengerImageLoader()
    if (!BuildConfig.USE_MOCK_DATA) return messenger
    val context = LocalContext.current
    return remember(context) { demoLoader(context.applicationContext) }
}

private var demoLoaderInstance: ImageLoader? = null

private fun demoLoader(context: android.content.Context): ImageLoader =
    demoLoaderInstance ?: ImageLoader.Builder(context)
        .components { add(DemoArtFetcher.Factory()) }
        .crossfade(120)
        .build()
        .also { demoLoaderInstance = it }

@Composable
fun DatingPhotoView(
    photo: DatingPhoto?,
    modifier: Modifier = Modifier,
    full: Boolean = false,
    contentDescription: String? = null,
) {
    val loader = rememberDatingImageLoader()
    var failed by remember(photo?.id) { mutableStateOf(false) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (photo == null || failed) {
            Icon(
                imageVector = BonchIcons.Image,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(28.dp),
            )
        }
        if (photo != null) {
            AsyncImage(
                model = if (full) photo.fullUrl else photo.url,
                imageLoader = loader,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                onSuccess = { failed = false },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private class DemoArtFetcher(private val address: String, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val uri = address.toUri()
        val hue = uri.getQueryParameter("h")?.toFloatOrNull() ?: 330f
        val letter = uri.getQueryParameter("t")
        val emoji = uri.getQueryParameter("e")

        val width = options.size.width.pxOrElse { 800 }.coerceIn(64, 1080)
        val height = options.size.height.pxOrElse { width * 5 / 4 }.coerceIn(64, 1350)
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(tone(hue, 0f, 0.55f, 0.95f), tone(hue, 0.04f, 0.45f, 0.98f), tone(hue, -0.08f, 0.7f, 0.62f)),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        paint.shader = RadialGradient(
            width * 0.62f, height * 0.42f, max(width, height) * 0.6f,
            intArrayOf(tone(hue, 0.02f, 0.35f, 1f), AndroidColor.TRANSPARENT),
            null,
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        val side = min(width, height).toFloat()
        val text = letter?.takeIf { it.isNotBlank() } ?: emoji?.takeIf { it.isNotBlank() }
        if (text != null) {
            val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(225, 255, 255, 255)
                textAlign = Paint.Align.CENTER
                textSize = if (letter != null) side * 0.5f else side * 0.3f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(side * 0.04f, 0f, side * 0.02f, AndroidColor.argb(30, 0, 0, 0))
            }
            val y = height * 0.46f - (glyph.descent() + glyph.ascent()) / 2
            canvas.drawText(text, width / 2f, y, glyph)
        }
        return ImageFetchResult(image = bitmap.asImage(), isSampled = false, dataSource = DataSource.MEMORY)
    }

    private fun tone(hue: Float, shift: Float, saturation: Float, value: Float): Int {
        var degrees = (hue + shift * 360f) % 360f
        if (degrees < 0) degrees += 360f
        return AndroidColor.HSVToColor(floatArrayOf(degrees, saturation, value))
    }

    class Factory : Fetcher.Factory<coil3.Uri> {
        override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.scheme == DATING_DEMO_SCHEME) DemoArtFetcher(data.toString(), options) else null
    }
}
