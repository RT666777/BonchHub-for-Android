package org.bonchhub.community.core.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll

@OptIn(ExperimentalMaterial3Api::class)
val LocalCollapsingAppBar = compositionLocalOf<TopAppBarScrollBehavior?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Modifier.collapsingAppBarScroll(): Modifier {
    val behavior = LocalCollapsingAppBar.current ?: return this
    return nestedScroll(behavior.nestedScrollConnection)
}
