package dev.frost819.newbv.app.ui.screen.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.HomeTabItem
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.screen.main.MainBackAction
import dev.frost819.newbv.app.ui.screen.main.MainFocusZone
import dev.frost819.newbv.app.ui.screen.main.buildContentEntryFocusKeys
import dev.frost819.newbv.app.ui.screen.main.resolveMainBackAction
import dev.frost819.newbv.app.viewmodel.home.HomeViewModel
import dev.frost819.newbv.app.viewmodel.personal.PersonalViewModel
import dev.frost819.newbv.biliapi.entity.user.ToViewItem
import dev.frost819.newbv.data.datastore.HomeTopNavItem
import dev.frost819.newbv.data.datastore.PersonalTopNavItem
import dev.frost819.newbv.data.datastore.Prefs
import androidx.compose.material3.Scaffold as Material3Scaffold

/**
 * 按实际稍后再看分组选择首张卡片；空列表不请求卡片焦点。
 *
 * @param items 当前账户已加载的稍后再看列表。
 */
internal fun firstToViewItemKey(items: List<ToViewItem>): String? =
    when {
        items.any { it.progress != -1 } -> "toview_unwatched_0"
        items.isNotEmpty() -> "toview_watched_0"
        else -> null
    }

/**
 * 首页内容（TopNav + 4 个子 Tab）。
 *
 * Tab 顺序固定为：推荐、热门、历史、稍后再看。
 * Tab 切换使用 [AnimatedContent] 横向滑动并恢复纵向位置；推荐最左侧进入侧栏，最后一页右侧循环到推荐。
 * 首页四个 Tab 都保留缓存，不因切换自动刷新；点击标题或菜单键可手动刷新。
 *
 * @param navFocusRequester 顶部 Tab 的焦点请求器（由 MainScreen 传入）。
 * @param navController 导航控制器（跳转详情页等）。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param onFocusLeftNav 推荐列表或顶栏最左侧按左键时聚焦当前侧栏项。
 * @param isActive 当前内容是否仍为主页面选中的导航项。
 * @param contentFocusRequestId 侧栏请求聚焦内容区时递增的令牌（0 表示无待处理请求）。
 * @param onContentFocusHandled 侧栏聚焦请求消费完成后的回调。
 */
