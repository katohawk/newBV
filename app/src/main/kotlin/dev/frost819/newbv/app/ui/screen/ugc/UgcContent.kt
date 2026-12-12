package dev.frost819.newbv.app.ui.screen.ugc

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.component.TopNavItem
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.videocard.SmallVideoCard
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.ui.screen.main.MainBackAction
import dev.frost819.newbv.app.ui.screen.main.MainFocusZone
import dev.frost819.newbv.app.ui.screen.main.buildContentEntryFocusKeys
import dev.frost819.newbv.app.ui.screen.main.resolveMainBackAction
import dev.frost819.newbv.app.util.formatHourMinSec
import dev.frost819.newbv.app.util.toWanString
import dev.frost819.newbv.app.viewmodel.ugc.UgcViewModel
import dev.frost819.newbv.biliapi.entity.ugc.UgcTypeV2
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.material3.Scaffold as Material3Scaffold

/**
 * UGC 分区顶部导航项。
 *
 * 仅包含一级分区（有 channelId 的 [UgcTypeV2]）。
 *
 * @property ugcTypeV2 对应的 UGC 分区类型。
 */
enum class UgcTabItem(
    val ugcTypeV2: UgcTypeV2,
    override val displayName: String,
) : TopNavItem {
    Douga(UgcTypeV2.Douga, "动画"),
    Game(UgcTypeV2.Game, "游戏"),
    Kichiku(UgcTypeV2.Kichiku, "鬼畜"),
    Music(UgcTypeV2.Music, "音乐"),
    Dance(UgcTypeV2.Dance, "舞蹈"),
    Cinephile(UgcTypeV2.Cinephile, "影视"),
    Ent(UgcTypeV2.Ent, "娱乐"),
    Knowledge(UgcTypeV2.Knowledge, "知识"),
    Tech(UgcTypeV2.Tech, "科技数码"),
    Information(UgcTypeV2.Information, "资讯"),
    Food(UgcTypeV2.Food, "美食"),
    Car(UgcTypeV2.Car, "汽车"),
    Fashion(UgcTypeV2.Fashion, "时尚美妆"),
    Sports(UgcTypeV2.Sports, "体育运动"),
    Animal(UgcTypeV2.Animal, "动物"),
}

/**
 * UGC 分区内容（TopNav + 4 列网格）。
 *
 * 顶部 Tab 切换分区，内容区为视频网格 + 无限滚动。
 * 菜单键刷新当前分区数据。
 *
 * @param isActive 当前左侧栏选中的页面；进入时自动刷新。
 * @param navFocusRequester 顶部 Tab 的焦点请求器。
 * @param navController 导航控制器。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param viewModel UGC ViewModel。
 */
