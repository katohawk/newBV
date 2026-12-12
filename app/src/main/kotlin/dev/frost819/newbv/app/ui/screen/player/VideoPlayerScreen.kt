package dev.frost819.newbv.app.ui.screen.player

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.app.entity.player.shortcut.PlayerCustomShortcutAction
import dev.frost819.newbv.app.ui.component.comment.CommentDialogMode
import dev.frost819.newbv.app.ui.component.comment.CommentsDialog
import dev.frost819.newbv.app.ui.component.comment.PLAYER_COMMENTS_WIDTH_FRACTION
import dev.frost819.newbv.app.ui.component.player.ScreenMaskEditor
import dev.frost819.newbv.app.ui.component.player.ScreenMaskOverlay
import dev.frost819.newbv.app.ui.component.player.VideoInteractionDialog
import dev.frost819.newbv.app.ui.component.player.VideoPlayerController
import dev.frost819.newbv.app.ui.component.rememberDoublePressExit
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.component.videocard.isPgc
import dev.frost819.newbv.app.ui.navigation.UserSpaceRoute
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.ui.navigation.navigateToVideoDetailFromPlayer
import dev.frost819.newbv.app.ui.state.player.PlayerState
import dev.frost819.newbv.app.util.ToastUtils
import dev.frost819.newbv.app.util.VideoShotImageCache
import dev.frost819.newbv.app.util.spriteIndex
import dev.frost819.newbv.app.viewmodel.comment.CommentViewModel
import dev.frost819.newbv.app.viewmodel.player.DanmakuViewModel
import dev.frost819.newbv.app.viewmodel.player.PlayerMenuViewModel
import dev.frost819.newbv.app.viewmodel.player.PlayerViewModel
import dev.frost819.newbv.app.viewmodel.player.SubtitleViewModel
import dev.frost819.newbv.app.viewmodel.player.VideoListViewModel
import dev.frost819.newbv.biliapi.entity.danmaku.DanmakuMaskFrame
import dev.frost819.newbv.core.log.Loggers
import dev.frost819.newbv.danmaku.component.DanmakuPlayerCompose
import dev.frost819.newbv.danmaku.util.DanmakuMaskFinder
import dev.frost819.newbv.danmaku.util.bitmapMask
import dev.frost819.newbv.danmaku.util.calculateMaskDelay
import dev.frost819.newbv.danmaku.util.createDanmakuMaskBitmap
import dev.frost819.newbv.player.BvVideoPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlin.math.absoluteValue

/**
 * 视频播放器页面。
 *
 * 收集 5 个 ViewModel 的状态，组装 UI 层并传递给 [VideoPlayerController]。
 * 管理播放器生命周期、心跳、弹幕蒙版更新循环。
 */
