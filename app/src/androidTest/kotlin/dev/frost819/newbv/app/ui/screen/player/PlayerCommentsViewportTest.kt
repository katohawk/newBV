package dev.frost819.newbv.app.ui.screen.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 验证开关评论时播放器与固定尺寸控件同步等比缩放并正确还原。 */
@RunWith(AndroidJUnit4::class)
class PlayerCommentsViewportTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun open_and_close_comments_resizes_the_entire_player() {
        val visible = mutableStateOf(false)
        var canvasWidth = 0
        composeRule.setContent {
            PlayerCommentsViewport(visible.value) { danmakuModifier ->
                Box(Modifier.fillMaxSize().testTag("player")) {
                    Box(danmakuModifier.fillMaxSize().onSizeChanged { canvasWidth = it.width }.testTag("danmaku"))
                    Box(Modifier.size(40.dp).testTag("control"))
                }
            }
        }

        fun bounds(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

        val full = bounds("player")
        val control = bounds("control")
        composeRule.runOnIdle { visible.value = true }

        val small = bounds("player")
        assertThat(small.left).isEqualTo(full.left)
        assertThat(small.center.y).isWithin(1f).of(full.center.y)
        assertThat(small.width).isWithin(1f).of(full.width * 0.6f)
        assertThat(small.height).isWithin(1f).of(full.height * 0.6f)
        assertThat(canvasWidth.toFloat()).isEqualTo(full.width)
        assertThat(bounds("danmaku").right).isWithin(1f).of(small.right)
        assertThat(bounds("control").width).isWithin(1f).of(control.width * 0.6f)

        composeRule.runOnIdle { visible.value = false }
        assertThat(bounds("player")).isEqualTo(full)
        assertThat(bounds("control")).isEqualTo(control)
    }
}
