package dev.frost819.newbv.app.ui.component.videocard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.frost819.newbv.R
import dev.frost819.newbv.app.ui.component.buttons.QuickEntryButton
import dev.frost819.newbv.biliapi.http.util.toSmartDate
import dev.frost819.newbv.core.focus.touchClickable
import dev.frost819.newbv.core.interaction.InputMethod
import dev.frost819.newbv.core.interaction.currentInputMethod
import dev.frost819.newbv.data.quickentry.QuickEntry

/** 页面中普通视频卡片共用的投稿时间查询入口。 */
internal val LocalVideoPublishDate = staticCompositionLocalOf<(suspend (Long) -> Long?)?> { null }

/**
 * 卡片快捷操作面板中的单个操作项。
 *
 * @property contentDescription 无障碍描述。
 * @property onAction 点击后执行的操作。
 * @property icon 操作图标（Composable，由调用方决定 painter 或 vector）。
 */
private data class CardAction(
    val contentDescription: String,
    val onAction: () -> Unit,
    val icon: @Composable () -> Unit,
)

/**
 * 小型视频卡片。
 *
 * 展示视频封面、播放数/弹幕数/时长、标题、UP 主名、发布时间。
 * 支持长按显示快捷操作（稍后再看/详情/UP 页）。
 *
 * 长按行为（与原版 BV 一致）：
 * - 长按后 [showActions] 切为 true，封面替换为操作按钮行
 * - 自动将焦点移至第一个操作按钮
 * - D-Pad center 释放不会误触发按钮点击（[releaseLongPress] 守卫）
 * - 失焦或返回键自动关闭操作面板
 *
 * @param data 卡片数据。
 * @param onClick 点击卡片回调。
 * @param onAddWatchLater 稍后再看回调（null 时不显示按钮）。
 * @param onGoToDetailPage 详情页回调（null 时不显示按钮）。
 * @param onGoToUpPage UP 主页回调（null 时不显示按钮）。
 * @param onRemoveWatchLater 移除稍后再看回调（null 时不显示按钮）。
 * @param onPinToTop 置顶到最前回调（首页快捷收藏用，null 时不显示按钮）。
 * @param onRemoveEntry 取消首页收藏回调（null 时不显示按钮）。
 * @param openActionsOnLongPress 是否允许长按/长按 OK 打开操作面板；
 *   遥控器菜单键始终可以打开。快捷收藏卡片传 false，仅菜单键触发。
 */
