package dev.frost819.newbv.biliapi.repositories

import bilibili.app.show.v1.PopularGrpcKt
import bilibili.app.show.v1.popularResultReq
import dev.frost819.newbv.biliapi.entity.ApiType
import dev.frost819.newbv.biliapi.entity.home.RecommendData
import dev.frost819.newbv.biliapi.entity.home.RecommendPage
import dev.frost819.newbv.biliapi.entity.rank.PopularVideoData
import dev.frost819.newbv.biliapi.entity.rank.PopularVideoPage
import dev.frost819.newbv.biliapi.entity.ugc.UgcItem
import dev.frost819.newbv.biliapi.http.BiliHttpApi
import dev.frost819.newbv.biliapi.http.util.BiliAppConf
import kotlinx.coroutines.CancellationException

class RecommendVideoRepository(
    private val authRepository: AuthRepository,
    private val channelRepository: ChannelRepository,
) {
    private val popularStub
        get() =
            runCatching {
                PopularGrpcKt.PopularCoroutineStub(channelRepository.requireDefaultChannel())
            }.getOrNull()

    suspend fun getPopularVideos(
        page: PopularVideoPage,
        preferApiType: ApiType,
    ): PopularVideoData =
        when (preferApiType) {
            ApiType.Web -> {
                val response =
                    BiliHttpApi
                        .getPopularVideoData(
                            pageSize = page.nextWebPageSize,
                            pageNumber = page.nextWebPageNumber,
                        ).getResponseData()
                val list = response.list.map { UgcItem.fromVideoInfo(it) }
                val nextPage =
                    PopularVideoPage(
                        nextWebPageSize = page.nextWebPageSize,
                        nextWebPageNumber = page.nextWebPageNumber + 1,
                    )
                PopularVideoData(
                    list = list,
                    nextPage = nextPage,
                    noMore = response.noMore,
                )
            }

            ApiType.App -> {
                // 不主动回退 Web：App 通道未就绪时抛明确异常，
                // 由上层展示错误并允许重试，避免静默返回空列表造成"加载不完整"假象
                val stub =
                    popularStub
                        ?: throw IllegalStateException("App gRPC channel is not initialized")
                val reply =
                    stub.index(
                        popularResultReq {
                            idx = page.nextAppIndex.toLong()
                        },
                    )
                val list =
                    reply
                        .itemsList
                        ?.filter { it.itemCase == bilibili.app.card.v1.Card.ItemCase.SMALL_COVER_V5 }
                        ?.map { UgcItem.fromSmallCoverV5(it.smallCoverV5) }
                        ?: emptyList()
                val nextPage =
                    PopularVideoPage(
                        nextAppIndex = list.lastOrNull()?.idx ?: -1,
                    )
                PopularVideoData(
                    list = list,
                    nextPage = nextPage,
                    noMore = nextPage.nextAppIndex == -1,
                )
            }
        }

    suspend fun getRecommendVideos(
        page: RecommendPage = RecommendPage(),
        preferApiType: ApiType,
    ): RecommendData {
        // App 接口的下一页游标必须基于原始列表（含被过滤掉的卡片）推进，
        // 否则整页卡片被过滤时会返回与上次相同的游标，导致重复请求同一页
        var appNextIdx: Int? = null
        val items =
            when (preferApiType) {
                ApiType.Web ->
                    BiliHttpApi
                        .getFeedRcmd(
                            idx = page.nextWebIdx,
                        ).getResponseData()
                        .item
                        .map { UgcItem.fromRcmdItem(it) }

                // 推荐流优先走手机粉版 App HTTP feed/index（双列个性化流）：
                // 首次/刷新 pull=true, idx=0；向下翻页 pull=false, idx=上一页末条递减游标（不 +1）。
                // 若因部分账号/风控限制导致手机标识失败，自动回退 android_hd 标识重试。
                ApiType.App -> {
                    val token = authRepository.accessToken?.takeIf { it.isNotBlank() }
                    val rawItems =
                        try {
                            BiliHttpApi
                                .getFeedIndex(
                                    idx = page.nextAppIdx,
                                    accessKey = token,
                                    pull = page.appPull,
                                    flush = page.appFlush,
                                    loginEvent = page.appLoginEvent,
                                    buvid = authRepository.buvid,
                                ).getResponseData()
                                .items
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Throwable) {
                            BiliHttpApi
                                .getFeedIndex(
                                    idx = page.nextAppIdx,
                                    accessKey = token,
                                    pull = page.appPull,
                                    flush = page.appFlush,
                                    loginEvent = page.appLoginEvent,
                                    buvid = authRepository.buvid,
                                    mobiApp = BiliAppConf.MOBI_APP,
                                    build = BiliAppConf.APP_BUILD_CODE,
                                ).getResponseData()
                                .items
                        }
                    appNextIdx = rawItems.lastOrNull { it.idx > 0 }?.idx
                    rawItems
                        .filter { item ->
                            (item.cardGoto == "av" || item.cardGoto == "vertical_av") &&
                                ((item.args.aid ?: 0L) > 0L || (item.playerArgs?.aid ?: 0L) > 0L) &&
                                !item.title.isNullOrBlank() &&
                                !item.cover.isNullOrBlank()
                        }.map { UgcItem.fromRcmdItem(it) }
                }
            }
        val nextPage =
            when (preferApiType) {
                ApiType.Web ->
                    RecommendPage(
                        nextWebIdx = page.nextWebIdx + 1,
                    )

                ApiType.App ->
                    RecommendPage(
                        nextAppIdx = appNextIdx ?: page.nextAppIdx,
                        appPull = false,
                        appFlush = 5,
                        appLoginEvent = 0,
                    )
            }
        return RecommendData(
            items = items,
            nextPage = nextPage,
        )
    }
}