@Composable
fun HomeContent(
    navFocusRequester: FocusRequester,
    navController: NavController,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit,
    isActive: Boolean = true,
    contentFocusRequestId: Int = 0,
    onContentFocusHandled: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val homeTabs =
        remember {
            listOf(
                HomeTopNavItem.Recommend,
                HomeTopNavItem.Popular,
                HomeTopNavItem.History,
                HomeTopNavItem.ToView,
            )
        }
    val firstTab =
        remember {
            Prefs.firstHomeTopNavItem.takeIf { it in homeTabs } ?: HomeTopNavItem.Recommend
        }
    var selectedTab by rememberSaveable { mutableStateOf(firstTab) }
    val tabContentState = rememberSaveableStateHolder()
    val tabFocusKeys = rememberSaveable { hashMapOf<HomeTopNavItem, String>() }
    val tabScrollSignals = remember { mutableStateMapOf<HomeTopNavItem, Int>() }
    var pendingTabFocus by remember { mutableStateOf<HomeTopNavItem?>(null) }
    var pendingRefreshFocusTab by remember { mutableStateOf<HomeTopNavItem?>(null) }
    var refreshObservedLoading by remember { mutableStateOf(false) }
    var refreshRequestSeq by remember { mutableIntStateOf(0) }
    val selectedTabFocusRequester = remember { FocusRequester() }
    var focusOnContent by remember { mutableStateOf(false) }
    // 顶部 Tab 区域是否持有焦点
    var navHasFocus by remember { mutableStateOf(false) }
    var initialNavFocusSeen by remember { mutableStateOf(false) }
    // 冷启动默认把光标落到第一个 Tab 的第一个视频卡片上；
    // 落焦成功或用户已主动移动焦点后置 false，避免后续抢占焦点
    var pendingInitialFocus by rememberSaveable { mutableStateOf(true) }
    val uiState by viewModel.uiState.collectAsState()
    // 与个人页共享同一 ViewModel 实例；首页切换只加载尚未加载的数据。
    val personalViewModel: PersonalViewModel = hiltViewModel()
    val personalState by personalViewModel.uiState.collectAsState()
    val accountKey =
        when (selectedTab) {
            HomeTopNavItem.History, HomeTopNavItem.ToView -> personalState.currentUid to personalState.isLogin
            else -> uiState.currentUid to uiState.isLogin
        }
    LaunchedEffect(selectedTab, accountKey, isActive) {
        if (isActive) {
            when (selectedTab) {
                HomeTopNavItem.History -> personalViewModel.ensureLoaded(PersonalTopNavItem.History)
                HomeTopNavItem.ToView -> personalViewModel.ensureLoaded(PersonalTopNavItem.ToView)
                else -> viewModel.ensureLoaded(selectedTab)
            }
        }
    }

    fun tabFocusPrefix(tab: HomeTopNavItem): String =
        when (tab) {
            HomeTopNavItem.Recommend, HomeTopNavItem.Dynamics -> "rcmd_"
            HomeTopNavItem.Popular -> "popular_"
            HomeTopNavItem.History -> "history_"
            HomeTopNavItem.ToView -> "toview_"
        }

    fun triggerScrollToTop(tab: HomeTopNavItem) {
        tabScrollSignals[tab] = (tabScrollSignals[tab] ?: 0) + 1
    }

    fun triggerRefresh(tab: HomeTopNavItem) {
        tabFocusKeys.remove(tab)
        triggerScrollToTop(tab)
        pendingInitialFocus = false
        pendingTabFocus = null
        pendingRefreshFocusTab = tab
        refreshObservedLoading = false
        refreshRequestSeq++
        when (tab) {
            HomeTopNavItem.History -> personalViewModel.refresh(PersonalTopNavItem.History)
            HomeTopNavItem.ToView -> personalViewModel.refresh(PersonalTopNavItem.ToView)
            else -> viewModel.refresh(tab)
        }
    }

    val tabItems = remember { homeTabs.map { HomeTabItem(it) } }
    val switchTabAtBoundary: (Int) -> Unit = { step ->
        if (isActive) {
            pendingInitialFocus = false
            pendingRefreshFocusTab = null
            val currentKey = focusSaver.savedKeyValue()
            if (currentKey.startsWith(tabFocusPrefix(selectedTab))) {
                tabFocusKeys[selectedTab] = currentKey
            }
            if (step < 0 && selectedTab == homeTabs.first()) {
                pendingTabFocus = null
                onFocusLeftNav()
            } else {
                val next = homeTabs[(homeTabs.indexOf(selectedTab) + step + homeTabs.size) % homeTabs.size]
                pendingTabFocus = next
                selectedTab = next
            }
        }
    }

    val firstSelectedKey =
        when (selectedTab) {
            HomeTopNavItem.Recommend, HomeTopNavItem.Dynamics -> firstRecommendItemKey(uiState)
            HomeTopNavItem.Popular -> if (uiState.popularItems.isNotEmpty()) "popular_0" else null
            HomeTopNavItem.History -> if (personalState.historyItems.isNotEmpty()) "history_0" else null
            HomeTopNavItem.ToView -> firstToViewItemKey(personalViewModel.toViewItems)
        }
    val selectedLoading =
        when (selectedTab) {
            HomeTopNavItem.Recommend, HomeTopNavItem.Dynamics -> uiState.recommendLoading
            HomeTopNavItem.Popular -> uiState.popularLoading
            HomeTopNavItem.History -> personalState.historyLoading
            HomeTopNavItem.ToView -> personalState.toViewLoading
        }

    // 侧栏按右键或确认键进入首页时，等待当前页挂载后的帧，优先落焦上次聚焦卡片或首张卡片，空列表时退回顶栏。
    LaunchedEffect(contentFocusRequestId, isActive) {
        if (!isActive || contentFocusRequestId == 0) return@LaunchedEffect
        val candidates =
            buildContentEntryFocusKeys(
                savedKey = tabFocusKeys[selectedTab] ?: focusSaver.savedKeyValue(),
                expectedPrefix = tabFocusPrefix(selectedTab),
                firstItemKey = firstSelectedKey,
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
        if (focused) {
            pendingInitialFocus = false
        } else {
            withFrameNanos { }
            runCatching { navFocusRequester.requestFocus() }
        }
        onContentFocusHandled()
    }

    LaunchedEffect(selectedTab, pendingTabFocus, firstSelectedKey, selectedLoading, isActive) {
        if (!isActive) {
            pendingTabFocus = null
            return@LaunchedEffect
        }
        if (pendingTabFocus != selectedTab) return@LaunchedEffect
        // 逐帧等待切换后的 LazyGrid 挂载，过滤空串/失效 key，避免固定等待与 530ms 空转丢键。
        val savedKey = tabFocusKeys[selectedTab]?.takeIf { it.startsWith(tabFocusPrefix(selectedTab)) }
        repeat(6) { frame ->
            withFrameNanos { }
            val focusedSaved =
                savedKey?.let { key ->
                    runCatching { focusSaver.focusRequesterFor(key).requestFocus() }.getOrDefault(false)
                } ?: false
            if (focusedSaved) {
                pendingTabFocus = null
                return@LaunchedEffect
            }
            if ((savedKey == null || frame >= 2) &&
                firstSelectedKey != null &&
                runCatching { focusSaver.focusRequesterFor(firstSelectedKey).requestFocus() }.getOrDefault(false)
            ) {
                pendingTabFocus = null
                return@LaunchedEffect
            }
        }
        if (firstSelectedKey != null) {
            runCatching { focusSaver.focusRequesterFor(firstSelectedKey).requestFocus() }
            pendingTabFocus = null
        } else {
            // 空列表或加载失败仍有可操作的焦点；数据到达后会再次进入列表。
            runCatching { selectedTabFocusRequester.requestFocus() }
            if (!selectedLoading) pendingTabFocus = null
        }
    }

    // 刷新完成后自动滚回顶部并把焦点落到新数据的第一张卡片；空列表或失败时停留在顶栏以便重试。
    LaunchedEffect(
        pendingRefreshFocusTab,
        refreshRequestSeq,
        selectedTab,
        selectedLoading,
        firstSelectedKey,
        isActive,
    ) {
        if (!isActive || pendingRefreshFocusTab != selectedTab) {
            pendingRefreshFocusTab = null
            refreshObservedLoading = false
            return@LaunchedEffect
        }
        if (selectedLoading) {
            refreshObservedLoading = true
            return@LaunchedEffect
        }
        if (!refreshObservedLoading) return@LaunchedEffect
        if (firstSelectedKey != null) {
            triggerScrollToTop(selectedTab)
            repeat(6) {
                withFrameNanos { }
                val focused =
                    runCatching {
                        focusSaver.focusRequesterFor(firstSelectedKey).requestFocus()
                    }.getOrDefault(false)
                if (focused) {
                    pendingRefreshFocusTab = null
                    refreshObservedLoading = false
                    return@LaunchedEffect
                }
            }
        }
        runCatching { selectedTabFocusRequester.requestFocus() }
        pendingRefreshFocusTab = null
        refreshObservedLoading = false
    }

    // 首个 Tab 的第一个卡片对应的焦点 key（各子页面的 focusSaverItem 命名不同）
    val firstTabInitialFocusKey =
        when (firstTab) {
            HomeTopNavItem.Recommend, HomeTopNavItem.Dynamics -> firstRecommendItemKey(uiState)
            HomeTopNavItem.Popular -> if (uiState.popularItems.isNotEmpty()) "popular_0" else null
            HomeTopNavItem.History -> if (personalState.historyItems.isNotEmpty()) "history_0" else null
            HomeTopNavItem.ToView -> firstToViewItemKey(personalViewModel.toViewItems)
        }

    // 冷启动零延迟响应式落焦：首屏数据一渲染就立刻把焦点移到第一张卡片；
    // 若用户已主动移到内容区、切 Tab 或离开到侧栏，则立刻放弃自动落焦。
    LaunchedEffect(
        pendingInitialFocus,
        isActive,
        firstTab,
        selectedTab,
        firstTabInitialFocusKey,
        navHasFocus,
        focusOnContent,
    ) {
        if (!pendingInitialFocus || !isActive) return@LaunchedEffect
        if (focusOnContent || selectedTab != firstTab) {
            pendingInitialFocus = false
            return@LaunchedEffect
        }
        if (navHasFocus) {
            initialNavFocusSeen = true
        } else if (initialNavFocusSeen) {
            // 焦点曾落到顶栏后又离开且不在内容区，说明用户移去了侧栏，不再抢焦点。
            pendingInitialFocus = false
            return@LaunchedEffect
        }
        val key = firstTabInitialFocusKey ?: return@LaunchedEffect
        repeat(6) {
            withFrameNanos { }
            if (focusOnContent || selectedTab != firstTab) {
                pendingInitialFocus = false
                return@LaunchedEffect
            }
            val focused =
                runCatching {
                    focusSaver.focusRequesterFor(key).requestFocus()
                }.getOrDefault(false)
            if (focused) {
                pendingInitialFocus = false
                return@LaunchedEffect
            }
        }
    }

    // 返回键分层回退：内容区按返回先回顶栏并滚回顶部，顶栏按返回再回左侧栏。
    BackHandler(enabled = isActive && (focusOnContent || navHasFocus)) {
        when (
            resolveMainBackAction(
                focusZone = if (focusOnContent) MainFocusZone.Content else MainFocusZone.TopNav,
                hasTopNav = true,
            )
        ) {
            MainBackAction.FocusTopNavAndScrollTop -> {
                pendingInitialFocus = false
                pendingTabFocus = null
                pendingRefreshFocusTab = null
                tabFocusKeys.remove(selectedTab)
                if (focusSaver.savedKeyValue().startsWith(tabFocusPrefix(selectedTab))) {
                    focusSaver.clearFocusedKey()
                }
                triggerScrollToTop(selectedTab)
                runCatching { navFocusRequester.requestFocus() }
            }
            MainBackAction.FocusLeftDrawer -> {
                pendingInitialFocus = false
                pendingRefreshFocusTab = null
                onFocusLeftNav()
            }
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
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                pendingTabFocus = null
                                if (event.key == Key.DirectionLeft ||
                                    event.key == Key.DirectionRight ||
                                    event.key == Key.DirectionDown
                                ) {
                                    pendingRefreshFocusTab = null
                                }
                            }
                            false
                        },
                items = tabItems,
                selectedIndex = tabItems.indexOf(HomeTabItem(selectedTab)),
                isLargePadding = !focusOnContent,
                selectedTabFocusRequester = selectedTabFocusRequester,
                onFocusLeft = {
                    pendingInitialFocus = false
                    pendingRefreshFocusTab = null
                    onFocusLeftNav()
                },
                onSelectedChanged = selectTab@{ nav ->
                    val tab = (nav as HomeTabItem).item
                    // 切换时旧网格销毁会临时自动聚焦旧标题，不能让它撤销目标 Tab。
                    if (pendingTabFocus != null && tab != selectedTab) return@selectTab
                    if (tab != selectedTab) {
                        val key = focusSaver.savedKeyValue()
                        if (key.startsWith(tabFocusPrefix(selectedTab))) tabFocusKeys[selectedTab] = key
                        pendingTabFocus = null
                        pendingRefreshFocusTab = null
                    }
                    selectedTab = tab
                },
                onClick = { nav ->
                    val tab = (nav as HomeTabItem).item
                    // 显式点击 Tab 按钮时刷新并自动回顶
                    triggerRefresh(tab)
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
                            triggerRefresh(selectedTab)
                            runCatching { navFocusRequester.requestFocus() }
                            return@onKeyEvent true
                        }
                        false
                    },
        ) {
            AnimatedContent(
                targetState = selectedTab,
                label = "home-animated-content",
                transitionSpec = {
                    val coefficient = 14
                    if (tabItems.indexOf(HomeTabItem(targetState)) <
                        tabItems.indexOf(HomeTabItem(initialState))
                    ) {
                        fadeIn(tween(140)) + slideInHorizontally(tween(140)) { -it / coefficient } togetherWith
                            fadeOut(tween(110)) + slideOutHorizontally(tween(110)) { it / coefficient }
                    } else {
                        fadeIn(tween(140)) + slideInHorizontally(tween(140)) { it / coefficient } togetherWith
                            fadeOut(tween(110)) + slideOutHorizontally(tween(110)) { -it / coefficient }
                    }
                },
            ) { screen ->
                val scrollSignal = tabScrollSignals[screen] ?: 0
                tabContentState.SaveableStateProvider(screen) {
                    when (screen) {
                        HomeTopNavItem.Recommend ->
                            RecommendScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onFocusTopNav = { navFocusRequester.requestFocus() },
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        HomeTopNavItem.Popular ->
                            PopularScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        HomeTopNavItem.History ->
                            dev.frost819.newbv.app.ui.screen.personal.HistoryScreen(
                                viewModel = personalViewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        HomeTopNavItem.ToView ->
                            dev.frost819.newbv.app.ui.screen.personal.ToViewScreen(
                                viewModel = personalViewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        // 动态 Tab 已从首页移除；保留分支以穷尽枚举（偏好兼容旧数据）
                        HomeTopNavItem.Dynamics ->
                            PopularScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                scrollToTopSignal = scrollSignal,
                            )
                    }
                }
            }
        }
    }
}