@Composable
fun VideoPlayerScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel = hiltViewModel(),
    danmakuViewModel: DanmakuViewModel = hiltViewModel(),
    subtitleViewModel: SubtitleViewModel = hiltViewModel(),
    videoListViewModel: VideoListViewModel = hiltViewModel(),
    commentViewModel: CommentViewModel = hiltViewModel(),
    menuViewModel: PlayerMenuViewModel = hiltViewModel(),
) {
    val logger = Loggers.get("VideoPlayerScreen")
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val videoPlayer = playerViewModel.videoPlayer
    val danmakuPlayer = danmakuViewModel.danmakuPlayer

    val uiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val seekerState = playerViewModel.seekerState.collectAsStateWithLifecycle()
    val danmakuState by danmakuViewModel.danmakuState.collectAsStateWithLifecycle()
    val danmakuMask by danmakuViewModel.danmakuMask.collectAsStateWithLifecycle()
    val videoListState by videoListViewModel.videoListState.collectAsStateWithLifecycle()
    val subtitleState by subtitleViewModel.subtitleState.collectAsStateWithLifecycle()
    val subtitleId by subtitleViewModel.subtitleId.collectAsStateWithLifecycle()
    val subtitleData by subtitleViewModel.subtitleData.collectAsStateWithLifecycle()
    val subtitleList by subtitleViewModel.subtitleList.collectAsStateWithLifecycle()
    val sharedState by playerViewModel.videoSharedState.collectAsStateWithLifecycle()

    val screenMask by menuViewModel.screenMask.collectAsStateWithLifecycle()
    var isMaskEditing by remember { mutableStateOf(false) }

    val maskFinder = remember { DanmakuMaskFinder() }
    var currentDanmakuMaskFrame by remember { mutableStateOf<DanmakuMaskFrame?>(null) }
    var currentDanmakuMaskBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var playerVisible by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var showInteractionDialog by remember { mutableStateOf(false) }
    var resumeAfterInteraction by remember { mutableStateOf(false) }

    val videoShotCache = remember(uiState.videoShot, context) { VideoShotImageCache(context) }
    DisposableEffect(videoShotCache) {
        onDispose { videoShotCache.clear() }
    }

    // 在播放期间预热当前 Sprite，拖动时直接复用；切集或离开播放器才释放缓存。
    // 通过 snapshotFlow 在协程内读取 seekerState，避免顶层每 100ms 全量重组。
    val videoShot = uiState.videoShot
    LaunchedEffect(videoShotCache, videoShot) {
        val shot = videoShot ?: return@LaunchedEffect
        snapshotFlow { shot.spriteIndex((seekerState.value.currentTime / 1000).toInt()) }
            .distinctUntilChanged()
            .collect { index ->
                if (index == null) return@collect
                videoShotCache.retainWindow(index)
                try {
                    videoShotCache.getOrLoadImage(index, shot.imageUrls[index])
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    logger.warn { "Preload video shot failed: $error" }
                }
            }
    }

    // 打开互动面板：暂停播放与弹幕，并记录关闭后是否需要恢复
    fun openInteraction() {
        logger.info { "[CARD] openVideoInteraction aid=${uiState.aid}" }
        resumeAfterInteraction = uiState.playerState == PlayerState.Playing
        playerViewModel.pausePlayback()
        danmakuViewModel.pause()
        showInteractionDialog = true
    }

    // 关闭互动面板：返回键、面板按钮与自定义快捷键共用
    fun dismissInteraction() {
        showInteractionDialog = false
        if (resumeAfterInteraction) {
            playerViewModel.resumePlayback()
            danmakuViewModel.play()
        }
        resumeAfterInteraction = false
    }

    // 合并 UI 状态（包含 videoList 和 relatedVideos）
    val mergedUiState =
        remember(
            uiState,
            danmakuState,
            danmakuMask,
            subtitleState,
            subtitleId,
            subtitleData,
            subtitleList,
            videoListState,
        ) {
            uiState.copy(
                danmakuState = danmakuState,
                danmakuMask = danmakuMask,
                subtitleState = subtitleState,
                subtitleId = subtitleId,
                subtitleData = subtitleData,
                subtitleList = subtitleList,
                videoList = videoListState.videoList,
                relatedVideos =
                    if (uiState.isPgc) {
                        videoListState.relatedSeasons.map { VideoCardData.fromRelatedSeason(it) }
                    } else {
                        videoListState.relatedVideos.map { VideoCardData.fromRelatedVideo(it) }
                    },
                relatedLoading = videoListState.relatedLoading,
                relatedError = videoListState.relatedError,
            )
        }

    // UI Effect 收集
    LaunchedEffect(Unit) {
        playerViewModel.uiEffect.collect { effect ->
            when (effect) {
                dev.frost819.newbv.app.ui.state.player.PlayerUiEffect.FinishActivity -> {
                    if (!playerViewModel.uiState.value.commentsVisible) navController.popBackStack()
                }
                is dev.frost819.newbv.app.ui.state.player.PlayerUiEffect.ShowToast -> {
                    ToastUtils.show(context, effect.message)
                }
                dev.frost819.newbv.app.ui.state.player.PlayerUiEffect.PlayEnded -> {
                    playerViewModel.onPlaybackEnded()
                }
            }
        }
    }

    // 相关视频归属随当前播放视频切换（播放器内切视频不会更新导航路由参数）
    LaunchedEffect(uiState.aid, uiState.seasonId) {
        videoListViewModel.setCurrentVideo(uiState.aid, if (uiState.isPgc) uiState.seasonId else 0)
    }

    // 切换视频事件：协调弹幕/字幕/蒙版重载
    LaunchedEffect(Unit) {
        playerViewModel.videoSwitchEvent.collect { event ->
            danmakuViewModel.clearDanmaku()
            // 切集瞬间历史进度尚未异步加载，通常从第 1 段开始；
            // 断点续播 seek 后由下方进度同步驱动目标段加载
            danmakuViewModel.loadDanmaku(
                aid = event.aid,
                cid = event.cid,
                initialPositionMs = uiState.lastPlayed.toLong() * 1000,
            )
            danmakuViewModel.loadDanmakuMask()
            subtitleViewModel.clearSubtitle()
            subtitleViewModel.loadSubtitleList(event.aid, event.cid)
        }
    }

    // 弹幕时间轴同步：喂入视频位置，VM 内驱动分段加载并按位置跳变自动对齐引擎时钟
    LaunchedEffect(Unit) {
        playerViewModel.seekerState
            .map { it.currentTime }
            .collect { danmakuViewModel.onVideoPositionChanged(it) }
    }

    // 弹幕运行同步：视频播放中且未缓冲时弹幕运行，其余情况（暂停/出错/结束/缓冲）暂停
    LaunchedEffect(uiState.playerState, uiState.isBuffering) {
        if (uiState.playerState == PlayerState.Playing && !uiState.isBuffering) {
            danmakuViewModel.play()
        } else {
            danmakuViewModel.pause()
        }
    }

    // 弹幕倍速同步：初始默认倍速、菜单/快捷键切换、播放器重建等所有路径统一由播放速度状态驱动
    LaunchedEffect(uiState.playSpeed) {
        danmakuViewModel.updateSpeed(uiState.playSpeed)
    }

    // 心跳循环（5s 延迟后，每 15s 发送）
    LaunchedEffect(Unit) {
        delay(5000)
        while (isActive) {
            if (uiState.playerState == PlayerState.Playing) {
                playerViewModel.trySendHeartbeat()
            }
            delay(15000)
        }
    }

    val maskActive = playerVisible && danmakuState.maskEnabled && danmakuState.enabledTypes.isNotEmpty()

    // 隐藏的弹幕不需要查帧或生成位图；新的帧到来会取消旧转换任务。
    LaunchedEffect(currentDanmakuMaskFrame, maskActive) {
        val frame = currentDanmakuMaskFrame
        currentDanmakuMaskBitmap = if (maskActive && frame != null) createDanmakuMaskBitmap(frame) else null
    }

    // 弹幕蒙版更新循环
    LaunchedEffect(maskActive, danmakuMask) {
        currentDanmakuMaskFrame = null
        if (!maskActive || danmakuMask == null) {
            return@LaunchedEffect
        }
        maskFinder.reset()
        val mask = danmakuMask ?: return@LaunchedEffect
        var lastCheckTime = -1L
        while (isActive) {
            val currentTime = seekerState.value.currentTime
            val isPlaying = uiState.playerState == PlayerState.Playing
            val isTimeJumping = (currentTime - lastCheckTime).absoluteValue > 200
            if (isPlaying || isTimeJumping) {
                val foundFrame = maskFinder.findFrame(mask, currentTime)
                if (currentDanmakuMaskFrame != foundFrame) {
                    currentDanmakuMaskFrame = foundFrame
                }
                lastCheckTime = currentTime
                val delayTime = calculateMaskDelay(foundFrame, currentTime, isPlaying)
                delay(delayTime)
            } else {
                delay(500L)
            }
        }
    }

    // 生命周期管理：切到后台（HOME 等）时暂停并取消待执行的自动连播，
    // 避免倒计时在后台到点后启动播放器导致「无画面有声」；回到前台不自动续播，由用户手动开始
    DisposableEffect(lifecycleOwner) {
        danmakuViewModel.setRenderingEnabled(playerVisible)
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        playerVisible = true
                        danmakuViewModel.setRenderingEnabled(true)
                    }
                    Lifecycle.Event.ON_PAUSE -> {
                        playerVisible = false
                        danmakuViewModel.setRenderingEnabled(false)
                        // 无论当前是否在播放都取消待执行的自动连播：
                        // 播放已结束（倒计时进行中）时同样需要在后台放弃连播
                        playerViewModel.onPlayerPageInactive()
                    }
                    else -> {}
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            danmakuViewModel.setRenderingEnabled(false)
        }
    }

    // 双击退出：TV 遥控器（Controller onExit）和非 TV（BackHandler）共用同一计时器
    val handleBack =
        rememberDoublePressExit(
            onExit = { navController.popBackStack() },
            message = "再按一次退出播放",
        )
    BackHandler { handleBack() }

    PlayerCommentsViewport(
        commentsVisible = uiState.commentsVisible,
        comments = { panelModifier ->
            CommentsDialog(
                aid = uiState.aid,
                mode = CommentDialogMode.Player,
                viewModel = commentViewModel,
                panelModifier = panelModifier,
                onDismiss = { playerViewModel.setCommentsVisible(false) },
                onShortcutAction = { action ->
                    if (action == PlayerCustomShortcutAction.OpenComments) {
                        playerViewModel.setCommentsVisible(false)
                        true
                    } else {
                        false
                    }
                },
            )
        },
    ) { danmakuModifier ->
        VideoPlayerController(
            modifier = Modifier.fillMaxSize(),
            isPgc = uiState.isPgc,
            isLooping = uiState.isLooping,
            videoShotCache = videoShotCache,
            uiState = mergedUiState,
            seekerState = seekerState,
            onPlay = {
                logger.info { "[PLAYBACK] play aid=${uiState.aid}, cid=${uiState.cid}" }
                playerViewModel.togglePlayPause()
            },
            onPause = {
                logger.info { "[PLAYBACK] pause aid=${uiState.aid}, cid=${uiState.cid}" }
                playerViewModel.togglePlayPause()
            },
            onExit = {
                logger.info { "[PLAYBACK] exit aid=${uiState.aid}, cid=${uiState.cid}" }
                handleBack()
            },
            onGoTime = { time ->
                logger.info { "[PLAYBACK] seek aid=${uiState.aid}, cid=${uiState.cid}, positionMs=$time" }
                // 弹幕引擎时钟由进度喂入按位置跳变自动对齐，无需在此单独通知弹幕
                playerViewModel.seekToTime(time)
            },
            onBackToStart = { playerViewModel.backToStart() },
            onCancelSkipToNextEp = { playerViewModel.cancelPlayNext() },
            onPlayNewVideo = { item: VideoListItem ->
                logger.info { "[PLAYBACK] switch aid=${item.aid}, cid=${item.cid}" }
                playerViewModel.playNewVideo(item)
            },
            onPlayPrevious = { playerViewModel.playPreviousNow() },
            onPlayNext = { playerViewModel.playNextNow() },
            onVideoFocused = { playerViewModel.requestVideoPages(it) },
            onToggleLoop = {
                logger.info { "[PLAYBACK] loopToggle enabled=${!uiState.isLooping}" }
                playerViewModel.toggleLoop()
            },
            onToggleSubtitle = { subtitleViewModel.toggleSubtitle() },
            onGoToUpPage = {
                logger.info { "[NAV] playerToUp mid=${uiState.authorMid}" }
                navController.navigate(UserSpaceRoute(mid = uiState.authorMid, name = uiState.authorName)) {
                    launchSingleTop = true
                }
            },
            onGoToVideoDetail = {
                logger.info { "[NAV] playerToVideoDetail aid=${uiState.aid}" }
                navController.navigateToVideoDetailFromPlayer(uiState.aid)
            },
            onShowInteraction = {
                // 自定义键 / 控制栏按钮都是 toggle：已打开则关闭，未打开则打开
                if (showInteractionDialog) dismissInteraction() else openInteraction()
            },
            onShowComments = {
                playerViewModel.setCommentsVisible(true)
            },
            onMediaProfileSettingChange = { action -> playerViewModel.updateMediaProfile(action) },
            onAspectRatioChange = { ratio -> playerViewModel.updateVideoAspectRatio(ratio) },
            onPlaySpeedChange = { speed ->
                logger.info { "[PLAYBACK] speedChange aid=${uiState.aid}, speed=$speed" }
                playerViewModel.updatePlaySpeed(speed)
                // 弹幕倍速由 LaunchedEffect(uiState.playSpeed) 统一同步，此处无需直接调用
            },
            onDanmakuSettingChange = { action -> danmakuViewModel.updateDanmakuState(action) },
            onSubtitleChange = { subtitle -> subtitleViewModel.selectSubtitle(subtitle.id) },
            onSubtitleSettingChange = { action -> subtitleViewModel.updateSubtitleState(action) },
            onRelatedVideoClicked = { video: VideoCardData ->
                logger.info { "[CARD] relatedVideo aid=${video.avid}, cid=${video.cid ?: 0L}, epid=${video.epid}" }
                if (video.isPgc) {
                    navController.navigateFromVideoCard(video)
                } else {
                    playerViewModel.playNewVideo(
                        VideoListItem(
                            aid = video.avid,
                            cid = video.cid ?: 0,
                            title = video.title,
                            authorMid = video.upMid,
                            authorName = video.upName,
                        ),
                    )
                }
            },
            onToggleDanmaku = { danmakuViewModel.toggleDanmaku() },
            onRetryRelatedVideos = videoListViewModel::loadRelatedSeasons,
            onShowShortcutTip = { text -> playerViewModel.showShortcutTip(text) },
            screenMask = screenMask,
            isMaskEditing = isMaskEditing,
            onScreenMaskChange = { menuViewModel.updateScreenMask(it) },
            onEditScreenMask = { isMaskEditing = true },
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                // 视频画面
                val aspectRatio =
                    uiState.aspectRatio.ratio ?: run {
                        if (uiState.videoWidth > 0 && uiState.videoHeight > 0) {
                            uiState.videoWidth.toFloat() / uiState.videoHeight.toFloat()
                        } else {
                            16f / 9f
                        }
                    }

                if (videoPlayer != null) {
                    // 视频与遮挡共享实际显示区域；按可用宽高 fit，超宽视频也不会被拉伸。
                    Box(modifier = Modifier.aspectRatio(aspectRatio)) {
                        BvVideoPlayer(
                            modifier = Modifier.fillMaxSize(),
                            videoPlayer = videoPlayer,
                        )
                        ScreenMaskOverlay(config = screenMask, editing = isMaskEditing)
                    }
                }

                // 弹幕层
                if (danmakuPlayer != null) {
                    DanmakuPlayerCompose(
                        modifier =
                            danmakuModifier
                                .fillMaxSize()
                                .alpha(if (danmakuState.enabledTypes.isNotEmpty()) danmakuState.alpha else 0f)
                                .then(
                                    currentDanmakuMaskBitmap?.let { Modifier.bitmapMask(it, aspectRatio) }
                                        ?: Modifier,
                                ),
                        danmakuPlayer = danmakuPlayer,
                    )
                }
            }
        }
    }

    if (isMaskEditing) {
        ScreenMaskEditor(
            config = screenMask,
            onChange = { menuViewModel.updateScreenMask(it, persist = false) },
            onFinish = {
                menuViewModel.saveScreenMask()
                isMaskEditing = false
            },
        )
    }

    if (showInteractionDialog) {
        VideoInteractionDialog(
            actionState = sharedState?.takeIf { it.aid == uiState.aid },
            onLike = { playerViewModel.toggleVideoLike() },
            onCoin = { playerViewModel.sendVideoCoin() },
            onFavorite = { playerViewModel.toggleVideoFavorite() },
            onOneClickTriple = { playerViewModel.oneClickTripleAction() },
            onRetryActions = { playerViewModel.retryVideoActions() },
            onDismiss = { dismissInteraction() },
            onShortcutAction = { action ->
                if (action == PlayerCustomShortcutAction.OpenInteraction) {
                    dismissInteraction()
                    true
                } else {
                    false
                }
            },
        )
    }
}