@Composable
fun UgcContent(
    navFocusRequester: FocusRequester,
    navController: NavController,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit = {},
    isActive: Boolean = true,
    contentFocusRequestId: Int = 0,
    onContentFocusHandled: () -> Unit = {},
    viewModel: UgcViewModel = hiltViewModel(),
) {
    var selectedTab by rememberSaveable { mutableStateOf(UgcTabItem.Douga) }
    var activeTab by rememberSaveable { mutableStateOf(UgcTabItem.Douga) }
    var focusOnContent by remember { mutableStateOf(false) }
    var navHasFocus by remember { mutableStateOf(false) }
    var scrollToTopSignal by remember { mutableIntStateOf(0) }
    val uiState by viewModel.uiState.collectAsState()

    // 已有数据时切回分区页不再清空重刷，保留浏览位置；手动点击 Tab 或按菜单键才刷新。
    LaunchedEffect(isActive) {
        if (isActive && uiState.items.isEmpty() && !uiState.loading && !uiState.error) {
            viewModel.refresh()
        }
    }

    // 顶栏 15 分区焦点快速划过时防抖 150ms，避免经过中间分区就立刻重建列表并拉流。
    LaunchedEffect(selectedTab) {
        if (selectedTab != activeTab) {
            delay(150)
            activeTab = selectedTab
            scrollToTopSignal++
            viewModel.switchType(selectedTab.ugcTypeV2)
        }
    }

    LaunchedEffect(contentFocusRequestId, isActive) {
        if (!isActive || contentFocusRequestId == 0) return@LaunchedEffect
        val firstKey = if (uiState.items.isNotEmpty()) "ugc_0" else null
        val candidates =
            buildContentEntryFocusKeys(
                savedKey = focusSaver.savedKeyValue(),
                expectedPrefix = "ugc_",
                firstItemKey = firstKey,
            )
        var focused = false
        if (candidates.isNotEmpty()) {
            repeat(6) {
                withFrameNanos { }
                focused =
                    candidates.any { key ->
                        runCatching { focusSaver.focusRequesterFor(key).requestFocus() }.getOrDefault(false)
                    }
                if (focused) return@repeat
            }
        }
        if (!focused) {
            withFrameNanos { }
            runCatching { navFocusRequester.requestFocus() }
        }
        onContentFocusHandled()
    }

    BackHandler(enabled = isActive && (focusOnContent || navHasFocus)) {
        when (
            resolveMainBackAction(
                focusZone = if (focusOnContent) MainFocusZone.Content else MainFocusZone.TopNav,
                hasTopNav = true,
            )
        ) {
            MainBackAction.FocusTopNavAndScrollTop -> {
                if (focusSaver.savedKeyValue().startsWith("ugc_")) {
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
                        .onFocusChanged { navHasFocus = it.hasFocus },
                items = UgcTabItem.entries.toList(),
                selectedIndex = UgcTabItem.entries.indexOf(selectedTab),
                isLargePadding = !focusOnContent,
                onFocusLeft = onFocusLeftNav,
                onSelectedChanged = { nav ->
                    val tab = nav as UgcTabItem
                    if (tab != selectedTab) {
                        selectedTab = tab
                    }
                },
                onClick = { nav ->
                    val tab = nav as UgcTabItem
                    selectedTab = tab
                    scrollToTopSignal++
                    if (activeTab != tab) {
                        activeTab = tab
                        viewModel.switchType(tab.ugcTypeV2)
                    } else {
                        viewModel.refresh()
                    }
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
                            viewModel.refresh()
                            runCatching { navFocusRequester.requestFocus() }
                            return@onKeyEvent true
                        }
                        false
                    },
        ) {
            UgcGrid(
                viewModel = viewModel,
                navController = navController,
                focusSaver = focusSaver,
                onFocusLeftNav = onFocusLeftNav,
                scrollToTopSignal = scrollToTopSignal,
            )
        }
    }
}

/**
 * UGC 视频网格。
 *
 * 4 列网格 + 无限滚动，距离底部 20 条时触发加载更多。
 */
@Composable
private fun UgcGrid(
    viewModel: UgcViewModel,
    navController: NavController,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit,
    scrollToTopSignal: Int,
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            gridState.scrollToItem(0)
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index
        }.distinctUntilChanged()
            .filter { index ->
                index != null && index >= state.items.size - 20
            }.collect {
                viewModel.loadMore()
            }
    }

    TvLazyVerticalGrid(
        onHorizontalBoundary = { step ->
            if (step < 0) onFocusLeftNav()
        },
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = state.items,
            key = { index, item -> "${item.aid}_$index" },
            contentType = { _, _ -> "ugc_video_card" },
        ) { index, item ->
            val cardData =
                remember(item) {
                    VideoCardData(
                        avid = item.aid,
                        title = item.title,
                        cover = item.cover,
                        playString = item.play.takeIf { it != -1 }.toWanString(),
                        danmakuString = item.danmaku.takeIf { it != -1 }.toWanString(),
                        timeString = (item.duration * 1000L).formatHourMinSec(),
                        upName = item.author,
                        upMid = item.authorMid,
                        pubTime = item.pubTime,
                    )
                }
            SmallVideoCard(
                modifier = Modifier.focusSaverItem(focusSaver, "ugc_$index"),
                data = cardData,
                onClick = {
                    navController.navigateFromVideoCard(cardData)
                },
                onGoToDetailPage = {
                    navController.navigateFromVideoCard(cardData, forceDetail = true)
                },
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            ListFooterTip(
                isLoading = state.loading,
                isError = state.error,
                hasMore = state.hasMore,
                itemsIsEmpty = state.items.isEmpty(),
                onRetry = { viewModel.loadMore() },
            )
        }
    }
}