@Composable
fun SmallVideoCard(
    modifier: Modifier = Modifier,
    data: VideoCardData,
    onClick: () -> Unit,
    onAddWatchLater: (() -> Unit)? = null,
    onGoToDetailPage: (() -> Unit)? = null,
    onGoToUpPage: (() -> Unit)? = null,
    onRemoveWatchLater: (() -> Unit)? = null,
    quickEntry: QuickEntry? = null,
    onPinToTop: (() -> Unit)? = null,
    onRemoveEntry: (() -> Unit)? = null,
    openActionsOnLongPress: Boolean = true,
) {
    var showActions by remember { mutableStateOf(false) }
    var releaseLongPress by remember { mutableStateOf(false) }
    val firstButtonRequester = remember { FocusRequester() }
    val isTouchMode = currentInputMethod() == InputMethod.Touch

    // 操作面板按钮列表：置顶优先（快捷收藏主操作），其余保持原有顺序。
    // 统一走列表渲染，首个按钮承担 D-Pad 长按释放的防误触守卫。
    val actions =
        remember(onPinToTop, onGoToUpPage, onRemoveWatchLater, onAddWatchLater, onRemoveEntry, onGoToDetailPage) {
            buildList {
                onPinToTop?.let {
                    add(
                        CardAction(
                            contentDescription = "置顶到最前",
                            onAction = it,
                        ) {
                            Icon(imageVector = Icons.Filled.VerticalAlignTop, contentDescription = null)
                        },
                    )
                }
                onGoToUpPage?.let {
                    add(
                        CardAction(
                            contentDescription = "UP主主页",
                            onAction = it,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.contact_page_24px),
                                contentDescription = null,
                            )
                        },
                    )
                }
                onRemoveWatchLater?.let {
                    add(
                        CardAction(
                            contentDescription = "移除稍后再看",
                            onAction = it,
                        ) {
                            Icon(painter = painterResource(id = R.drawable.remove_from_list), contentDescription = null)
                        },
                    )
                }
                onAddWatchLater?.let {
                    add(
                        CardAction(
                            contentDescription = "稍后再看",
                            onAction = it,
                        ) {
                            Icon(painter = painterResource(id = R.drawable.add_to_list), contentDescription = null)
                        },
                    )
                }
                onRemoveEntry?.let {
                    add(
                        CardAction(
                            contentDescription = "取消首页收藏",
                            onAction = it,
                        ) {
                            Icon(imageVector = Icons.Outlined.StarBorder, contentDescription = null)
                        },
                    )
                }
                onGoToDetailPage?.let {
                    add(
                        CardAction(
                            contentDescription = "详情",
                            onAction = it,
                        ) {
                            Icon(painter = painterResource(id = R.drawable.info_24px), contentDescription = null)
                        },
                    )
                }
            }
        }

    val hasAnyAction = actions.isNotEmpty()
    val allowLongPress = openActionsOnLongPress && hasAnyAction
    val onLongClickAction: (() -> Unit)? =
        if (allowLongPress) {
            { showActions = true }
        } else {
            null
        }

    BackHandler(enabled = showActions) {
        showActions = false
    }

    LaunchedEffect(showActions) {
        if (showActions && hasAnyAction) {
            withFrameNanos { }
            runCatching { firstButtonRequester.requestFocus() }
        } else if (!showActions) {
            releaseLongPress = false
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            onClick = { if (!showActions) onClick() },
            onLongClick = onLongClickAction,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.6f)
                    .touchClickable(
                        onClick = { if (!showActions) onClick() },
                        onLongClick = onLongClickAction,
                    ).onFocusChanged { focusState ->
                        if (!focusState.hasFocus) showActions = false
                    }.onKeyEvent { event ->
                        // 遥控器菜单键与长按等效：按下即弹出/收起快捷操作面板；
                        // 消费事件后不会再冒泡到 HomeContent 触发刷新
                        if (event.key == Key.Menu && hasAnyAction) {
                            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) {
                                showActions = !showActions
                                // 菜单键打开时无需长按防误触保护
                                releaseLongPress = showActions
                            }
                            true
                        } else {
                            false
                        }
                    },
            shape = CardDefaults.shape(MaterialTheme.shapes.large),
            border =
                CardDefaults.border(
                    focusedBorder =
                        Border(
                            border = androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.border),
                            shape = MaterialTheme.shapes.large,
                        ),
                ),
        ) {
            if (showActions) {
                Row(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEachIndexed { index, action ->
                        val isFirst = index == 0
                        val guardedClick = {
                            if (!isTouchMode && isFirst && !releaseLongPress) {
                                // D-Pad 长按 OK 打开面板后，第一次 OK 只解除守卫，不触发操作
                                releaseLongPress = true
                            } else {
                                action.onAction()
                            }
                        }
                        IconButton(
                            onClick = guardedClick,
                            modifier =
                                if (isFirst) {
                                    Modifier
                                        .focusRequester(firstButtonRequester)
                                        .touchClickable(onClick = guardedClick)
                                } else {
                                    Modifier.touchClickable(onClick = guardedClick)
                                },
                        ) {
                            action.icon()
                        }
                    }
                }
            } else {
                CardCover(
                    cover = data.cover,
                    play = data.playString,
                    danmaku = data.danmakuString,
                    time = data.timeString,
                    progress = data.progress,
                )
            }
        }

        val lookup = LocalVideoPublishDate.current
        val hasArchiveId = data.avid > 0 && data.canLookupPublishDate && !data.isPgc
        val pubTime =
            if (hasArchiveId && data.pubTime.isNullOrBlank() && lookup != null) {
                var publishedAt by remember(data.avid, lookup) { mutableStateOf<Long?>(null) }
                LaunchedEffect(data.avid, lookup) { publishedAt = lookup(data.avid) }
                publishedAt?.toSmartDate()
            } else {
                data.pubTime
            }
        CardInfo(
            modifier = Modifier.fillMaxWidth(),
            title = data.title,
            upName = data.upName,
            pubTime = pubTime,
        )

        quickEntry?.let { entry -> QuickEntryButton(entry) }
    }
}

