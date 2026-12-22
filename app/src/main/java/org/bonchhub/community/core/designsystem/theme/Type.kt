package org.bonchhub.community.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontWeight
import org.bonchhub.community.R

@OptIn(ExperimentalTextApi::class)
private fun robotoFlex(weight: Int) = Font(
    resId = R.font.roboto_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val RobotoFlex = FontFamily(
    robotoFlex(300),
    robotoFlex(400),
    robotoFlex(500),
    robotoFlex(600),
    robotoFlex(700),
)

private val default = Typography()

internal val BonchTypography = Typography(
    displayLarge = default.displayLarge.copy(fontFamily = RobotoFlex),
    displayMedium = default.displayMedium.copy(fontFamily = RobotoFlex),
    displaySmall = default.displaySmall.copy(fontFamily = RobotoFlex),
    headlineLarge = default.headlineLarge.copy(fontFamily = RobotoFlex),
    headlineMedium = default.headlineMedium.copy(fontFamily = RobotoFlex),
    headlineSmall = default.headlineSmall.copy(fontFamily = RobotoFlex),
    titleLarge = default.titleLarge.copy(fontFamily = RobotoFlex),
    titleMedium = default.titleMedium.copy(fontFamily = RobotoFlex),
    titleSmall = default.titleSmall.copy(fontFamily = RobotoFlex),
    bodyLarge = default.bodyLarge.copy(fontFamily = RobotoFlex),
    bodyMedium = default.bodyMedium.copy(fontFamily = RobotoFlex),
    bodySmall = default.bodySmall.copy(fontFamily = RobotoFlex),
    labelLarge = default.labelLarge.copy(fontFamily = RobotoFlex),
    labelMedium = default.labelMedium.copy(fontFamily = RobotoFlex),
    labelSmall = default.labelSmall.copy(fontFamily = RobotoFlex),
)
