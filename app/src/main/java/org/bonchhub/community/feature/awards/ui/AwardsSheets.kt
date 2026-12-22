package org.bonchhub.community.feature.awards.ui

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import org.bonchhub.community.R
import org.bonchhub.community.core.designsystem.component.BonchAction
import org.bonchhub.community.core.designsystem.component.BonchActionSheet
import org.bonchhub.community.core.designsystem.component.BonchIcons
import org.bonchhub.community.core.designsystem.component.rememberBonchSheetHandle
import org.bonchhub.community.feature.awards.domain.AwardsAudience
import org.bonchhub.community.feature.awards.domain.AwardsError
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Stable
class AwardsSheetsState internal constructor(
    detail: AwardDetailRequest?,
    galleryOpen: Boolean,
    menuAwardId: Int?,
) {
    var detail: AwardDetailRequest? by mutableStateOf(detail)
        private set

    var galleryOpen: Boolean by mutableStateOf(galleryOpen)
        private set

    var menuAwardId: Int? by mutableStateOf(menuAwardId)
        private set

    fun openDetail(order: List<Int>, selected: Int) {
        if (order.isEmpty()) return
        detail = AwardDetailRequest(order, selected)
    }

    fun openGallery() {
        galleryOpen = true
    }

    fun openMenu(userAwardId: Int) {
        menuAwardId = userAwardId
    }

    internal fun onDetailPage(userAwardId: Int) {
        detail = detail?.copy(selected = userAwardId)
    }

    internal fun closeDetail() {
        detail = null
    }

    internal fun closeGallery() {
        galleryOpen = false
    }

    internal fun closeMenu() {
        menuAwardId = null
    }

    internal companion object {
        val Saver: Saver<AwardsSheetsState, Any> = Saver(
            save = { state ->
                arrayListOf(
                    state.detail?.order?.let(::ArrayList),
                    state.detail?.selected,
                    state.galleryOpen,
                    state.menuAwardId,
                )
            },
            restore = { saved ->
                @Suppress("UNCHECKED_CAST")
                val values = saved as List<Any?>
                val order = values[0] as List<Int>?
                AwardsSheetsState(
                    detail = order?.let { AwardDetailRequest(it, values[1] as Int) },
                    galleryOpen = values[2] as Boolean,
                    menuAwardId = values[3] as Int?,
                )
            },
        )
    }
}

data class AwardDetailRequest(val order: List<Int>, val selected: Int)

@Composable
fun rememberAwardsSheetsState(): AwardsSheetsState =
    rememberSaveable(saver = AwardsSheetsState.Saver) { AwardsSheetsState(null, false, null) }

