package dev.frost819.newbv.app.ui.component.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.frost819.newbv.BuildConfig
import dev.frost819.newbv.bilisubtitle.entity.SubtitleItem
import dev.frost819.newbv.core.theme.BVTheme

/**
 * 底部字幕显示组件。
 *
 * 根据当前播放位置查找匹配的字幕条目并显示在屏幕底部居中位置。
 * 通过 [currentTimeProvider] 延迟读取时间戳并配合游标+二分查找，
 * 避免每 100ms 重启协程或引起外层容器重组。
 *
 * 当无匹配字幕时：
 * - Debug 构建显示 "【DEBUG】无内容"
 * - Release 构建不显示任何内容
 */
@Composable
fun BottomSubtitle(
    modifier: Modifier = Modifier,
    subtitleData: List<SubtitleItem>,
    currentTimeProvider: () -> Long,
    fontSize: TextUnit,
    opacity: Float,
    padding: Dp,
) {
    val finder = remember(subtitleData) { SubtitleLookup(subtitleData) }
    val currentText by remember(finder) {
        derivedStateOf {
            finder.find(currentTimeProvider())?.content
                ?: if (BuildConfig.DEBUG) "【DEBUG】无内容" else ""
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (currentText.isNotEmpty()) {
            Text(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = padding)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color.Black.copy(alpha = opacity))
                        .padding(vertical = 4.dp, horizontal = 12.dp),
                text = currentText,
                fontSize = fontSize,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 兼容直接传入静态时间戳的重载（用于预览与测试）。 */
@Composable
fun BottomSubtitle(
    modifier: Modifier = Modifier,
    subtitleData: List<SubtitleItem>,
    currentTime: Long,
    fontSize: TextUnit,
    opacity: Float,
    padding: Dp,
) {
    BottomSubtitle(
        modifier = modifier,
        subtitleData = subtitleData,
        currentTimeProvider = { currentTime },
        fontSize = fontSize,
        opacity = opacity,
        padding = padding,
    )
}

/**
 * 字幕快速定位器：顺序播放 O(1) 命中当前或下一条，拖拽跳转 O(log N) 二分定位。
 */
internal class SubtitleLookup(
    private val items: List<SubtitleItem>,
) {
    private var lastIndex = 0

    fun find(timeMs: Long): SubtitleItem? {
        if (items.isEmpty()) return null
        val cur = lastIndex.coerceIn(0, items.lastIndex)
        if (items[cur].isShowing(timeMs)) return items[cur]
        // 顺序播放大概率紧邻下一条
        if (cur + 1 < items.size && items[cur + 1].isShowing(timeMs)) {
            lastIndex = cur + 1
            return items[lastIndex]
        }
        // 二分查找最后一个 from <= timeMs 的条目，再向邻近校验（兼容轻微重叠）
        var low = 0
        var high = items.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (items[mid].from.totalMills <= timeMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate >= 0) {
            if (items[candidate].isShowing(timeMs)) {
                lastIndex = candidate
                return items[candidate]
            }
            // 处理极少数乱序或前一条跨度更长的重叠字幕
            var back = candidate - 1
            while (back >= 0 && candidate - back <= 4) {
                if (items[back].isShowing(timeMs)) {
                    lastIndex = back
                    return items[back]
                }
                back--
            }
        }
        return null
    }
}

// region Previews

@Preview(showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun BottomSubtitlePreview() {
    val sampleSubtitle =
        listOf(
            SubtitleItem(
                from =
                    dev.frost819.newbv.bilisubtitle.entity.Timestamp(
                        hours = 0,
                        minutes = 0,
                        seconds = 0,
                        milliSeconds = 0,
                    ),
                to =
                    dev.frost819.newbv.bilisubtitle.entity.Timestamp(
                        hours = 0,
                        minutes = 0,
                        seconds = 10,
                        milliSeconds = 0,
                    ),
                content = "这是一条示例字幕",
            ),
        )

    BVTheme {
        BottomSubtitle(
            subtitleData = sampleSubtitle,
            currentTime = 5000L,
            fontSize = 24.sp,
            opacity = 0.4f,
            padding = 12.dp,
        )
    }
}

// endregion
