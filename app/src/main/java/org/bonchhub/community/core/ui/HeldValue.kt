package org.bonchhub.community.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
fun <T : Any> rememberLastNonNull(value: T?): T? {
    val held = remember { arrayOfNulls<Any>(1) }
    if (value != null) held[0] = value
    @Suppress("UNCHECKED_CAST")
    return held[0] as T?
}
