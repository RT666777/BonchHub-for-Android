package org.bonchhub.community.feature.settings.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.bonchhub.community.BuildConfig
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.CenteredContent
import org.bonchhub.community.core.designsystem.component.DetailScaffold
import org.bonchhub.community.core.ui.ScrollToTopHandler
import org.bonchhub.community.core.ui.collapsingAppBarScroll

@Composable
fun TermsRoute(onBack: () -> Unit) {
    val listState = rememberLazyListState()

    DetailScaffold(title = stringResource(R.string.terms_title), onBack = onBack) { padding ->
        ScrollToTopHandler(listState)

        CenteredContent(modifier = Modifier.padding(padding)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.collapsingAppBarScroll().fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
            ) {
                item(key = "header") {
                    Column(modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)) {
                        Text(
                            text = stringResource(R.string.terms_updated),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.terms_intro),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                items(items = TermsClauses, key = { it.titleRes }) { clause ->
                    Column(modifier = Modifier.padding(top = 20.dp)) {
                        Text(
                            text = stringResource(clause.titleRes),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(clause.bodyRes, BuildConfig.BASE_URL.trimEnd('/')),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private data class TermsClause(
    @param:StringRes val titleRes: Int,
    @param:StringRes val bodyRes: Int,
)

private val TermsClauses = listOf(
    TermsClause(R.string.terms_1_title, R.string.terms_1_body),
    TermsClause(R.string.terms_2_title, R.string.terms_2_body),
    TermsClause(R.string.terms_3_title, R.string.terms_3_body),
    TermsClause(R.string.terms_4_title, R.string.terms_4_body),
    TermsClause(R.string.terms_5_title, R.string.terms_5_body),
    TermsClause(R.string.terms_6_title, R.string.terms_6_body),
    TermsClause(R.string.terms_7_title, R.string.terms_7_body),
    TermsClause(R.string.terms_8_title, R.string.terms_8_body),
    TermsClause(R.string.terms_9_title, R.string.terms_9_body),
    TermsClause(R.string.terms_10_title, R.string.terms_10_body),
    TermsClause(R.string.terms_11_title, R.string.terms_11_body),
    TermsClause(R.string.terms_12_title, R.string.terms_12_body),
    TermsClause(R.string.terms_13_title, R.string.terms_13_body),
)
