package org.bonchhub.community.feature.username.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAvatar
import org.bonchhub.community.core.designsystem.component.BonchModalSheet
import org.bonchhub.community.core.designsystem.component.BonchSheetColumn
import org.bonchhub.community.core.ui.shareText
import org.bonchhub.community.feature.username.domain.Username
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CodeSide = 240.dp

private val CodeQuietZone = 20.dp

@Composable
fun UsernameCodeSheet(
    username: String,
    displayName: String,
    avatarUrl: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val link = Username.link(username)

    BonchModalSheet(onDismissRequest = onDismiss) {
        BonchSheetColumn(title = stringResource(R.string.username_code_title)) {
            UsernameCodeCard(
                username = username,
                displayName = displayName,
                avatarUrl = avatarUrl,
                link = link,
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.username_code_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { context.shareText(link) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.username_share_link))
            }
        }
    }
}

@Composable
private fun UsernameCodeCard(
    username: String,
    displayName: String,
    avatarUrl: String?,
    link: String,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    val matrix by produceState<QrMatrix?>(initialValue = null, key1 = link) {
        value = withContext(Dispatchers.Default) { qrMatrixOf(link) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(
                Brush.linearGradient(
                    listOf(accent, lerp(accent, Color.Black, 0.22f)),
                ),
            )
            .padding(vertical = 24.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(CodeSide),
            contentAlignment = Alignment.Center,
        ) {
            matrix?.let { code ->
                QrCodeImage(matrix = code, color = onAccent, modifier = Modifier.fillMaxSize())
                BonchAvatar(
                    name = displayName,
                    size = (CodeSide - CodeQuietZone * 2) * code.cutoutFraction,
                    photoUrl = avatarUrl,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = Username.display(username),
            style = MaterialTheme.typography.titleLarge,
            color = onAccent,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = displayName,
            style = MaterialTheme.typography.bodyMedium,
            color = onAccent.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun QrCodeImage(matrix: QrMatrix, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.padding(CodeQuietZone)) {
        val module = size.minDimension / matrix.size
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (!matrix[x, y] || matrix.isCutout(x, y)) continue
                drawRect(
                    color = color,
                    topLeft = Offset(x * module, y * module),
                    size = Size(module + 0.5f, module + 0.5f),
                )
            }
        }
    }
}