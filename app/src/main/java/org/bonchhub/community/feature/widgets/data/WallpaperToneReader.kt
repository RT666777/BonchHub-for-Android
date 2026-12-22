package org.bonchhub.community.feature.widgets.data

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import org.bonchhub.community.feature.widgets.domain.WallpaperTone
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WallpaperToneReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun read(): WallpaperTone? {
        val colors = runCatching {
            WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return null

        val supportsDarkText = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        } else {
            Color.luminance(colors.primaryColor.toArgb()) > EQUAL_CONTRAST_LUMINANCE
        }
        return if (supportsDarkText) WallpaperTone.LIGHT else WallpaperTone.DARK
    }

    private companion object {
        const val EQUAL_CONTRAST_LUMINANCE = 0.179f
    }
}