private val COVER_BOTTOM_SCRIM =
    Brush.verticalGradient(
        colors =
            listOf(
                Color.Transparent,
                Color.Black.copy(alpha = 0.5f),
            ),
    )

/**
 * 为 B 站 CDN 封面原图追加轻量缩略图参数，降低 TV 盒子列表快速滑动时的带宽与解码 GC 压力。
 */
internal fun optimizeBiliCoverUrl(url: String): String {
    if (url.isBlank() || '@' in url || '?' in url) return url
    val lower = url.lowercase()
    if (!lower.contains("hdslb.com")) return url
    val hasImageExt =
        lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp")
    return if (hasImageExt) "$url@672w_378h_1c.webp" else url
}

/**
 * 卡片封面区域。
 *
 * 封面图片 + 底部渐变遮罩 + 播放数/弹幕数/时长统计。
 */
@Composable
private fun CardCover(
    modifier: Modifier = Modifier,
    cover: String,
    play: String,
    danmaku: String,
    time: String,
    progress: Float? = null,
) {
    val optimizedCover = remember(cover) { optimizeBiliCoverUrl(cover) }
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AsyncImage(
            modifier = Modifier.fillMaxSize(),
            model = optimizedCover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
        )

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(COVER_BOTTOM_SCRIM),
        )

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (play.isNotBlank()) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_play_count),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = play,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
            }
            if (danmaku.isNotBlank()) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_danmaku_count),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = danmaku,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = time,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                maxLines = 1,
            )
        }

        if (progress != null && progress > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.3f)),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(MaterialTheme.colorScheme.secondary),
                )
            }
        }
    }
}

/**
 * 卡片信息区域。
 *
 * 标题（2 行省略）+ UP 主名 + 发布时间。
 */
@Composable
private fun CardInfo(
    modifier: Modifier = Modifier,
    title: String,
    upName: String,
    pubTime: String?,
) {
    // 中文回退字体的 minLines 度量不同，固定两行含字体留白的高度以保证卡片对齐。
    val titleHeight = with(LocalDensity.current) { (MaterialTheme.typography.titleMedium.fontSize * 3.5f).toDp() }
    Column(
        modifier = modifier.padding(vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().height(titleHeight),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (upName.isNotBlank()) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_up),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                modifier = Modifier.weight(1f),
                text = upName,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = pubTime ?: "",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// region Previews

@Preview(showBackground = true)
@Composable
private fun SmallVideoCardPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        SmallVideoCard(
            modifier = Modifier.width(380.dp),
            data =
                VideoCardData(
                    avid = 1L,
                    cid = 10L,
                    title = "这是一个测试视频标题，可能会很长很长很长很长很长",
                    cover = "",
                    upName = "测试UP主名称",
                    upMid = 100L,
                    playString = "12.3万",
                    danmakuString = "9999",
                    timeString = "10:42",
                    pubTime = "7月29日",
                ),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CardCoverPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        Box(modifier = Modifier.width(380.dp)) {
            Box(modifier = Modifier.aspectRatio(1.6f)) {
                CardCover(
                    cover = "",
                    play = "12.3万",
                    danmaku = "9999",
                    time = "10:42",
                    progress = 0.6f,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CardInfoPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        Box(modifier = Modifier.width(380.dp)) {
            CardInfo(
                title = "这是一个测试视频标题，可能会很长很长很长很长很长",
                upName = "测试UP主名称",
                pubTime = "7月29日",
            )
        }
    }
}

// endregion
