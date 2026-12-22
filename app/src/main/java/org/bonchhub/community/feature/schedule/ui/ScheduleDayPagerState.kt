package org.bonchhub.community.feature.schedule.ui

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import org.bonchhub.community.core.designsystem.theme.BonchMotion
import org.bonchhub.community.core.time.normalizeToStudyDay
import java.time.LocalDate

@Stable
internal class ScheduleDayPagerState(
    val pagerState: PagerState,
    pages: MutableState<StudyDayPages>,
) {
    private var pages by pages

    val targetDate: LocalDate get() = pages.dateAt(pagerState.targetPage)

    fun dateAt(page: Int): LocalDate = pages.dateAt(page)

    fun selectionOffsetWithin(weekStart: LocalDate): Float = pages.selectionOffsetWithin(
        weekStart = weekStart,
        page = pagerState.currentPage,
        pageOffset = pagerState.currentPageOffsetFraction,
    )

    suspend fun goTo(date: LocalDate) {
        val target = date.normalizeToStudyDay()
        val page = pagerState.currentPage
        if (pages.dateAt(page) == target) {
            if (pagerState.currentPageOffsetFraction != 0f) {
                pagerState.animateScrollToPage(page, animationSpec = BonchMotion.SlideScroll)
            }
            return
        }
        val jump = pages.jumpTo(target, page)
        pages = jump.pages
        pagerState.animateScrollToPage(jump.page, animationSpec = BonchMotion.SlideScroll)
    }

    suspend fun jumpTo(date: LocalDate) {
        val target = date.normalizeToStudyDay()
        val page = pagerState.currentPage
        if (pages.dateAt(page) == target) return
        val jump = pages.jumpTo(target, page)
        pages = jump.pages
        pagerState.scrollToPage(jump.page)
    }

    suspend fun collapseSeamsWhileIdle() {
        snapshotFlow { pagerState.isScrollInProgress }
            .collect { scrolling ->
                if (!scrolling) pages = pages.settledAt(pagerState.currentPage)
            }
    }

    companion object {
        val PagesSaver: Saver<StudyDayPages, Any> = listSaver<StudyDayPages, Long>(
            save = { pages ->
                listOf(
                    pages.originPage.toLong(),
                    pages.originDate.toEpochDay(),
                    pages.seam?.pivotPage?.toLong() ?: NO_SEAM,
                    if (pages.seam?.forward == true) 1L else 0L,
                    pages.seam?.date?.toEpochDay() ?: 0L,
                )
            },
            restore = { saved ->
                StudyDayPages(
                    originPage = saved[0].toInt(),
                    originDate = LocalDate.ofEpochDay(saved[1]),
                    seam = saved[2].takeIf { it != NO_SEAM }?.let { pivot ->
                        StudyDayPages.Seam(
                            pivotPage = pivot.toInt(),
                            forward = saved[3] == 1L,
                            date = LocalDate.ofEpochDay(saved[4]),
                        )
                    },
                )
            },
        )

        private const val NO_SEAM = Long.MIN_VALUE
    }
}

@Composable
internal fun rememberScheduleDayPagerState(initialDate: LocalDate): ScheduleDayPagerState {
    val pages = rememberSaveable(stateSaver = ScheduleDayPagerState.PagesSaver) {
        mutableStateOf(StudyDayPages.startingAt(initialDate))
    }
    val pagerState = rememberPagerState(
        initialPage = SCHEDULE_CENTER_PAGE,
        pageCount = { SCHEDULE_PAGE_COUNT },
    )
    val state = remember(pagerState, pages) { ScheduleDayPagerState(pagerState, pages) }

    LaunchedEffect(state) { state.collapseSeamsWhileIdle() }
    return state
}
