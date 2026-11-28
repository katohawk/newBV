package dev.frost819.newbv.app.ui.component.videocard

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** [optimizeBiliCoverUrl] B 站 CDN 封面缩略图参数拼接单元测试。 */
class CoverUrlOptimizationTest {
    @Test
    fun `appends resize suffix for raw hdslb image urls`() {
        assertThat(optimizeBiliCoverUrl("https://i0.hdslb.com/bfs/archive/abc.jpg"))
            .isEqualTo("https://i0.hdslb.com/bfs/archive/abc.jpg@672w_378h_1c.webp")
        assertThat(optimizeBiliCoverUrl("https://i1.hdslb.com/bfs/archive/abc.PNG"))
            .isEqualTo("https://i1.hdslb.com/bfs/archive/abc.PNG@672w_378h_1c.webp")
    }

    @Test
    fun `keeps urls that already have resize params query or non-hdslb host`() {
        val alreadyResized = "https://i0.hdslb.com/bfs/archive/abc.jpg@400w_225h.webp"
        val withQuery = "https://i0.hdslb.com/bfs/archive/abc.jpg?token=1"
        val otherHost = "https://example.com/cover.jpg"

        assertThat(optimizeBiliCoverUrl(alreadyResized)).isEqualTo(alreadyResized)
        assertThat(optimizeBiliCoverUrl(withQuery)).isEqualTo(withQuery)
        assertThat(optimizeBiliCoverUrl(otherHost)).isEqualTo(otherHost)
        assertThat(optimizeBiliCoverUrl("")).isEmpty()
    }
}
