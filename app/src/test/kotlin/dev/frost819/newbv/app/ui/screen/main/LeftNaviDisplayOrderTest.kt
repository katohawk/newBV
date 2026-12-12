package dev.frost819.newbv.app.ui.screen.main

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.data.datastore.LeftNaviItem
import org.junit.jupiter.api.Test

/** 验证首页左侧导航顺序。 */
class LeftNaviDisplayOrderTest {
    @Test
    fun `film appears between personal and channels without changing saved startup pages`() {
        // Given / When
        val items = leftNaviDisplayOrder

        // Then
        assertThat(items)
            .containsExactly(
                LeftNaviItem.Search,
                LeftNaviItem.Home,
                LeftNaviItem.Personal,
                LeftNaviItem.PGC,
                LeftNaviItem.UGC,
                LeftNaviItem.Live,
            ).inOrder()
        assertThat(LeftNaviItem.fromOrdinal(3)).isEqualTo(LeftNaviItem.UGC)
        assertThat(LeftNaviItem.fromOrdinal(4)).isEqualTo(LeftNaviItem.PGC)
    }
}
