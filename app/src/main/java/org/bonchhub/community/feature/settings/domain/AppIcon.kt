package org.bonchhub.community.feature.settings.domain

import androidx.annotation.StringRes
import org.bonchhub.community.R

enum class AppIcon(
    val alias: String,
    @param:StringRes val labelRes: Int,
    val shipsEnabled: Boolean = false,
) {
    DARK(alias = ".icon.Dark", labelRes = R.string.settings_app_icon_dark, shipsEnabled = true),

    LIGHT(alias = ".icon.Light", labelRes = R.string.settings_app_icon_light),

    WAVES(alias = ".icon.Waves", labelRes = R.string.settings_app_icon_waves),

    PILL(alias = ".icon.Pill", labelRes = R.string.settings_app_icon_pill),

    RING(alias = ".icon.Ring", labelRes = R.string.settings_app_icon_ring),

    SWOOSH(alias = ".icon.Swoosh", labelRes = R.string.settings_app_icon_swoosh),
    ;

    companion object {
        val Default: AppIcon get() = entries.first { it.shipsEnabled }
    }
}
