package dev.frost819.newbv.app.ui.screen.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import dev.frost819.newbv.app.ui.component.FocusSaver
import dev.frost819.newbv.app.ui.component.ListFooterTip
import dev.frost819.newbv.app.ui.component.TvLazyVerticalGrid
import dev.frost819.newbv.app.ui.component.buttons.QuickEntryCard
import dev.frost819.newbv.app.ui.component.focusSaverItem
import dev.frost819.newbv.app.ui.component.videocard.SmallVideoCard
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.navigation.PgcFeatureRoute
import dev.frost819.newbv.app.ui.navigation.UserSpaceRoute
import dev.frost819.newbv.app.ui.navigation.VideoPlayerRoute
import dev.frost819.newbv.app.ui.navigation.navigateFromVideoCard
import dev.frost819.newbv.app.util.formatHourMinSec
import dev.frost819.newbv.app.util.toWanString
import dev.frost819.newbv.app.viewmodel.common.CollectWatchLaterEffects
import dev.frost819.newbv.app.viewmodel.common.WatchLaterViewModel
import dev.frost819.newbv.app.viewmodel.home.HomeUiState
import dev.frost819.newbv.app.viewmodel.home.HomeViewModel
import dev.frost819.newbv.app.viewmodel.quickentry.QuickEntryUiEffect
import dev.frost819.newbv.app.viewmodel.quickentry.QuickEntryViewModel
import dev.frost819.newbv.data.quickentry.QuickFeedItem
import dev.frost819.newbv.data.quickentry.mergeQuickEntries
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

/** 同一推荐保持原始下标，避免收藏插入或置顶改变卡片身份；重复视频仍有独立 key。 */
internal fun recommendItemKey(
    item: QuickFeedItem,
    state: HomeUiState,
): String =
    item.favorite?.let { "rcmd_favorite_${it.key}" }
        ?: "rcmd_video_${state.recommendItems[item.recommendationIndex].aid}_${item.recommendationIndex}"

/** 冷启动默认聚焦合并后的第一张卡片，收藏优先。 */
internal fun firstRecommendItemKey(state: HomeUiState): String? =
    state.quickEntries.firstOrNull { it.isValid }?.let { "rcmd_favorite_${it.key}" }
        ?: state.recommendItems.firstOrNull()?.let { "rcmd_video_${it.aid}_0" }

/** 按合并流的实际末尾预取；错误和末页不会因滚动自动重试。 */
internal fun shouldLoadRecommendPage(
    lastVisibleIndex: Int?,
    feedSize: Int,
    state: HomeUiState,
): Boolean =
    lastVisibleIndex != null &&
        state.recommendItems.isNotEmpty() &&
        state.recommendHasMore &&
        !state.recommendLoading &&
        !state.recommendError &&
        lastVisibleIndex >= feedSize - 20

/** 返回收藏操作完成后的目标位置；null 表示仓库尚未确认，-1 表示列表为空。 */
internal fun favoriteFocusTargetIndex(
    keys: List<String>,
    key: String,
    oldIndex: Int,
    removed: Boolean,
): Int? =
    if (removed) {
        if (key in keys) null else oldIndex.coerceAtMost(keys.lastIndex)
    } else {
        if (keys.firstOrNull() == key) 0 else null
    }

private data class FavoriteFocusChange(
    val key: String,
    val index: Int,
    val removed: Boolean,
)

/**
 * 推荐视频列表页。
 *
 * 4 列网格 + 无限滚动，距离底部 20 条时触发加载更多。
 * 支持从详情页返回后恢复焦点到之前点击的卡片。
 *
 * @param onTabBoundary 视频行左右边界的 Tab 切换回调；null 保留默认导航。
 * @param onFocusTopNav 删除最后一张卡片后将焦点退回顶部导航。
 * @param scrollToTopSignal 递增时将列表滚回顶部第一项。
 */