/** 为右侧评论留出空间，同时等比调整视频画布、字幕、弹幕和控制器的布局尺寸。 */
@Composable
internal fun PlayerCommentsViewport(
    commentsVisible: Boolean,
    comments: @Composable (panelModifier: Modifier) -> Unit,
    content: @Composable (danmakuModifier: Modifier) -> Unit,
) {
    val progress by animateFloatAsState(
        targetValue = if (commentsVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "PlayerComments",
    )
    val scale = 1f - PLAYER_COMMENTS_WIDTH_FRACTION * progress
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.CenterStart) {
        // 原生弹幕引擎用物理像素排版，保留全屏画布再缩放，避免字号与轨道数量在开关时突变。
        val canvasSize = Constraints.fixed(constraints.maxWidth, constraints.maxHeight)
        val danmakuModifier =
            if (scale < 1f) {
                Modifier.layout { measurable, viewport ->
                    val canvas = measurable.measure(canvasSize)
                    layout(viewport.maxWidth, viewport.maxHeight) {
                        canvas.placeWithLayer(0, 0) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            scaleX = scale
                            scaleY = scale
                        }
                    }
                }
            } else {
                Modifier
            }
        // 真实缩小布局以同步调整 Media3 SurfaceView；控件按同一比例测量，避免窄屏重排。
        Box(Modifier.fillMaxSize(scale), propagateMinConstraints = true) {
            CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
                content(danmakuModifier)
            }
        }
        if (commentsVisible || progress > 0f) {
            val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
            comments(
                Modifier.graphicsLayer {
                    translationX = direction * size.width * (1f - progress)
                },
            )
        }
    }
}
