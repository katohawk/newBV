package dev.frost819.newbv.app.ui.component.player

import android.view.ViewConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.app.ui.component.videocard.VideoCardData
import dev.frost819.newbv.app.ui.state.player.PlayerState
import dev.frost819.newbv.app.ui.state.player.PlayerUiState
import dev.frost819.newbv.app.ui.state.player.SeekerState
import dev.frost819.newbv.app.util.VideoShotImageCache
import dev.frost819.newbv.biliapi.entity.video.Dimension
import dev.frost819.newbv.biliapi.entity.video.VideoPage
import dev.frost819.newbv.data.datastore.ScreenMaskConfig
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 验证真实播放器控制器的方向上键和菜单键入口、焦点恢复和推荐切播边界。 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class RelatedVideosNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = mutableStateOf(PlayerUiState())
    private val selected = mutableListOf<Long>()
    private val selectedSeasons = mutableListOf<Int?>()
    private val selectedParts = mutableListOf<Long>()
    private var playbackChanges = 0
    private var seeks = 0
    private var lastSeekPosition = 0L
    private var exits = 0

    private fun videos(count: Int = 20) =
        List(count) { index ->
            VideoCardData(
                avid = index + 1L,
                cid = index + 101L,
                title = "推荐视频${index + 1}",
                cover = "",
                upName = "测试UP",
                timeString = "05:00",
            )
        }

    private fun content(
        pgc: Boolean = false,
        items: List<VideoCardData> = videos(),
    ) {
        state.value = PlayerUiState(aid = 100, playerState = PlayerState.Playing, relatedVideos = items)
        val seeker = mutableStateOf(SeekerState(totalDuration = 600_000L, currentTime = 120_000L))
        val cache = VideoShotImageCache()
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                VideoPlayerController(
                    modifier = Modifier.testTag("player_root"),
                    isPgc = pgc,
                    isLooping = false,
                    videoShotCache = cache,
                    uiState = state.value,
                    seekerState = seeker,
                    onPlay = { playbackChanges++ },
                    onPause = { playbackChanges++ },
                    onExit = { exits++ },
                    onGoTime = { position ->
                        seeks++
                        lastSeekPosition = position
                    },
                    onBackToStart = {},
                    onCancelSkipToNextEp = {},
                    onPlayNewVideo = {
                        selectedParts += it.cid
                        state.value = state.value.copy(cid = it.cid)
                    },
                    onPlayPrevious = {},
                    onPlayNext = {},
                    onToggleLoop = {},
                    onToggleSubtitle = {},
                    onGoToUpPage = {},
                    onGoToVideoDetail = {},
                    onShowInteraction = {},
                    onShowComments = { state.value = state.value.copy(commentsVisible = true) },
                    onMediaProfileSettingChange = {},
                    onAspectRatioChange = {},
                    onPlaySpeedChange = {},
                    onDanmakuSettingChange = {},
                    onSubtitleChange = {},
                    onSubtitleSettingChange = {},
                    onRelatedVideoClicked = {
                        selected += it.avid
                        selectedSeasons += it.seasonId
                    },
                    onRetryRelatedVideos = {
                        state.value = state.value.copy(relatedLoading = true, relatedError = false)
                    },
                    onToggleDanmaku = {},
                    onShowShortcutTip = {},
                    screenMask = ScreenMaskConfig(),
                    isMaskEditing = false,
                    onScreenMaskChange = {},
                    onEditScreenMask = {},
                ) {
                    Box(Modifier.fillMaxSize().background(Color.DarkGray))
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun press(key: Key) {
        // Dialog 与 Activity 各自保存焦点；按键必须发给当前可见的窗口。
        val panelVisible = composeRule.onAllNodesWithTag("related_videos").fetchSemanticsNodes().isNotEmpty()
        val target =
            if (panelVisible) {
                isFocused() and hasAnyAncestor(hasTestTag("related_videos"))
            } else {
                isFocused()
            }
        composeRule.onNode(target).performKeyInput { pressKey(key) }
        composeRule.waitForIdle()
    }

    private fun openButtons() {
        // 下键呼出底栏时直接落焦首个评论按钮。
        press(Key.DirectionDown)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("评论").assertIsFocused()
    }

    private fun focusedCard(aid: Long) =
        composeRule.onNode(
            isFocused() and hasAnyAncestor(hasTestTag("related_${aid}_0")),
        )

    @Test
    fun held_right_accelerates_preview_and_seeks_once_on_release() {
        content()
        composeRule.mainClock.autoAdvance = false
        val root = composeRule.onNodeWithTag("player_root")

        root.performKeyInput { keyDown(Key.DirectionRight) }
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 1_550L)
        composeRule.onNodeWithText("05:30 / 10:00").assertIsDisplayed()
        composeRule.runOnIdle { assertThat(seeks).isEqualTo(0) }
        root.performKeyInput { keyUp(Key.DirectionRight) }
        composeRule.mainClock.advanceTimeBy(2_000)

        composeRule.runOnIdle {
            assertThat(seeks).isEqualTo(1)
            assertThat(lastSeekPosition).isEqualTo(330_000L)
        }
    }

    @Test
    fun held_rewind_from_focused_progress_stops_at_start() {
        content()
        press(Key.DirectionDown)
        // 底栏默认落焦按钮行，按上键切到进度条再长按快退
        press(Key.DirectionUp)
        composeRule.mainClock.autoAdvance = false
        val root = composeRule.onNodeWithTag("player_root")

        root.performKeyInput { keyDown(Key.MediaRewind) }
        composeRule.mainClock.advanceTimeBy(6_000)
        composeRule.runOnIdle { assertThat(seeks).isEqualTo(0) }
        root.performKeyInput { keyUp(Key.MediaRewind) }
        composeRule.mainClock.advanceTimeBy(1_500)

        composeRule.runOnIdle {
            assertThat(seeks).isEqualTo(1)
            assertThat(lastSeekPosition).isEqualTo(0L)
        }
    }

    @Test
    fun changing_part_during_hold_discards_old_target() {
        content()
        composeRule.mainClock.autoAdvance = false
        val root = composeRule.onNodeWithTag("player_root")
        root.performKeyInput { keyDown(Key.DirectionRight) }
        composeRule.mainClock.advanceTimeBy(ViewConfiguration.getLongPressTimeout() + 300L)

        composeRule.runOnIdle { state.value = state.value.copy(cid = 202) }
        composeRule.mainClock.advanceTimeByFrame()
        root.performKeyInput { keyUp(Key.DirectionRight) }
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.runOnIdle { assertThat(seeks).isEqualTo(0) }
    }

    @Test
    fun repeated_right_presses_commit_latest_seek_without_waiting_for_idle() {
        content()
        composeRule.mainClock.autoAdvance = false

        press(Key.DirectionRight)
        composeRule.mainClock.advanceTimeBy(300)
        press(Key.DirectionRight)
        composeRule.mainClock.advanceTimeBy(300)
        press(Key.DirectionRight)
        composeRule.runOnIdle { assertThat(seeks).isEqualTo(0) }

        composeRule.mainClock.advanceTimeBy(450)
        composeRule.runOnIdle {
            assertThat(seeks).isEqualTo(1)
            assertThat(lastSeekPosition).isEqualTo(150_000L)
        }
    }

    @Test
    fun first_confirm_toggles_playback_once() {
        content()

        press(Key.DirectionCenter)

        composeRule.runOnIdle { assertThat(playbackChanges).isEqualTo(1) }
    }

    @Test
    fun up_key_opens_panel_and_wraps_without_seeking_then_confirm_plays_once() {
        content()
        press(Key.DirectionUp)
        focusedCard(1).assertIsFocused()
        press(Key.DirectionLeft)
        focusedCard(20).assertIsFocused()
        press(Key.DirectionRight)
        focusedCard(1).assertIsFocused()
        // 推荐栏不使用控制栏的五秒自动隐藏计时器。
        composeRule.mainClock.advanceTimeBy(6_000L)
        composeRule.onNodeWithTag("related_videos").assertIsDisplayed()
        composeRule.runOnIdle {
            assertThat(selected).isEmpty()
            assertThat(seeks).isEqualTo(0)
            assertThat(playbackChanges).isEqualTo(0)
        }
        press(Key.DirectionCenter)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.runOnIdle { assertThat(selected).containsExactly(1L) }
    }

    @Test
    fun up_closes_panel_without_showing_controls_and_reopening_restores_card() {
        content()
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        focusedCard(2).assertIsFocused()
        press(Key.DirectionUp)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("播放/暂停").assertDoesNotExist()
        composeRule.onNodeWithTag("player_root").assertIsFocused()
        press(Key.DirectionUp)
        focusedCard(2).assertIsFocused()
        press(Key.Back)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.runOnIdle {
            assertThat(exits).isEqualTo(0)
            assertThat(playbackChanges).isEqualTo(0)
        }
    }

    @Test
    fun empty_list_can_return_and_late_data_receives_focus() {
        content(items = emptyList())
        press(Key.DirectionUp)
        composeRule.onNodeWithText("暂无相关推荐").assertIsDisplayed()
        composeRule.onNodeWithText("返回").assertIsFocused()
        press(Key.DirectionUp)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("播放/暂停").assertDoesNotExist()
        press(Key.DirectionUp)
        composeRule.runOnIdle { state.value = state.value.copy(relatedVideos = videos(1)) }
        focusedCard(1).assertIsFocused()
        press(Key.DirectionLeft)
        press(Key.DirectionRight)
        focusedCard(1).assertIsFocused()
        composeRule.runOnIdle { assertThat(selected).isEmpty() }
    }

    @Test
    fun changing_current_video_closes_panel_and_resets_selection() {
        content()
        press(Key.DirectionUp)
        press(Key.DirectionRight)
        focusedCard(2).assertIsFocused()
        composeRule.runOnIdle { state.value = state.value.copy(aid = 200) }
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        press(Key.DirectionUp)
        focusedCard(1).assertIsFocused()
        press(Key.DirectionCenter)
        composeRule.runOnIdle { assertThat(selected).containsExactly(1L) }
    }

    @Test
    fun existing_related_button_opens_same_panel_and_media_key_still_works() {
        content()
        press(Key.DirectionDown)
        composeRule.onNodeWithContentDescription("相关视频").performClick()
        focusedCard(1).assertIsFocused()
        press(Key.MediaPlayPause)
        composeRule.runOnIdle { assertThat(playbackChanges).isEqualTo(1) }
        composeRule.onNodeWithTag("related_videos").assertIsDisplayed()
    }

    @Test
    fun pgc_up_opens_distinct_season_cards_and_selection_keeps_season_id() {
        val seasons = videos(2).mapIndexed { index, card -> card.copy(avid = 0, cid = null, seasonId = index + 100) }
        content(pgc = true, items = seasons)
        press(Key.DirectionUp)
        composeRule.onNode(isFocused() and hasAnyAncestor(hasTestTag("related_season_100"))).assertIsFocused()
        press(Key.DirectionRight)
        composeRule.onNode(isFocused() and hasAnyAncestor(hasTestTag("related_season_101"))).assertIsFocused()
        press(Key.DirectionCenter)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.runOnIdle {
            assertThat(selectedSeasons).containsExactly(101)
            assertThat(playbackChanges).isEqualTo(0)
        }
    }

    @Test
    fun pgc_recommendation_error_can_retry_without_interrupting_video() {
        content(pgc = true, items = emptyList())
        composeRule.runOnIdle { state.value = state.value.copy(relatedError = true) }
        press(Key.DirectionUp)
        composeRule.onNodeWithText("相关推荐加载失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("加载中…").assertIsDisplayed()
        composeRule.runOnIdle {
            assertThat(playbackChanges).isEqualTo(0)
            state.value = state.value.copy(relatedVideos = videos(1), relatedLoading = false)
        }
        focusedCard(1).assertIsFocused()
        press(Key.Back)
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
    }

    @Test
    fun menu_and_function_keys_toggle_settings_menu_without_playing() {
        content()

        for (key in listOf(Key.Menu, Key(763))) {
            press(key)
            composeRule.onNodeWithText("画质").assertIsDisplayed()
            composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
            press(key)
            composeRule.onNodeWithText("画质").assertDoesNotExist()
            composeRule.onNodeWithContentDescription("播放/暂停").assertDoesNotExist()
            composeRule.onNodeWithTag("player_root").assertIsFocused()
        }
        composeRule.runOnIdle {
            assertThat(playbackChanges).isEqualTo(0)
            assertThat(exits).isEqualTo(0)
        }
    }

    @Test
    fun up_on_multi_part_video_opens_episode_list_and_right_dismisses() {
        content()
        val pages =
            listOf(
                VideoPage(101, 1, "第一段", 60, Dimension(1920, 1080)),
                VideoPage(102, 2, "第二段", 60, Dimension(1920, 1080)),
            )
        composeRule.runOnIdle {
            state.value =
                state.value.copy(
                    cid = 101,
                    videoList = listOf(VideoListItem(100, 101, title = "多 P 投稿", ugcPages = pages)),
                )
        }

        press(Key.DirectionUp)
        composeRule.onNodeWithText("第一段").assertIsFocused()
        press(Key.DirectionDown)
        composeRule.onNodeWithText("第二段").assertIsFocused()
        composeRule.runOnIdle { assertThat(selectedParts).isEmpty() }
        press(Key.DirectionCenter)
        press(Key.DirectionRight)
        composeRule.onNodeWithText("第二段").assertDoesNotExist()
        composeRule.onNodeWithTag("player_root").assertIsFocused()
        composeRule.runOnIdle {
            assertThat(selectedParts).containsExactly(102L)
            assertThat(exits).isEqualTo(0)
        }
    }

    @Test
    fun opening_comments_hides_controls_immediately_and_back_keeps_them_hidden() {
        content()
        openButtons()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("评论").performClick()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithContentDescription("播放/暂停").assertDoesNotExist()
        composeRule.onNodeWithText("02:00 / 10:00").assertDoesNotExist()

        composeRule.runOnIdle { state.value = state.value.copy(commentsVisible = false) }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNodeWithContentDescription("评论").assertDoesNotExist()
        composeRule.mainClock.autoAdvance = true
        openButtons()
    }

    @Test
    fun up_from_buttons_moves_to_progress_then_hides_controls() {
        content()
        openButtons()
        press(Key.DirectionUp)
        composeRule.onNodeWithContentDescription("弹幕开关").assertIsDisplayed()
        press(Key.DirectionUp)
        composeRule.onNodeWithContentDescription("弹幕开关").assertDoesNotExist()
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
        composeRule.onNodeWithTag("player_root").assertIsFocused()
    }

    @Test
    fun down_from_buttons_opens_related_videos_and_settings_button_still_works() {
        content()
        openButtons()
        press(Key.DirectionDown)
        focusedCard(1).assertIsFocused()
        press(Key.Back)
        openButtons()
        composeRule.onNodeWithContentDescription("打开设置").performClick()
        composeRule.onNodeWithText("画质").assertIsDisplayed()
        composeRule.onNodeWithTag("related_videos").assertDoesNotExist()
    }
}