@Composable
fun RecommendScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    navController: NavController,
    focusSaver: FocusSaver,
    onTabBoundary: ((Int) -> Unit)? = null,
    onFocusTopNav: () -> Unit = {},
    scrollToTopSignal: Int = 0,
) {
    val state by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState()
    val watchLaterViewModel: WatchLaterViewModel = hiltViewModel()

    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal > 0) {
            gridState.scrollToItem(0)
        }
    }

    CollectWatchLaterEffects(watchLaterViewModel)

    // 收藏直连播放：全局单点收集 QuickEntryViewModel 事件再导航。
    // 不能放进 QuickEntryCard——每张卡片各自 collect 同一共享 VM 的流，
    // 一次点击会被 N 张卡片重复消费，导致导航栈堆叠 N 层播放器。
    val quickEntryViewModel: QuickEntryViewModel = hiltViewModel()
    CollectQuickEntryEffects(quickEntryViewModel.uiEffect, navController)

    // 收藏插入第一批推荐之前，与第一批内容去重；后续分页不受影响
    val feed =
        remember(state.recommendItems, state.quickEntries, state.recommendFirstBatchSize) {
            mergeQuickEntries(
                favorites = state.quickEntries,
                recommendationKeys = state.recommendItems.map { "video:${it.aid}" },
                firstBatchSize = state.recommendFirstBatchSize,
            )
        }

    val feedKeys = remember(feed, state.recommendItems) { feed.map { recommendItemKey(it, state) } }
    val latestFeed by rememberUpdatedState(feed)
    var pendingFocus by remember { mutableStateOf<FavoriteFocusChange?>(null) }

    LaunchedEffect(gridState) {
        snapshotFlow {
            shouldLoadRecommendPage(
                lastVisibleIndex =
                    gridState.layoutInfo.visibleItemsInfo
                        .lastOrNull()
                        ?.index,
                feedSize = latestFeed.size,
                state = state,
            )
        }.distinctUntilChanged().filter { it }.collect { viewModel.loadRecommend() }
    }

    // 等仓库确认重排/删除后才请求焦点；离屏目标先滚动使 Lazy item 挂载。
    LaunchedEffect(feedKeys, pendingFocus) {
        val change = pendingFocus ?: return@LaunchedEffect
        val targetIndex =
            favoriteFocusTargetIndex(feedKeys, change.key, change.index, change.removed)
                ?: return@LaunchedEffect
        val key = feedKeys.getOrNull(targetIndex)
        if (key == null) {
            focusSaver.clearFocusedKey()
            onFocusTopNav()
        } else {
            gridState.scrollToItem(targetIndex)
            withFrameNanos { }
            focusSaver.saveFocusedKey(key)
            runCatching { focusSaver.focusRequesterFor(key).requestFocus() }
        }
        pendingFocus = null
    }

    TvLazyVerticalGrid(
        onHorizontalBoundary = onTabBoundary,
        modifier = modifier,
        state = gridState,
        columns = GridCells.Fixed(4),
        contentPadding = PaddingValues(24.dp),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = feed,
            key = { index, _ -> feedKeys[index] },
            contentType = { _, feedItem -> if (feedItem.favorite != null) "quick_entry" else "recommend_video" },
        ) { index, feedItem ->
            val favorite = feedItem.favorite
            if (favorite != null) {
                QuickEntryCard(
                    entry = favorite,
                    navController = navController,
                    modifier = Modifier.focusSaverItem(focusSaver, feedKeys[index]),
                    viewModel = quickEntryViewModel,
                    onPinRequested = { pendingFocus = FavoriteFocusChange(feedKeys[index], 0, removed = false) },
                    onRemoveRequested = { pendingFocus = FavoriteFocusChange(feedKeys[index], index, removed = true) },
                )
            } else {
                val item = state.recommendItems[feedItem.recommendationIndex]
                val cardData =
                    remember(item) {
                        VideoCardData(
                            avid = item.aid,
                            bvid = item.bvid,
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
                    modifier = Modifier.focusSaverItem(focusSaver, feedKeys[index]),
                    data = cardData,
                    onClick = {
                        navController.navigateFromVideoCard(cardData)
                    },
                    onGoToDetailPage = {
                        navController.navigateFromVideoCard(cardData, forceDetail = true)
                    },
                    onGoToUpPage =
                        item.authorMid?.let { mid ->
                            { navController.navigate(UserSpaceRoute(mid = mid, name = item.author)) }
                        },
                    onAddWatchLater = { watchLaterViewModel.addToView(aid = item.aid) },
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            ListFooterTip(
                isLoading = state.recommendLoading,
                isError = state.recommendError,
                hasMore = state.recommendHasMore,
                itemsIsEmpty = state.recommendItems.isEmpty(),
                onRetry = { viewModel.loadRecommend() },
            )
        }
    }
}

/** 首页统一收集收藏导航事件，避免每张卡片重复消费同一事件。 */
@Composable
internal fun CollectQuickEntryEffects(
    effects: kotlinx.coroutines.flow.SharedFlow<QuickEntryUiEffect>,
    navController: NavController,
) {
    LaunchedEffect(effects, navController) {
        effects.collect { effect ->
            when (effect) {
                is QuickEntryUiEffect.PlayEpisode ->
                    navController.navigate(
                        VideoPlayerRoute(
                            aid = effect.aid,
                            cid = effect.cid,
                            epid = effect.epid?.toLong(),
                            seasonId = effect.seasonId,
                            subType = effect.subType,
                            startPosition = effect.startPosition,
                            title = effect.title,
                            cover = effect.cover,
                        ),
                    ) {
                        // 弹出已有播放器保证单例，双击/重复点击也不会堆叠
                        popUpTo<VideoPlayerRoute> { inclusive = true }
                        launchSingleTop = true
                    }
                is QuickEntryUiEffect.NavigateToSeasonDetail ->
                    navController.navigate(PgcFeatureRoute(seasonId = effect.seasonId))
            }
        }
    }
}
