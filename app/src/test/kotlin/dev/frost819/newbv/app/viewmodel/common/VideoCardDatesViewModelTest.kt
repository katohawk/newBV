package dev.frost819.newbv.app.viewmodel.common

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.repositories.VideoDetailRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import java.io.IOException

/** 验证补查合并、缓存、下架及临时失败后的重新进入。 */
class VideoCardDatesViewModelTest {
    @AfterEach
    fun resetDispatcher() = Dispatchers.resetMain()

    @Test
    fun `concurrent cards share a batch and cached dates survive a second visit`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val repository = mockk<VideoDetailRepository>()
            coEvery { repository.getCardPublishDates(any()) } returns mapOf(1L to 123L)
            val model = VideoCardDatesViewModel(repository)

            val results = listOf(1L, 2L, 1L).map { async { model.publishedAt(it) } }
            assertThat(results.map { it.await() }).containsExactly(123L, null, 123L).inOrder()
            assertThat(model.publishedAt(1)).isEqualTo(123L)
            assertThat(model.publishedAt(0)).isNull()
            coVerify(exactly = 1) { repository.getCardPublishDates(listOf(1L, 2L)) }
        }

    @Test
    fun `transient failure leaves the date empty and can recover on a later visit`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val repository = mockk<VideoDetailRepository>()
            coEvery { repository.getCardPublishDates(any()) } throws IOException() andThen mapOf(7L to 456L)
            val model = VideoCardDatesViewModel(repository)

            assertThat(model.publishedAt(7)).isNull()
            assertThat(model.publishedAt(7)).isEqualTo(456L)
        }
}
