package dev.frost819.newbv.app.ui.component.player

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.bilisubtitle.entity.SubtitleItem
import dev.frost819.newbv.bilisubtitle.entity.Timestamp
import org.junit.jupiter.api.Test

/** [SubtitleLookup] 顺序播放、拖拽跳转、间隙与重叠字幕查找单元测试。 */
class SubtitleLookupTest {
    private fun item(
        fromSec: Int,
        toSec: Int,
        text: String,
    ): SubtitleItem =
        SubtitleItem(
            from = Timestamp(hours = 0, minutes = fromSec / 60, seconds = fromSec % 60, milliSeconds = 0),
            to = Timestamp(hours = 0, minutes = toSec / 60, seconds = toSec % 60, milliSeconds = 0),
            content = text,
        )

    @Test
    fun `finds subtitles across sequential playback and arbitrary seeks`() {
        val lookup =
            SubtitleLookup(
                listOf(
                    item(1, 3, "line 1"),
                    item(5, 8, "line 2"),
                    item(10, 15, "line 3"),
                    item(20, 25, "line 4"),
                ),
            )

        assertThat(lookup.find(500L)).isNull()
        assertThat(lookup.find(1_000L)?.content).isEqualTo("line 1")
        assertThat(lookup.find(2_500L)?.content).isEqualTo("line 1")
        assertThat(lookup.find(4_000L)).isNull()
        assertThat(lookup.find(5_000L)?.content).isEqualTo("line 2")
        // 向前大跳
        assertThat(lookup.find(22_000L)?.content).isEqualTo("line 4")
        // 向后回跳
        assertThat(lookup.find(12_000L)?.content).isEqualTo("line 3")
        assertThat(lookup.find(2_000L)?.content).isEqualTo("line 1")
        assertThat(lookup.find(30_000L)).isNull()
    }

    @Test
    fun `handles overlapping subtitle spanning over a shorter entry`() {
        val lookup =
            SubtitleLookup(
                listOf(
                    item(0, 10, "long"),
                    item(2, 4, "short"),
                ),
            )

        // 与原 List.find 一致：先出现的条目覆盖该时刻时优先命中；
        // 且当时间推进到短条目之后，二分落点在短条目上时仍能回退找回跨度更长的长条目。
        assertThat(lookup.find(3_000L)?.content).isEqualTo("long")
        assertThat(lookup.find(6_000L)?.content).isEqualTo("long")
    }
}
