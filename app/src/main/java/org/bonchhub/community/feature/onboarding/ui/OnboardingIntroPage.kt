package org.bonchhub.community.feature.onboarding.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchListDefaults
import org.bonchhub.community.core.designsystem.component.BonchListRow
import org.bonchhub.community.core.designsystem.component.BonchRowIcon
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.feature.onboarding.domain.OnboardingFeaturePage
import org.bonchhub.community.feature.onboarding.domain.OnboardingIntro
import org.bonchhub.community.feature.settings.domain.AppIcon
import org.bonchhub.community.feature.settings.ui.AppIconMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun OnboardingIntroPage(
    intro: OnboardingIntro,
    version: String,
    appIcon: AppIcon,
    features: List<OnboardingFeaturePage>,
    modifier: Modifier = Modifier,
) {
    var hasArrived by rememberSaveable { mutableStateOf(false) }
    val icon = remember { Animatable(if (hasArrived) 1f else 0f) }
    val versionLine = remember { Animatable(if (hasArrived) 1f else 0f) }
    val chips = remember(features.size) { List(features.size) { Animatable(if (hasArrived) 1f else 0f) } }
    val notes = remember { Animatable(if (hasArrived) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (hasArrived) return@LaunchedEffect
        hasArrived = true
        fun reveal(target: Animatable<Float, *>, delayMillis: Long) = launch {
            delay(delayMillis)
            target.animateTo(1f, BonchMotion.Onboarding)
        }
        reveal(icon, 0)
        reveal(versionLine, 60)
        chips.forEachIndexed { index, chip -> reveal(chip, 140L + 45L * index) }
        reveal(notes, 200L + 45L * chips.size)
    }

    val changes = stringResource(
        R.string.onboarding_intro_changes,
        features.map { stringResource(it.titleRes) }.joinToString(", "),
    )

    Layout(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = PanelSidePadding),
        content = {
            BoxWithConstraints(
                Modifier
                    .reveal({ icon.value }, offset = 12.dp, fromScale = 0.8f)
                    .clearAndSetSemantics {},
            ) {
                AppIconMark(icon = appIcon, size = maxWidth)
            }
            Text(
                text = stringResource(R.string.onboarding_intro_version, version),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.reveal({ versionLine.value }, offset = 12.dp, fromScale = 0.96f),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = changes
                },
            ) {
                features.forEachIndexed { index, page ->
                    FeatureChip(
                        page = page,
                        modifier = Modifier.reveal({ chips[index].value }, offset = 16.dp, fromScale = 0.86f),
                    )
                }
            }
            NotesCard(
                intro = intro,
                modifier = Modifier.reveal({ notes.value }, offset = 24.dp, fromScale = 0.96f),
            )
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth.coerceAtMost(MaxContentWidth.roundToPx())
        val loose = Constraints(maxWidth = width)
        val version = measurables[1].measure(loose)
        val chipsPlaceable = measurables[2].measure(loose)
        val notesPlaceable = measurables[3].measure(Constraints.fixedWidth(width))
        val iconSpacing = IconSpacing.roundToPx()
        val versionSpacing = VersionSpacing.roundToPx()
        val chipsSpacing = ChipsSpacing.roundToPx()

        fun heightOf(plan: IntroPlan): Int {
            var total = plan.iconSize.roundToPx() + iconSpacing + version.height + versionSpacing
            if (plan.showsChips) total += chipsPlaceable.height + chipsSpacing
            return total + notesPlaceable.height
        }

        val plan = IntroPlans.firstOrNull { heightOf(it) <= constraints.maxHeight } ?: IntroPlans.last()
        val iconSide = plan.iconSize.roundToPx()
        val iconPlaceable = measurables[0].measure(Constraints.fixed(iconSide, iconSide))

        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = ((constraints.maxHeight - heightOf(plan)).coerceAtLeast(0) * VerticalBias).roundToInt()
            fun centred(w: Int) = (constraints.maxWidth - w) / 2
            iconPlaceable.place(centred(iconSide), y)
            y += iconSide + iconSpacing
            version.place(centred(version.width), y)
            y += version.height + versionSpacing
            if (plan.showsChips) {
                chipsPlaceable.place(centred(chipsPlaceable.width), y)
                y += chipsPlaceable.height + chipsSpacing
            }
            notesPlaceable.place(centred(width), y)
        }
    }
}

@Composable
private fun FeatureChip(page: OnboardingFeaturePage, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Icon(
            imageVector = page.glyph.icon,
            contentDescription = null,
            tint = page.accent.colors.accent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(page.titleRes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NotesCard(intro: OnboardingIntro, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BonchListDefaults.RowSpacing)) {
        intro.notes.forEachIndexed { index, note ->
            val title = stringResource(note.titleRes)
            val text = stringResource(note.textRes)
            BonchListRow(
                shape = BonchListDefaults.rowShape(index, intro.notes.size),
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                val accent = note.accent.colors
                BonchRowIcon(
                    icon = note.glyph.icon,
                    container = accent.container,
                    tint = accent.onContainer,
                    modifier = Modifier.align(Alignment.Top),
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun Modifier.reveal(progress: () -> Float, offset: Dp, fromScale: Float): Modifier = graphicsLayer {
    val value = progress()
    alpha = value.coerceIn(0f, 1f)
    translationY = (1f - value) * offset.toPx()
    val scale = fromScale + (1f - fromScale) * value
    scaleX = scale
    scaleY = scale
}

private data class IntroPlan(val iconSize: Dp, val showsChips: Boolean)

private val IntroPlans = listOf(
    IntroPlan(96.dp, true),
    IntroPlan(84.dp, true),
    IntroPlan(72.dp, true),
    IntroPlan(84.dp, false),
    IntroPlan(72.dp, false),
    IntroPlan(60.dp, false),
)

private val IconSpacing = 14.dp
private val VersionSpacing = 28.dp
private val ChipsSpacing = 28.dp
private val MaxContentWidth = 440.dp

private const val VerticalBias = 0.42f
