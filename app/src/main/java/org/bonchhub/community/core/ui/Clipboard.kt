package org.bonchhub.community.core.ui

import android.content.ClipData
import android.os.Build
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard

suspend fun Clipboard.copyPlainText(text: String): Boolean {
    setClipEntry(ClipEntry(ClipData.newPlainText(text, text)))
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}
