package dev.frost819.newbv.app.ui.screen.personal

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
import dev.frost819.newbv.app.ui.component.PersonalTabItem
import dev.frost819.newbv.app.ui.component.TopNav
import dev.frost819.newbv.app.ui.screen.home.firstToViewItemKey
import dev.frost819.newbv.app.ui.screen.main.MainBackAction
import dev.frost819.newbv.app.ui.screen.main.MainFocusZone
import dev.frost819.newbv.app.ui.screen.main.buildContentEntryFocusKeys
import dev.frost819.newbv.app.ui.screen.main.resolveMainBackAction
import dev.frost819.newbv.app.viewmodel.personal.PersonalViewModel
import dev.frost819.newbv.data.datastore.PersonalTopNavItem
import dev.frost819.newbv.data.datastore.Prefs
import androidx.compose.material3.Scaffold as Material3Scaffold

/**
 * 个人页内容（TopNav + 4 个子 Tab）。
 *
 * 与首页对齐的切换手感：
 * - [SaveableStateProvider] 保留各 Tab 滚动位置；
 * - 网格左右边界无缝切换 Tab（最左首个 Tab 返回侧栏当前项）；
 * - 切换时按需加载（[PersonalViewModel.ensureLoaded]），点击顶栏或按菜单键才手动刷新并回顶；
 * - 返回键分层回退：内容区 → 顶栏并回顶 → 侧栏。
 *
 * @param navFocusRequester 顶部 Tab 的焦点请求器（由 MainScreen 传入）。
 * @param navController 导航控制器（跳转详情页等）。
 * @param focusSaver 焦点恢复器（由 MainScreen 共享传入）。
 * @param onFocusLeftNav 列表最左侧或首个顶栏 Tab 按左键时聚焦当前侧栏项。
 * @param isActive 当前内容是否仍为主页面选中的导航项。
 * @param contentFocusRequestId 侧栏请求聚焦内容区时递增的令牌（0 表示无待处理请求）。
 * @param onContentFocusHandled 侧栏聚焦请求消费完成后的回调。
 * @param viewModel 个人页 ViewModel。
 */
