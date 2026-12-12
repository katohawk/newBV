package dev.frost819.newbv.app.ui.screen.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.rememberDrawerState
import dev.frost819.newbv.app.ui.component.rememberDoublePressExit
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.ui.component.user.UserPanel
import dev.frost819.newbv.app.ui.navigation.navigateToVideoById
import dev.frost819.newbv.app.ui.screen.home.HomeContent
import dev.frost819.newbv.app.viewmodel.user.UserViewModel
import dev.frost819.newbv.data.datastore.LeftNaviItem
import dev.frost819.newbv.data.datastore.Prefs
import kotlinx.coroutines.delay

/**
 * 主页面框架。
 *
 * 左侧 [NavigationDrawer]（永久展开）+ 右侧内容区（[AnimatedContent] 切换）。
 *
 * 左侧栏：用户头像（点击显示 [UserPanel]）+ 6 导航项 + 设置。
 * 内容区：Home / Search / Personal / UGC / PGC / Live（后 5 项为占位）。
 *
 * 双击返回退出：首次返回显示 Toast，3 秒内再次返回退出 App。
 *
 * @param navController 导航控制器（跳转设置/登录等页面）。
 */
@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    navController: NavController,
    userViewModel: UserViewModel = hiltViewModel(),
) {
    val userUiState by userViewModel.uiState.collectAsState()
    val context = LocalContext.current
    var showUserPanel by remember { mutableStateOf(false) }
    var focusedDrawerItem by rememberSaveable { mutableStateOf(Prefs.homeLeftNavItem) }
    var selectedDrawerItem by rememberSaveable { mutableStateOf(Prefs.homeLeftNavItem) }
    var focusInitialized by rememberSaveable { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    // 侧栏焦点快速上下划过时做 150ms 防抖，避免每经过一项就整页重建并并发发请求。
    LaunchedEffect(focusedDrawerItem) {
        if (focusedDrawerItem != selectedDrawerItem) {
            delay(150)
            selectedDrawerItem = focusedDrawerItem
        }
    }

    // 左侧页面保留各自的子 Tab，重新进入时刷新当前分区，而不是错配到默认标题。
    val sectionState = rememberSaveableStateHolder()
    val homeFocusRequester = remember { FocusRequester() }
    val drawerFocusRequester = remember { FocusRequester() }
    val focusSaver = rememberFocusSaver()
    var drawerHasFocus by remember { mutableStateOf(false) }
    var pendingContentFocusTarget by remember { mutableStateOf<LeftNaviItem?>(null) }
    var contentFocusRequestId by remember { mutableIntStateOf(0) }

    // 仅"返回 MainScreen"时恢复焦点；首次进入不恢复，
    // 否则启动阶段系统自动聚焦左侧栏头像产生的 key 会把焦点抢回头像。
    if (focusInitialized) {
        focusSaver.RestoreFocus()
    }

    val handleBack =
        rememberDoublePressExit(
            onExit = { (context as? android.app.Activity)?.finish() },
            message = "再按一次退出",
        )

    // 侧栏按右键或确认键进入内容区：立即提交未完成的防抖切页，
    // 再交由目标页在挂载后的下一帧精准落焦（避免防抖期内落到旧页或丢焦）。
    val requestFocusToContent: (LeftNaviItem) -> Boolean = { target ->
        focusedDrawerItem = target
        selectedDrawerItem = target
        pendingContentFocusTarget = target
        contentFocusRequestId++
        true
    }

    val focusLeftDrawer: () -> Unit = {
        pendingContentFocusTarget = null
        runCatching { drawerFocusRequester.requestFocus() }
    }

    LaunchedEffect(Unit) {
        if (!focusInitialized) {
            focusInitialized = true
            // 冷启动时 Compose 会默认聚焦首个可聚焦元素（左侧栏头像），
            // 该焦点会被 FocusSaver 记录，导致 RestoreFocus 随后把焦点抢回头像。
            // 首次进入时先清除这个被污染的 key，再强制聚焦内容区。
            focusSaver.clearFocusedKey()
            requestFocusToContent(selectedDrawerItem)
        }
    }

    BackHandler {
        if (drawerHasFocus) {
            handleBack()
        } else {
            focusLeftDrawer()
        }
    }

    NavigationDrawer(
        modifier = modifier,
        drawerContent = {
            LeftNaviContent(
                modifier = Modifier.onFocusChanged { drawerHasFocus = it.hasFocus },
                isLogin = userUiState.isLogin,
                avatar = userUiState.avatar,
                selectedItem = focusedDrawerItem,
                selectedItemFocusRequester = drawerFocusRequester,
                onLeftNaviItemChanged = { focusedDrawerItem = it },
                onLeftNaviItemConfirmed = { item ->
                    requestFocusToContent(item)
                },
                onOpenSettings = {
                    navController.navigate(dev.frost819.newbv.app.ui.navigation.SettingsRoute)
                },
                onFocusToContent = { requestFocusToContent(focusedDrawerItem) },
                onShowUserPanel = {
                    showUserPanel = true
                },
                onLogin = {
                    navController.navigate(dev.frost819.newbv.app.ui.navigation.LoginRoute)
                },
                focusSaver = focusSaver,
            )
        },
        drawerState = drawerState,
    ) {
        Box(modifier = Modifier) {
            AnimatedContent(
                targetState = selectedDrawerItem,
                label = "main-animated-content",
                transitionSpec = {
                    val coefficient = 24
                    if (leftNaviDisplayOrder.indexOf(targetState) < leftNaviDisplayOrder.indexOf(initialState)) {
                        fadeIn(tween(120)) + slideInVertically(tween(120)) { -it / coefficient } togetherWith
                            fadeOut(tween(100)) + slideOutVertically(tween(100)) { it / coefficient }
                    } else {
                        fadeIn(tween(120)) + slideInVertically(tween(120)) { it / coefficient } togetherWith
                            fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it / coefficient }
                    }
                },
            ) { screen ->
                val isScreenActive = screen == selectedDrawerItem
                val focusRequestId =
                    if (isScreenActive && pendingContentFocusTarget == screen) {
                        contentFocusRequestId
                    } else {
                        0
                    }
                val onFocusHandled: () -> Unit = {
                    if (pendingContentFocusTarget == screen) {
                        pendingContentFocusTarget = null
                    }
                }
                sectionState.SaveableStateProvider(screen) {
                    when (screen) {
                        LeftNaviItem.Home ->
                            HomeContent(
                                onFocusLeftNav = focusLeftDrawer,
                                isActive = isScreenActive,
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                            )
                        LeftNaviItem.Search -> {
                            val searchInputViewModel: dev.frost819.newbv.app.viewmodel.search.SearchInputViewModel =
                                androidx.hilt.navigation.compose
                                    .hiltViewModel()
                            dev.frost819.newbv.app.ui.screen.search.SearchInputContent(
                                viewModel = searchInputViewModel,
                                isActive = isScreenActive,
                                focusRequester = homeFocusRequester,
                                focusSaver = focusSaver,
                                onFocusLeftNav = focusLeftDrawer,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                                onSearch = { keyword ->
                                    if (!navController.navigateToVideoById(keyword)) {
                                        searchInputViewModel.commitSearch(keyword) {
                                            navController.navigate(
                                                dev.frost819.newbv.app.ui.navigation
                                                    .SearchResultRoute(keyword = keyword),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                        LeftNaviItem.Personal ->
                            dev.frost819.newbv.app.ui.screen.personal.PersonalContent(
                                onFocusLeftNav = focusLeftDrawer,
                                isActive = isScreenActive,
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                            )
                        LeftNaviItem.UGC ->
                            dev.frost819.newbv.app.ui.screen.ugc.UgcContent(
                                onFocusLeftNav = focusLeftDrawer,
                                isActive = isScreenActive,
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                            )
                        LeftNaviItem.PGC ->
                            dev.frost819.newbv.app.ui.screen.pgc.PgcContent(
                                onFocusLeftNav = focusLeftDrawer,
                                isActive = isScreenActive,
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                            )
                        LeftNaviItem.Live ->
                            dev.frost819.newbv.app.ui.screen.live.LiveContent(
                                onFocusLeftNav = focusLeftDrawer,
                                isActive = isScreenActive,
                                navFocusRequester = homeFocusRequester,
                                navController = navController,
                                focusSaver = focusSaver,
                                contentFocusRequestId = focusRequestId,
                                onContentFocusHandled = onFocusHandled,
                            )
                    }
                }
            }

            if (showUserPanel) {
                val userPanelFocusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    runCatching { userPanelFocusRequester.requestFocus() }
                }
                BackHandler { showUserPanel = false }
                Dialog(
                    onDismissRequest = { showUserPanel = false },
                    properties =
                        DialogProperties(
                            usePlatformDefaultWidth = false,
                            dismissOnBackPress = true,
                        ),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.6f)),
                    ) {
                        UserPanel(
                            modifier =
                                Modifier
                                    .align(Alignment.Center)
                                    .width(400.dp)
                                    .padding(12.dp),
                            focusRequester = userPanelFocusRequester,
                            onHide = { showUserPanel = false },
                            onGoUserSwitch = {
                                showUserPanel = false
                                navController.navigate(dev.frost819.newbv.app.ui.navigation.UserSwitchRoute)
                            },
                            onGoFollowList = {
                                showUserPanel = false
                                val uid = userUiState.uid
                                if (uid != 0L) {
                                    navController.navigate(
                                        dev.frost819.newbv.app.ui.navigation
                                            .FollowRoute(mid = uid),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 占位内容（UGC/PGC/Live 等未实现的页面）。
 */
@Composable
private fun PlaceholderContent(title: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        androidx.tv.material3.Text(
            text = "$title (待实现)",
            style = androidx.tv.material3.MaterialTheme.typography.displaySmall,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaceholderContentPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        PlaceholderContent(title = "分区")
    }
}
