package dev.frost819.newbv.app.ui.screen.main

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** 验证主页面返回键分层回退与侧栏直达内容区的候选落焦策略。 */
class MainNavigationPolicyTest {
    @Test
    fun contentWithTopNav_back_focusesTopNavAndScrollsTop() {
        assertThat(
            resolveMainBackAction(
                focusZone = MainFocusZone.Content,
                hasTopNav = true,
            ),
        ).isEqualTo(MainBackAction.FocusTopNavAndScrollTop)
    }

    @Test
    fun contentWithoutTopNav_back_focusesLeftDrawer() {
        assertThat(
            resolveMainBackAction(
                focusZone = MainFocusZone.Content,
                hasTopNav = false,
            ),
        ).isEqualTo(MainBackAction.FocusLeftDrawer)
    }

    @Test
    fun topNav_back_focusesLeftDrawer() {
        assertThat(
            resolveMainBackAction(
                focusZone = MainFocusZone.TopNav,
                hasTopNav = true,
            ),
        ).isEqualTo(MainBackAction.FocusLeftDrawer)
    }

    @Test
    fun leftDrawer_back_triggersExitPrompt() {
        assertThat(
            resolveMainBackAction(
                focusZone = MainFocusZone.LeftDrawer,
                hasTopNav = true,
            ),
        ).isEqualTo(MainBackAction.ExitPrompt)
    }

    @Test
    fun contentEntryFocusKeys_prefersMatchingSavedKeyBeforeFirstItem() {
        assertThat(
            buildContentEntryFocusKeys(
                savedKey = "rcmd_video_123_4",
                expectedPrefix = "rcmd_",
                firstItemKey = "rcmd_video_100_0",
            ),
        ).containsExactly("rcmd_video_123_4", "rcmd_video_100_0").inOrder()
    }

    @Test
    fun contentEntryFocusKeys_ignoresSavedKeyFromOtherTabOrSidebar() {
        assertThat(
            buildContentEntryFocusKeys(
                savedKey = "user",
                expectedPrefix = "popular_",
                firstItemKey = "popular_0",
            ),
        ).containsExactly("popular_0")
    }

    @Test
    fun contentEntryFocusKeys_deduplicatesWhenSavedKeyEqualsFirstItem() {
        assertThat(
            buildContentEntryFocusKeys(
                savedKey = "history_0",
                expectedPrefix = "history_",
                firstItemKey = "history_0",
            ),
        ).containsExactly("history_0")
    }

    @Test
    fun contentEntryFocusKeys_returnsEmptyWhenBothMissing() {
        assertThat(
            buildContentEntryFocusKeys(
                savedKey = "",
                expectedPrefix = "live_",
                firstItemKey = null,
            ),
        ).isEmpty()
    }
}
