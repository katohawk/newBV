package dev.frost819.newbv.app.ui.screen.pgc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.tv.material3.MaterialTheme
import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.app.ui.component.rememberFocusSaver
import dev.frost819.newbv.app.viewmodel.pgc.PgcUiState
import dev.frost819.newbv.biliapi.entity.CarouselData
import dev.frost819.newbv.biliapi.entity.pgc.PgcType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 从影视内容区用真实方向键依次切换分类，并验证切换后仍可打开当前内容。 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class PgcBrowserTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun right_at_content_edge_cycles_all_categories_and_left_from_movie_returns_to_sidebar() {
        var opened: Long? = null
        var sidebar = false
        composeRule.setContent {
            var type by remember { mutableStateOf(PgcType.Movie) }
            val id = type.ordinal + 1
            val banner = CarouselData.CarouselItem(cover = "", title = type.name, seasonId = id)
            val banners = if (type == PgcType.Movie) listOf(banner, banner.copy(seasonId = 900)) else listOf(banner)
            MaterialTheme {
                PgcBrowser(
                    state = PgcUiState(type = type, carouselItems = banners),
                    onSwitchType = { type = it },
                    onRefresh = {},
                    onLoadMore = {},
                    onOpenSeason = { opened = it },
                    navFocusRequester = remember { FocusRequester() },
                    focusSaver = rememberFocusSaver(),
                    onFocusLeftNav = { sidebar = true },
                    isActive = true,
                    contentFocusRequestId = 1,
                    onContentFocusHandled = {},
                )
            }
        }
        composeRule.onNodeWithText("电影").assertIsSelected()
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        composeRule.onNodeWithText("电影").assertIsSelected()
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertThat(opened).isEqualTo(900L) }
        for (label in listOf("电视剧", "番剧", "纪录片", "综艺", "国创", "电影")) {
            composeRule.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
            composeRule.onNodeWithText(label).assertIsSelected()
        }
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionCenter) }
        composeRule.runOnIdle { assertThat(opened).isEqualTo((PgcType.Movie.ordinal + 1).toLong()) }
        composeRule.onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        composeRule.runOnIdle { assertThat(sidebar).isTrue() }
    }
}
