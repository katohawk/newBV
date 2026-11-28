package dev.frost819.newbv.app.ui.component.player

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.app.entity.player.VideoListItem
import dev.frost819.newbv.biliapi.entity.video.Dimension
import dev.frost819.newbv.biliapi.entity.video.VideoPage
import org.junit.jupiter.api.Test

/** 验证播放器智能上键与底栏选集入口的多集/多 P 判定逻辑。 */
class PlayerNavigationPolicyTest {
    private fun page(cid: Long) =
        VideoPage(cid = cid, index = 1, title = "P$cid", duration = 60, dimension = Dimension(1920, 1080))

    @Test
    fun `single video without multi pages has no selectable episodes`() {
        assertThat(hasSelectableEpisodes(emptyList())).isFalse()
        assertThat(hasSelectableEpisodes(listOf(VideoListItem(aid = 1, cid = 10, title = "单集")))).isFalse()
        assertThat(
            hasSelectableEpisodes(
                listOf(VideoListItem(aid = 1, cid = 10, title = "单 P", ugcPages = listOf(page(10)))),
            ),
        ).isFalse()
    }

    @Test
    fun `multi episode season collection or multi part video enables episode selection`() {
        assertThat(
            hasSelectableEpisodes(
                listOf(
                    VideoListItem(aid = 1, cid = 10, title = "第 1 集"),
                    VideoListItem(aid = 2, cid = 20, title = "第 2 集"),
                ),
            ),
        ).isTrue()

        assertThat(
            hasSelectableEpisodes(
                listOf(
                    VideoListItem(
                        aid = 1,
                        cid = 10,
                        title = "多 P 视频",
                        ugcPages = listOf(page(10), page(11)),
                    ),
                ),
            ),
        ).isTrue()
    }
}