@Composable
fun AwardsSheets(
    state: AwardsUiState,
    sheets: AwardsSheetsState,
    events: Flow<AwardsError>,
    onSetPinned: (userAwardId: Int, pinned: Boolean) -> Unit,
    onSetHidden: (userAwardId: Int, hidden: Boolean) -> Unit,
    pageSnackbar: SnackbarHostState?,
    onEditCardStickers: ((userAwardId: Int) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val awards = state.awards ?: return
    val galleryHandle = rememberBonchSheetHandle()
    val detailHandle = rememberBonchSheetHandle()
    var leaving by remember { mutableStateOf(false) }
    val editCard: ((Int) -> Unit)? = onEditCardStickers?.takeIf { state.audience == AwardsAudience.OWNER }?.let { open ->
        { userAwardId ->
            if (!leaving) {
                leaving = true
                scope.launch {
                    coroutineScope {
                        if (sheets.detail != null) launch { detailHandle.close() }
                        if (sheets.galleryOpen) launch { galleryHandle.close() }
                    }
                    sheets.closeDetail()
                    sheets.closeGallery()
                    leaving = false
                    open(userAwardId)
                }
            }
        }
    }
    val detailSnackbar = remember { SnackbarHostState() }
    val gallerySnackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val currentSheets by rememberUpdatedState(sheets)

    LaunchedEffect(events) {
        events.collect { error ->
            val host = when {
                currentSheets.detail != null -> detailSnackbar
                currentSheets.galleryOpen -> gallerySnackbar
                else -> pageSnackbar
            } ?: return@collect
            val text = awardsErrorText(error, resources)
            scope.launch { host.showSnackbar(text) }
        }
    }

    if (sheets.galleryOpen) {
        AwardsGallerySheet(
            awards = awards,
            audience = state.audience,
            snackbar = gallerySnackbar,
            handle = galleryHandle,
            onOpen = { order, award -> sheets.openDetail(order, award) },
            onLongPress = { award: Int -> sheets.openMenu(award) }.takeIf { state.audience == AwardsAudience.OWNER },
            onDismiss = sheets::closeGallery,
        )
    }

    sheets.detail?.let { request ->
        AwardDetailSheet(
            request = request,
            awards = awards,
            audience = state.audience,
            pinLimit = state.pinLimit,
            canPin = state.canPin,
            snackbar = detailSnackbar,
            handle = detailHandle,
            onEditCard = editCard,
            onPageSettled = sheets::onDetailPage,
            onSetPinned = onSetPinned,
            onSetHidden = onSetHidden,
            onDismiss = sheets::closeDetail,
        )
    }

    sheets.menuAwardId?.let { id ->
        val award = awards.firstOrNull { it.id == id }
        if (award == null || state.audience != AwardsAudience.OWNER) {
            LaunchedEffect(id) { sheets.closeMenu() }
            return@let
        }
        val pinBlocked = !award.isPinned && !state.canPin
        BonchActionSheet(
            title = award.award.title,
            subtitle = if (pinBlocked) stringResource(R.string.awards_pin_limit_footer, state.pinLimit) else null,
            onDismiss = sheets::closeMenu,
            actions = listOfNotNull(
                BonchAction(
                    icon = if (award.isPinned) {
                        ImageVector.vectorResource(R.drawable.ic_keep_off)
                    } else {
                        ImageVector.vectorResource(R.drawable.ic_push_pin)
                    },
                    label = stringResource(if (award.isPinned) R.string.awards_unpin else R.string.awards_pin_in_profile),
                    enabled = !pinBlocked,
                    onClick = {
                        sheets.closeMenu()
                        onSetPinned(award.id, !award.isPinned)
                    },
                ),
                editCard?.let { edit ->
                    BonchAction(
                        icon = BonchIcons.Layers,
                        label = stringResource(
                            if (award.cardSticker != null) R.string.awards_card_edit else R.string.awards_card_stick,
                        ),
                        enabled = !award.isHidden,
                        detail = if (award.isHidden) stringResource(R.string.awards_card_hidden_detail) else null,
                        onClick = {
                            sheets.closeMenu()
                            edit(award.id)
                        },
                    )
                },
                BonchAction(
                    icon = if (award.isHidden) BonchIcons.Visibility else BonchIcons.VisibilityOff,
                    label = stringResource(
                        if (award.isHidden) R.string.awards_show_in_profile else R.string.awards_hide_from_profile,
                    ),
                    onClick = {
                        sheets.closeMenu()
                        onSetHidden(award.id, !award.isHidden)
                    },
                ),
            ),
        )
    }
}

fun awardsErrorText(error: AwardsError, resources: Resources): String = when (error) {
    is AwardsError.PinLimitReached ->
        resources.getQuantityString(R.plurals.awards_error_pin_limit, error.limit, error.limit)
    is AwardsError.CardStickerLimitReached ->
        resources.getQuantityString(R.plurals.awards_error_card_sticker_limit, error.limit, error.limit)
    AwardsError.NotFound -> resources.getString(R.string.awards_error_not_found)
    AwardsError.Unavailable -> resources.getString(R.string.awards_error_unavailable)
    is AwardsError.Refused -> error.text
}
