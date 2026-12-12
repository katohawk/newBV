package dev.frost819.newbv.app.ui.screen.pgc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.PgcCarousel
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.component.TopNavItem
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.videocard.SeasonCard
import dev.frost819.newbv.app.ui.component.videocard.SeasonCardData
import dev.frost819.newbv.app.ui.navigation.PgcFeatureRoute
import dev.frost819.newbv.app.ui.screen.main.MainBackAction
import dev.frost819.newbv.app.ui.screen.main.MainFocusZone
import dev.frost819.newbv.app.ui.screen.main.buildContentEntryFocusKeys
import dev.frost819.newbv.app.ui.screen.main.resolveMainBackAction
import dev.frost819.newbv.app.viewmodel.pgc.PgcUiState
import dev.frost819.newbv.app.viewmodel.pgc.PgcViewModel
import dev.frost819.newbv.biliapi.entity.pgc.PgcType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.material3.Scaffold as Material3Scaffold

/**
 * PGC 影视顶部导航项。
 *
 * 对应 6 个 PGC 分区。
 *
 * @property pgcType 对应的 PGC 分区类型。
 */
enum class PgcTabItem(
    val pgcType: PgcType,
    override val displayName: String,
) : TopNavItem {
    Movie(PgcType.Movie, "电影"),
    Tv(PgcType.Tv, "电视剧"),
    Anime(PgcType.Anime, "番剧"),
    Documentary(PgcType.Documentary, "纪录片"),
    Variety(PgcType.Variety, "综艺"),
    GuoChuang(PgcType.GuoChuang, "国创"),
}

/**
 * PGC 影视内容（TopNav + 轮播图 + 4 列网格）。
 *
 * 顶部 Tab 切换分区，内容区上方为轮播图，下方为番剧/影视卡片网格 + 无限滚动。
 * 菜单键刷新当前分区数据。
 *
 * @param isActive 当前左侧栏选中的页面；进入时自动刷新。
 * @param navFocusRequester 顶部 Tab 的焦点请求器。
 * @param navController 导航控制器。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param viewModel PGC ViewModel。
 */
@Composable
fun PgcContent(
    navFocusRequester: FocusRequester,
    navController: NavController,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit = {},
    isActive: Boolean = true,
    contentFocusRequestId: Int = 0,
    onContentFocusHandled: () -> Unit = {},
    viewModel: PgcViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    PgcBrowser(
        state = state,
        onSwitchType = viewModel::switchType,
        onRefresh = viewModel::refresh,
        onLoadMore = viewModel::loadMore,
        onOpenSeason = { navController.navigate(PgcFeatureRoute(seasonId = it)) },
        navFocusRequester = navFocusRequester,
        focusSaver = focusSaver,
        onFocusLeftNav = onFocusLeftNav,
        isActive = isActive,
        contentFocusRequestId = contentFocusRequestId,
        onContentFocusHandled = onContentFocusHandled,
    )
}

