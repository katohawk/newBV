package dev.frost819.newbv.app.ui.screen.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.kuaishou.akdanmaku.DanmakuConfig
import com.kuaishou.akdanmaku.data.DanmakuItemData
import com.kuaishou.akdanmaku.render.SimpleRenderer
import com.kuaishou.akdanmaku.ui.DanmakuPlayer
import dev.frost819.newbv.danmaku.component.DanmakuPlayerCompose
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 检查评论开合中间帧中真实弹幕字形与播放器的缩放比例。 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class PlayerCommentsViewportTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun opening_and_closing_comments_scales_rendered_danmaku_with_each_frame() {
        val visible = mutableStateOf(false)
        val player = composeRule.runOnUiThread { DanmakuPlayer(SimpleRenderer()) }
        var canvasWidth = 0
        try {
            composeRule.setContent {
                PlayerCommentsViewport(
                    commentsVisible = visible.value,
                    comments = { panelModifier ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                            val width = Modifier.fillMaxWidth(0.4f).fillMaxHeight()
                            Box(width.then(panelModifier).testTag("comments"))
                        }
                    },
                ) { danmakuModifier ->
                    Box(Modifier.fillMaxSize().testTag("player")) {
                        DanmakuPlayerCompose(
                            modifier = danmakuModifier.fillMaxSize().onSizeChanged { canvasWidth = it.width },
                            danmakuPlayer = player,
                        )
                        Box(Modifier.size(40.dp).testTag("control"))
                    }
                }
            }
            composeRule.runOnIdle {
                val fixed = DanmakuItemData(1, 100, "同步缩放", DanmakuItemData.DANMAKU_MODE_CENTER_TOP, 25, 0xff0000)
                player.updateData(listOf(fixed))
                player.start(DanmakuConfig())
                player.seekTo(500)
                player.pause()
            }
            composeRule.waitUntil(5_000) { renderedTextWidth() > 0 }
            val originalTextWidth = renderedTextWidth()

            fun bounds(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

            val full = bounds("player")
            val control = bounds("control")

            fun checkedScale(): Float {
                val viewport = bounds("player")
                val scale = viewport.width / full.width
                assertThat(viewport.left).isEqualTo(full.left)
                assertThat(viewport.center.y).isWithin(1f).of(full.center.y)
                assertThat(viewport.height).isWithin(1f).of(full.height * scale)
                assertThat(bounds("control").width).isWithin(1f).of(control.width * scale)
                if (scale < 1f) assertThat(bounds("comments").left).isWithin(1f).of(viewport.right)
                assertThat(canvasWidth.toFloat()).isEqualTo(full.width)
                assertThat(renderedTextWidth().toFloat()).isWithin(2f).of(originalTextWidth * scale)
                return scale
            }

            composeRule.mainClock.autoAdvance = false
            composeRule.runOnIdle { visible.value = true }
            composeRule.mainClock.advanceTimeBy(128)
            val opening = checkedScale()
            assertThat(opening).isGreaterThan(0.6f)
            assertThat(opening).isLessThan(1f)
            composeRule.mainClock.advanceTimeBy(320)
            assertThat(checkedScale()).isWithin(0.001f).of(0.6f)

            composeRule.runOnIdle { visible.value = false }
            composeRule.mainClock.advanceTimeBy(128)
            composeRule.onNodeWithTag("comments").assertExists()
            val closing = checkedScale()
            assertThat(closing).isGreaterThan(0.6f)
            assertThat(closing).isLessThan(1f)
            composeRule.mainClock.advanceTimeBy(320)
            assertThat(checkedScale()).isEqualTo(1f)
            composeRule.onNodeWithTag("comments").assertDoesNotExist()
        } finally {
            composeRule.runOnUiThread { player.release() }
        }
    }

    /** 从播放器截图读取顶部固定红色弹幕的实际像素宽度。 */
    private fun renderedTextWidth(): Int {
        val bitmap = composeRule.onNodeWithTag("player").captureToImage().asAndroidBitmap()
        val width = bitmap.width
        val pixels = IntArray(width * minOf(bitmap.height, 140))
        bitmap.getPixels(pixels, 0, width, 0, 0, width, pixels.size / width)
        var left = width
        var right = -1
        pixels.forEachIndexed { index, pixel ->
            if (android.graphics.Color.red(pixel) > 140 && android.graphics.Color.green(pixel) < 64) {
                left = minOf(left, index % width)
                right = maxOf(right, index % width)
            }
        }
        return (right - left + 1).coerceAtLeast(0)
    }
}
