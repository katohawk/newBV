package dev.frost819.newbv.app.viewmodel.common

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.frost819.newbv.biliapi.repositories.VideoDetailRepository
import dev.frost819.newbv.core.log.Loggers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/** 为当前 Activity 中出现且缺少投稿时间的卡片合并请求，跨页面复用已查到的时间戳。 */
@HiltViewModel
class VideoCardDatesViewModel
    @Inject
    constructor(
        private val repository: VideoDetailRepository,
    ) : ViewModel() {
        private val logger = Loggers.get("VideoCardDates")
        private val dates = LinkedHashMap<Long, Long>(128, 0.75f, true)
        private val pending = mutableMapOf<Long, CompletableDeferred<Long?>>()
        private val queued = linkedSetOf<Long>()
        private var worker: Job? = null

        /** 返回指定 AV 号的 Unix 秒。未公开或请求失败时返回 null，卡片可继续浏览。 */
        @MainThread
        suspend fun publishedAt(aid: Long): Long? {
            if (aid <= 0) return null
            dates[aid]?.let { return it }
            pending[aid]?.let { return it.await() }

            val result = CompletableDeferred<Long?>(viewModelScope.coroutineContext[Job])
            pending[aid] = result
            queued.add(aid)
            if (worker?.isActive != true) {
                worker = viewModelScope.launch { loadQueuedDates() }
            }
            return result.await()
        }

        private suspend fun loadQueuedDates() {
            try {
                // 卡片跨数帧挂载，短暂收集后按批取数，翻页期间最多一个请求在途。
                delay(60)
                while (queued.isNotEmpty()) {
                    val batch = queued.take(20)
                    queued.removeAll(batch.toSet())
                    val loaded =
                        try {
                            withTimeoutOrNull(10_000) { repository.getCardPublishDates(batch) }.orEmpty()
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            logger.warn(error) { "Failed to load video publication dates" }
                            emptyMap()
                        }
                    for (id in batch) {
                        val date = loaded[id]
                        if (date != null) dates[id] = date
                        pending.remove(id)?.complete(date)
                    }
                    while (dates.size > 512) dates.remove(dates.keys.first())
                }
            } finally {
                // 请求被取消时释放所有等待它的卡片，后续页面仍可重新查询。
                val remaining = pending.values.toList()
                pending.clear()
                queued.clear()
                remaining.forEach { it.cancel() }
            }
        }
    }
