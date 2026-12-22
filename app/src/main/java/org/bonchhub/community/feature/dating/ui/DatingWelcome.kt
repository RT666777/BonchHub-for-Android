package org.bonchhub.community.feature.dating.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.easedScrim
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.ui.collapsingAppBarScroll
import kotlinx.coroutines.delay

@Composable
fun DatingWelcome(resume: Boolean, onPrimary: () -> Unit, modifier: Modifier = Modifier) {
    DatingBottomBarLayout(
        modifier = modifier,
        bar = {
            DatingBottomBar {
                Button(onClick = onPrimary, modifier = Modifier.fillMaxWidth().height(DatingMetrics.ControlHeight)) {
                    Text(
                        stringResource(if (resume) R.string.dating_welcome_resume else R.string.dating_welcome_create),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        },
    ) { barPadding ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier
                .fillMaxSize()
                .collapsingAppBarScroll()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = barPadding.calculateBottomPadding()),
        ) {
            Fan()
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.dating_welcome_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    stringResource(R.string.dating_welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DatingMetrics.CardShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(20.dp),
            ) {
                Point(BonchIcons.Description, R.string.dating_welcome_point_profile, R.string.dating_welcome_point_profile_body)
                Point(Icons.Filled.Favorite, R.string.dating_welcome_point_likes, R.string.dating_welcome_point_likes_body)
                Point(BonchIcons.Forum, R.string.dating_welcome_point_chat, R.string.dating_welcome_point_chat_body)
            }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: Int, body: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private data class FanCard(val name: String, val age: Int, val hue: Float)

private val FanHeight = 196.dp

private val FanCards = listOf(FanCard("Мария", 20, 330f), FanCard("Даниил", 21, 210f), FanCard("Софья", 19, 280f))

@Composable
private fun Fan() {
    val spread = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(300)
        spread.animateTo(1f, spring(dampingRatio = 1f, stiffness = 120f))
    }
    Box(Modifier.fillMaxWidth().height(FanHeight).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        listOf(0, 2, 1).forEach { index ->
            val offset = index - 1
            MiniCard(
                card = FanCards[index],
                nameAtEnd = offset > 0,
                modifier = Modifier.graphicsLayer {
                    val value = spread.value
                    rotationZ = offset * 9f * value
                    translationX = offset * 96.dp.toPx() * value
                    translationY = kotlin.math.abs(offset) * 14.dp.toPx() * value
                    val scale = if (index == 1) 1f else 0.9f
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
    }
}

@Composable
private fun MiniCard(card: FanCard, nameAtEnd: Boolean, modifier: Modifier) {
    val top = Color.hsv(card.hue, 0.5f, 0.95f)
    val bottom = Color.hsv((card.hue + 330f) % 360f, 0.7f, 0.65f)
    Box(
        modifier
            .size(width = 120.dp, height = 150.dp)
            .shadow(16.dp, DatingMetrics.InnerShape, clip = false)
            .clip(DatingMetrics.InnerShape)
            .background(Brush.linearGradient(listOf(top, bottom)))
            .border(2.dp, Color.White.copy(alpha = 0.85f), DatingMetrics.InnerShape),
    ) {
        Text(
            card.name.take(1),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White.copy(alpha = 0.88f),
            modifier = Modifier.align(Alignment.Center).padding(bottom = 24.dp),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(easedScrim(Color.Black, startFraction = 0.45f, endFraction = 1f, endAlpha = 0.55f)),
        )
        Text(
            stringResource(R.string.dating_name_age, card.name, card.age),
            style = MaterialTheme.typography.titleSmall,
            color = Color.White,
            modifier = Modifier.align(if (nameAtEnd) Alignment.BottomEnd else Alignment.BottomStart).padding(10.dp),
        )
    }
}
