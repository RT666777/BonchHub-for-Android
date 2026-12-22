package org.bonchhub.community.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchListSection
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.component.BonchRowText
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.designsystem.theme.AccentColors
import org.bonchhub.community.core.designsystem.theme.LocalAccentPalette
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import org.bonchhub.community.core.ui.openUrl

private const val SOURCE_CODE_URL = "https://github.com/RT666777/BonchHub-for-Android"

private val AppMarkSize = 88.dp

@Composable
fun AboutRoute(
    onBack: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    val context = LocalContext.current

    AboutScreen(
        onBack = onBack,
        onOpenSourceCode = { context.openUrl(SOURCE_CODE_URL) },
        onOpenTerms = onOpenTerms,
    )
}

@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenSourceCode: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    val listState = rememberLazyListState()

    DetailScaffold(title = stringResource(R.string.about_title), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp),
            ) {
                item(key = "mark") { AppMark() }

                item(key = "developer") {
                    BonchListSection(header = stringResource(R.string.about_section_developer)) {
                        LinkRow(
                            icon = BonchIcons.Language,
                            accent = LocalAccentPalette.current.cyan,
                            title = stringResource(R.string.about_source_code),
                            subtitle = stringResource(R.string.about_source_code_subtitle),
                            shape = BonchListDefaults.rowShape(index = 0, count = 1),
                            onClick = onOpenSourceCode,
                        )
                    }
                }

                item(key = "legal") {
                    BonchListSection(header = stringResource(R.string.about_section_legal)) {
                        LinkRow(
                            icon = BonchIcons.Description,
                            accent = LocalAccentPalette.current.green,
                            title = stringResource(R.string.terms_title),
                            subtitle = stringResource(R.string.terms_subtitle),
                            shape = BonchListDefaults.rowShape(index = 0, count = 1),
                            onClick = onOpenTerms,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppMark() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(AppMarkSize)
                .clip(RoundedCornerShape(percent = 28))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = BonchIcons.School,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(44.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(
                R.string.profile_version,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    accent: AccentColors,
    title: String,
    subtitle: String,
    shape: Shape,
    onClick: () -> Unit,
) {
    BonchListRow(shape = shape, onClick = onClick) {
        BonchRowIcon(icon = icon, container = accent.container, tint = accent.onContainer)
        Spacer(Modifier.width(14.dp))
        BonchRowText(title = title, subtitle = subtitle, titleMaxLines = 1)
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