@Composable
fun PersonalContent(
    navFocusRequester: FocusRequester,
    navController: NavController,
    focusSaver: FocusSaver,
    onFocusLeftNav: () -> Unit = {},
    isActive: Boolean = true,
    contentFocusRequestId: Int = 0,
    onContentFocusHandled: () -> Unit = {},
    viewModel: PersonalViewModel = hiltViewModel(),
) {
    val firstTab = remember { Prefs.firstPersonalTopNavItem }
    var selectedTab by rememberSaveable { mutableStateOf(firstTab) }
    val tabContentState = rememberSaveableStateHolder()
    val tabFocusKeys = rememberSaveable { hashMapOf<PersonalTopNavItem, String>() }
    val tabScrollSignals = remember { mutableStateMapOf<PersonalTopNavItem, Int>() }
    var pendingTabFocus by remember { mutableStateOf<PersonalTopNavItem?>(null) }
    var pendingRefreshFocusTab by remember { mutableStateOf<PersonalTopNavItem?>(null) }
    var refreshObservedLoading by remember { mutableStateOf(false) }
    var refreshRequestSeq by remember { mutableIntStateOf(0) }
    val selectedTabFocusRequester = remember { FocusRequester() }
    var focusOnContent by remember { mutableStateOf(false) }
    var navHasFocus by remember { mutableStateOf(false) }
    val state by viewModel.uiState.collectAsState()

    val orderedTabs =
        remember {
            val allItems = PersonalTopNavItem.entries
            val startIndex = allItems.indexOf(firstTab)
            if (startIndex == -1) {
                allItems.toList()
            } else {
                allItems.drop(startIndex) + allItems.take(startIndex)
            }
        }
    val reorderedItems = remember(orderedTabs) { orderedTabs.map { PersonalTabItem(it) } }

    LaunchedEffect(selectedTab, state.currentUid, state.isLogin, isActive) {
        if (isActive) {
            viewModel.ensureLoaded(selectedTab)
        }
    }

    fun tabFocusPrefix(tab: PersonalTopNavItem): String =
        when (tab) {
            PersonalTopNavItem.ToView -> "toview_"
            PersonalTopNavItem.History -> "history_"
            PersonalTopNavItem.Favorite -> "favorite_"
            PersonalTopNavItem.FollowingSeason -> "season_"
        }

    fun triggerScrollToTop(tab: PersonalTopNavItem) {
        tabScrollSignals[tab] = (tabScrollSignals[tab] ?: 0) + 1
    }

    fun triggerRefresh(tab: PersonalTopNavItem) {
        tabFocusKeys.remove(tab)
        triggerScrollToTop(tab)
        pendingTabFocus = null
        pendingRefreshFocusTab = tab
        refreshObservedLoading = false
        refreshRequestSeq++
        viewModel.refresh(tab)
    }

    val firstSelectedKey =
        when (selectedTab) {
            PersonalTopNavItem.ToView -> firstToViewItemKey(viewModel.toViewItems)
            PersonalTopNavItem.History -> if (state.historyItems.isNotEmpty()) "history_0" else null
            PersonalTopNavItem.Favorite -> if (state.favoriteItems.isNotEmpty()) "favorite_0" else null
            PersonalTopNavItem.FollowingSeason -> if (state.followingSeasons.isNotEmpty()) "season_0" else null
        }
    val selectedLoading =
        when (selectedTab) {
            PersonalTopNavItem.ToView -> state.toViewLoading
            PersonalTopNavItem.History -> state.historyLoading
            PersonalTopNavItem.Favorite -> state.favoriteLoading
            PersonalTopNavItem.FollowingSeason -> state.followingLoading
        }

    val switchTabAtBoundary: (Int) -> Unit = { step ->
        if (isActive) {
            pendingRefreshFocusTab = null
            val currentKey = focusSaver.savedKeyValue()
            if (currentKey.startsWith(tabFocusPrefix(selectedTab))) {
                tabFocusKeys[selectedTab] = currentKey
            }
            if (step < 0 && selectedTab == orderedTabs.first()) {
                pendingTabFocus = null
                onFocusLeftNav()
            } else {
                val next =
                    orderedTabs[(orderedTabs.indexOf(selectedTab) + step + orderedTabs.size) % orderedTabs.size]
                pendingTabFocus = next
                selectedTab = next
            }
        }
    }

    // 侧栏按右键或确认键进入个人页时，优先直达上次聚焦卡片或首张卡片，空列表时退回顶栏。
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
        if (!focused) {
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
            runCatching { selectedTabFocusRequester.requestFocus() }
            if (!selectedLoading) pendingTabFocus = null
        }
    }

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

    BackHandler(enabled = isActive && (focusOnContent || navHasFocus)) {
        when (
            resolveMainBackAction(
                focusZone = if (focusOnContent) MainFocusZone.Content else MainFocusZone.TopNav,
                hasTopNav = true,
            )
        ) {
            MainBackAction.FocusTopNavAndScrollTop -> {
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
                items = reorderedItems,
                selectedIndex = reorderedItems.indexOf(PersonalTabItem(selectedTab)),
                isLargePadding = !focusOnContent,
                selectedTabFocusRequester = selectedTabFocusRequester,
                onFocusLeft = {
                    pendingRefreshFocusTab = null
                    onFocusLeftNav()
                },
                onSelectedChanged = selectTab@{ nav ->
                    val tab = (nav as PersonalTabItem).item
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
                    val tab = (nav as PersonalTabItem).item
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
                    // 菜单键刷新当前 Tab；若焦点在视频卡片上，卡片会先消费该键（弹出操作面板）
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
                label = "personal-animated-content",
                transitionSpec = {
                    val coefficient = 14
                    if (reorderedItems.indexOf(PersonalTabItem(targetState)) <
                        reorderedItems.indexOf(PersonalTabItem(initialState))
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
                        PersonalTopNavItem.ToView ->
                            ToViewScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        PersonalTopNavItem.History ->
                            HistoryScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        PersonalTopNavItem.Favorite ->
                            FavoriteScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                        PersonalTopNavItem.FollowingSeason ->
                            FollowingSeasonScreen(
                                viewModel = viewModel,
                                navController = navController,
                                focusSaver = focusSaver,
                                onTabBoundary = switchTabAtBoundary,
                                scrollToTopSignal = scrollSignal,
                            )
                    }
                }
            }
        }
    }
}