/** 影视分类顶栏与内容区的遥控器导航。 */
@Composable
internal fun PgcBrowser(
    state: PgcUiState,
    onSwitchType: (PgcType) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenSeason: (Long) -> Unit,
    navFocusRequester: FocusRequester,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit,
    isActive: Boolean,
    contentFocusRequestId: Int,
    onContentFocusHandled: () -> Unit,
) {
    val tabs = PgcTabItem.entries
    var selectedTab by rememberSaveable { mutableStateOf(tabs.first { it.pgcType == state.type }) }
    var enterGrid by remember { mutableStateOf(false) }
    var focusOnContent by remember { mutableStateOf(false) }
    var navHasFocus by remember { mutableStateOf(false) }
    var scrollToTopSignal by remember { mutableIntStateOf(0) }
    val selectedTabRequester = remember { FocusRequester() }

    // 顶栏快速划过时只加载停留的分类；卡片行末切换则立即加载。
    LaunchedEffect(selectedTab, isActive) {
        if (isActive && selectedTab.pgcType != state.type) {
            delay(150)
            onSwitchType(selectedTab.pgcType)
        }
    }

    val firstKey =
        when {
            state.carouselItems.isNotEmpty() -> "pgc_carousel"
            state.items.isNotEmpty() -> "pgc_item_0"
            else -> null
        }
    LaunchedEffect(enterGrid, selectedTab, state.type, firstKey, state.loading, state.carouselLoading, isActive) {
        if (!isActive || !enterGrid || selectedTab.pgcType != state.type) return@LaunchedEffect
        if (firstKey != null) {
            // LazyGrid 在分类切换后重新布局，等目标卡片挂载再交接焦点。
            repeat(6) {
                withFrameNanos { }
                if (runCatching { focusSaver.focusRequesterFor(firstKey).requestFocus() }.getOrDefault(false)) {
                    enterGrid = false
                    return@LaunchedEffect
                }
            }
        }
        selectedTabRequester.requestFocus()
        if (!state.loading && !state.carouselLoading) enterGrid = false
    }

    LaunchedEffect(contentFocusRequestId, isActive) {
        if (!isActive || contentFocusRequestId == 0) return@LaunchedEffect
        val candidates =
            buildContentEntryFocusKeys(
                savedKey = focusSaver.savedKeyValue(),
                expectedPrefix = "pgc_",
                firstItemKey = firstKey,
            )
        var focused = false
        if (candidates.isNotEmpty()) {
            for (frame in 1..6) {
                withFrameNanos { }
                focused =
                    candidates.any { key ->
                        runCatching { focusSaver.focusRequesterFor(key).requestFocus() }.getOrDefault(false)
                    }
                if (focused) break
            }
        }
        if (!focused) {
            withFrameNanos { }
            runCatching { navFocusRequester.requestFocus() }
        }
        onContentFocusHandled()
    }

    BackHandler(enabled = isActive && (focusOnContent || navHasFocus)) {
        enterGrid = false
        when (
            resolveMainBackAction(
                focusZone = if (focusOnContent) MainFocusZone.Content else MainFocusZone.TopNav,
                hasTopNav = true,
            )
        ) {
            MainBackAction.FocusTopNavAndScrollTop -> {
                if (focusSaver.savedKeyValue().startsWith("pgc_")) {
                    focusSaver.clearFocusedKey()
                }
                scrollToTopSignal++
                runCatching { navFocusRequester.requestFocus() }
            }
            MainBackAction.FocusLeftDrawer -> onFocusLeftNav()
            MainBackAction.ExitPrompt -> Unit
        }
    }

    Material3Scaffold(
        topBar = {
            TopNav(
                modifier =
                    Modifier
                        .focusRequester(navFocusRequester)
                        .onFocusChanged { navHasFocus = it.hasFocus }
                        .onPreviewKeyEvent {
                            if (it.type == KeyEventType.KeyDown) enterGrid = false
                            false
                        },
                items = tabs,
                selectedIndex = tabs.indexOf(selectedTab),
                isLargePadding = !focusOnContent,
                selectedTabFocusRequester = selectedTabRequester,
                onFocusLeft = onFocusLeftNav,
                onSelectedChanged = { nav ->
                    // 旧网格移除时的临时焦点不能撤销用户刚从行末发起的切换。
                    if (!enterGrid) selectedTab = nav as PgcTabItem
                },
                onClick = { nav ->
                    selectedTab = nav as PgcTabItem
                    scrollToTopSignal++
                    if (state.type == selectedTab.pgcType) onRefresh() else onSwitchType(selectedTab.pgcType)
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier =
                Modifier
                    .padding(innerPadding)
                    .onFocusChanged { focusOnContent = it.hasFocus }
                    .onKeyEvent { event ->
                        if (event.key == Key.Menu &&
                            event.type == KeyEventType.KeyDown &&
                            event.nativeKeyEvent.repeatCount == 0
                        ) {
                            scrollToTopSignal++
                            onRefresh()
                            runCatching { navFocusRequester.requestFocus() }
                            return@onKeyEvent true
                        }
                        false
                    },
        ) {
            key(state.type) {
                PgcGrid(
                    state = state,
                    onLoadMore = onLoadMore,
                    onOpenSeason = onOpenSeason,
                    focusSaver = focusSaver,
                    onHorizontalBoundary = { step ->
                        val index = tabs.indexOf(selectedTab) + step
                        if (index < 0) {
                            enterGrid = false
                            onFocusLeftNav()
                        } else {
                            enterGrid = true
                            selectedTab = tabs[index % tabs.size]
                            onSwitchType(selectedTab.pgcType)
                        }
                    },
                    scrollToTopSignal = scrollToTopSignal,
                )
            }
        }
    }
}

/**
 * PGC 番剧网格（含轮播图）。
 *
 * 第一行为全宽轮播图，后续为 4 列番剧卡片网格 + 无限滚动。
 * 距离底部 10 条时触发加载更多。
 */
@Composable
private fun PgcGrid(
    state: PgcUiState,
    onLoadMore: () -> Unit,
    onOpenSeason: (Long) -> Unit,
    focusSaver: FocusSaver,
    onHorizontalBoundary: (Int) -> Unit,
    scrollToTopSignal: Int,
) {
    val gridState = rememberLazyGridState()

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(gridState, state.items.size) {
        if (state.items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { index ->
                index != null && index >= state.items.size - 10
            }.collect {
                onLoadMore()
            }
    }

    TvLazyVerticalGrid(
        onHorizontalBoundary = onHorizontalBoundary,
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 轮播图：全宽，始终占位避免异步加载后内容下移
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (state.carouselItems.isNotEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    PgcCarousel(
                        modifier = Modifier.focusSaverItem(focusSaver, "pgc_carousel"),
                        data = state.carouselItems,
                        onClick = { item ->
                            val seasonId = item.seasonId?.toLong()
                            if (seasonId != null) {
                                onOpenSeason(seasonId)
                            }
                        },
                    )
                }
            } else {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                )
            }
        }

        itemsIndexed(
            items = state.items,
            key = { index, item -> "${item.seasonId}_$index" },
            contentType = { _, _ -> "pgc_season_card" },
        ) { index, item ->
            val cardData =
                remember(item) {
                    SeasonCardData(
                        seasonId = item.seasonId,
                        title = item.title,
                        subTitle = item.subTitle,
                        cover = item.cover,
                        rating = item.rating,
                    )
                }
            SeasonCard(
                data = cardData,
                onClick = {
                    onOpenSeason(item.seasonId.toLong())
                },
                onGoToDetailPage = {
                    onOpenSeason(item.seasonId.toLong())
                },
                modifier = Modifier.focusSaverItem(focusSaver, "pgc_item_$index"),
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            ListFooterTip(
                isLoading = state.loading,
                isError = state.error,
                hasMore = state.hasMore,
                itemsIsEmpty = state.items.isEmpty(),
                onRetry = { onLoadMore() },
            )
        }
    }
}
