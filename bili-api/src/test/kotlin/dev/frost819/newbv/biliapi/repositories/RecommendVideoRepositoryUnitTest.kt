package dev.frost819.newbv.biliapi.repositories

import com.google.common.truth.Truth.assertThat
import dev.frost819.newbv.biliapi.entity.ApiType
import dev.frost819.newbv.biliapi.entity.home.RecommendPage
import dev.frost819.newbv.biliapi.entity.rank.PopularVideoPage
import dev.frost819.newbv.biliapi.http.BiliHttpApi
import dev.frost819.newbv.biliapi.http.entity.BiliResponse
import dev.frost819.newbv.biliapi.http.entity.home.RcmdIndexData
import dev.frost819.newbv.biliapi.http.entity.home.RcmdTopData
import dev.frost819.newbv.biliapi.http.entity.video.Dimension
import dev.frost819.newbv.biliapi.http.entity.video.PopularVideoData
import dev.frost819.newbv.biliapi.http.entity.video.VideoInfo
import dev.frost819.newbv.biliapi.http.entity.video.VideoOwner
import dev.frost819.newbv.biliapi.http.entity.video.VideoRights
import dev.frost819.newbv.biliapi.http.entity.video.VideoStat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * [RecommendVideoRepository] 的单元测试。
 *
 * 通过 MockK 模拟 [BiliHttpApi] 单例，验证热门视频与推荐视频获取的
 * Web 路径参数传递、分页递增与数据转换。不依赖真实网络。
 */
class RecommendVideoRepositoryUnitTest {
    private lateinit var repository: RecommendVideoRepository
    private lateinit var authRepository: AuthRepository
    private lateinit var channelRepository: ChannelRepository

    @BeforeEach
    fun setUp() {
        mockkObject(BiliHttpApi)
        authRepository = AuthRepository()
        channelRepository = ChannelRepository()
        repository = RecommendVideoRepository(authRepository, channelRepository)
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(BiliHttpApi)
    }

    // ------------------------------------------------------------------
    // getPopularVideos (Web)
    // ------------------------------------------------------------------

    @Test
    fun `getPopularVideos Web returns mapped items with correct nextPage`() =
        runTest {
            val popularData =
                PopularVideoData(
                    list = listOf(fakeVideoInfo(aid = 1L, title = "v1"), fakeVideoInfo(aid = 2L, title = "v2")),
                    noMore = false,
                )
            coEvery { BiliHttpApi.getPopularVideoData(any(), any()) } returns
                BiliResponse(code = 0, message = "", data = popularData)

            val result =
                repository.getPopularVideos(
                    page = PopularVideoPage(nextWebPageSize = 20, nextWebPageNumber = 1),
                    preferApiType = ApiType.Web,
                )

            assertThat(result.list).hasSize(2)
            assertThat(result.list[0].aid).isEqualTo(1L)
            assertThat(result.list[0].title).isEqualTo("v1")
            assertThat(result.list[1].aid).isEqualTo(2L)
            assertThat(result.noMore).isFalse()
            assertThat(result.nextPage.nextWebPageNumber).isEqualTo(2)
            assertThat(result.nextPage.nextWebPageSize).isEqualTo(20)
        }

    @Test
    fun `getPopularVideos Web passes pageSize and pageNumber`() =
        runTest {
            coEvery { BiliHttpApi.getPopularVideoData(any(), any()) } returns
                BiliResponse(code = 0, message = "", data = PopularVideoData(list = emptyList(), noMore = true))

            repository.getPopularVideos(
                page = PopularVideoPage(nextWebPageSize = 30, nextWebPageNumber = 5),
                preferApiType = ApiType.Web,
            )

            coVerify { BiliHttpApi.getPopularVideoData(eq(5), eq(30)) }
        }

    @Test
    fun `getPopularVideos Web returns noMore true when API says so`() =
        runTest {
            coEvery { BiliHttpApi.getPopularVideoData(any(), any()) } returns
                BiliResponse(code = 0, message = "", data = PopularVideoData(list = emptyList(), noMore = true))

            val result =
                repository.getPopularVideos(
                    page = PopularVideoPage(),
                    preferApiType = ApiType.Web,
                )

            assertThat(result.noMore).isTrue()
            assertThat(result.list).isEmpty()
        }

    @Test
    fun `getPopularVideos Web maps author and stat fields`() =
        runTest {
            val videoInfo =
                VideoInfo(
                    bvid = "BV1xx",
                    aid = 100L,
                    videos = 1,
                    tid = 0,
                    tname = "test",
                    copyright = 1,
                    pic = "http://pic.test",
                    title = "title",
                    pubdate = 1700000000,
                    desc = "desc",
                    state = 0,
                    duration = 300,
                    rights = VideoRights(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, arcPay = 0),
                    owner = VideoOwner(mid = 999L, name = "test-up", face = "http://face.test"),
                    stat = VideoStat(aid = 100L, _view = 5000L, danmaku = 100, like = 200),
                    dynamic = "",
                    cid = 200L,
                    dimension = Dimension(1920, 1080, 0),
                )
            coEvery { BiliHttpApi.getPopularVideoData(any(), any()) } returns
                BiliResponse(code = 0, message = "", data = PopularVideoData(list = listOf(videoInfo), noMore = false))

            val result = repository.getPopularVideos(page = PopularVideoPage(), preferApiType = ApiType.Web)

            val item = result.list[0]
            assertThat(item.author).isEqualTo("test-up")
            assertThat(item.authorMid).isEqualTo(999L)
            assertThat(item.play).isEqualTo(5000)
            assertThat(item.danmaku).isEqualTo(100)
            assertThat(item.duration).isEqualTo(300)
            assertThat(item.cover).isEqualTo("http://pic.test")
        }

    // ------------------------------------------------------------------
    // getRecommendVideos (Web)
    // ------------------------------------------------------------------

    @Test
    fun `getRecommendVideos Web returns mapped items with correct nextPage`() =
        runTest {
            val rcmdData =
                RcmdTopData(
                    item = listOf(fakeRcmdItem(id = 10L), fakeRcmdItem(id = 20L)),
                    mid = 1L,
                    preloadExposePct = 0.0,
                    preloadFloorExposePct = 0.0,
                )
            coEvery { BiliHttpApi.getFeedRcmd(any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = rcmdData)

            val result =
                repository.getRecommendVideos(
                    page = RecommendPage(nextWebIdx = 3),
                    preferApiType = ApiType.Web,
                )

            assertThat(result.items).hasSize(2)
            assertThat(result.items[0].aid).isEqualTo(10L)
            assertThat(result.items[1].aid).isEqualTo(20L)
            assertThat(result.nextPage.nextWebIdx).isEqualTo(4)
        }

    @Test
    fun `getRecommendVideos Web passes idx parameter`() =
        runTest {
            coEvery { BiliHttpApi.getFeedRcmd(any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = rcmdDataEmpty())

            repository.getRecommendVideos(page = RecommendPage(nextWebIdx = 7), preferApiType = ApiType.Web)

            coVerify { BiliHttpApi.getFeedRcmd(any(), any(), eq(7)) }
        }

    @Test
    fun `getRecommendVideos Web with empty item list returns empty items`() =
        runTest {
            coEvery { BiliHttpApi.getFeedRcmd(any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = rcmdDataEmpty())

            val result = repository.getRecommendVideos(page = RecommendPage(), preferApiType = ApiType.Web)

            assertThat(result.items).isEmpty()
            assertThat(result.nextPage.nextWebIdx).isEqualTo(2)
        }

    // ------------------------------------------------------------------
    // getPopularVideos (App)
    // ------------------------------------------------------------------

    @Test
    fun `getPopularVideos App throws when gRPC stub is null`() =
        runTest {
            // 通道未就绪时不回退 Web，也不静默返回空列表，而是抛明确异常供上层报错重试
            val error =
                runCatching {
                    repository.getPopularVideos(
                        page = PopularVideoPage(),
                        preferApiType = ApiType.App,
                    )
                }.exceptionOrNull()

            assertThat(error).isInstanceOf(IllegalStateException::class.java)
        }

    // ------------------------------------------------------------------
    // getRecommendVideos (App)
    // ------------------------------------------------------------------

    @Test
    fun `getRecommendVideos App calls getFeedIndex with accessKey buvid and phone pagination flags`() =
        runTest {
            authRepository.accessToken = "test-access-token"
            authRepository.buvid = "XY_TEST_BUVID"
            coEvery { BiliHttpApi.getFeedIndex(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = fakeRcmdIndexData(emptyList()))

            repository.getRecommendVideos(page = RecommendPage(), preferApiType = ApiType.App)

            coVerify {
                BiliHttpApi.getFeedIndex(
                    idx = eq(0),
                    accessKey = eq("test-access-token"),
                    pull = eq(true),
                    flush = eq(0),
                    loginEvent = eq(1),
                    buvid = eq("XY_TEST_BUVID"),
                    mobiApp = eq("android"),
                    build = eq(8430300),
                )
            }
        }

    @Test
    fun `getRecommendVideos App falls back to android_hd when mobile android profile fails`() =
        runTest {
            authRepository.accessToken = "test-access-token"
            coEvery {
                BiliHttpApi.getFeedIndex(any(), any(), any(), any(), any(), any(), eq("android"), any())
            } throws IllegalStateException("mobile profile rejected")
            coEvery {
                BiliHttpApi.getFeedIndex(any(), any(), any(), any(), any(), any(), eq("android_hd"), any())
            } returns BiliResponse(code = 0, message = "", data = fakeRcmdIndexData(listOf(fakeAppRcmdItem(idx = 88))))

            val result = repository.getRecommendVideos(page = RecommendPage(), preferApiType = ApiType.App)

            assertThat(result.items).hasSize(1)
            assertThat(result.items.first().title).isEqualTo("app-rcmd-88")
            assertThat(result.nextPage.nextAppIdx).isEqualTo(88)
        }

    @Test
    fun `getRecommendVideos App maps av and vertical_av items and advances descending cursor`() =
        runTest {
            authRepository.accessToken = "test-access-token"
            val rcmdData =
                fakeRcmdIndexData(
                    listOf(
                        fakeAppRcmdItem(idx = 200),
                        fakeAppRcmdItem(idx = 199).copy(cardGoto = "vertical_av"),
                    ),
                )
            coEvery { BiliHttpApi.getFeedIndex(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = rcmdData)

            val result =
                repository.getRecommendVideos(
                    page = RecommendPage(nextAppIdx = 0),
                    preferApiType = ApiType.App,
                )

            assertThat(result.items).hasSize(2)
            assertThat(result.items[0].title).isEqualTo("app-rcmd-200")
            assertThat(result.items[1].title).isEqualTo("app-rcmd-199")
            assertThat(result.nextPage.nextAppIdx).isEqualTo(199)
            assertThat(result.nextPage.appPull).isFalse()
            assertThat(result.nextPage.appLoginEvent).isEqualTo(0)
        }

    @Test
    fun `getRecommendVideos App advances cursor from raw items when all filtered out`() =
        runTest {
            authRepository.accessToken = "test-access-token"
            // 两个卡片都不是视频，会被过滤掉；游标应基于原始列表最后一条 idx(105) 推进，
            // 并切为 pull=false 向下翻页，避免重复请求同一页
            val raw =
                listOf(
                    fakeAppRcmdItem(idx = 109).copy(cardGoto = "live"),
                    fakeAppRcmdItem(idx = 105).copy(cardGoto = "bangumi"),
                )
            coEvery { BiliHttpApi.getFeedIndex(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                BiliResponse(code = 0, message = "", data = fakeRcmdIndexData(raw))

            val result =
                repository.getRecommendVideos(
                    page = RecommendPage(nextAppIdx = 0),
                    preferApiType = ApiType.App,
                )

            assertThat(result.items).isEmpty()
            assertThat(result.nextPage.nextAppIdx).isEqualTo(105)
            assertThat(result.nextPage.appPull).isFalse()
        }

    @Test
    fun `RcmdIndexData decodes logged-in mobile mixed cards with sparse live banner and ad fields`() {
        val rawJson =
            """
            {
              "config": {
                "column": 4,
                "auto_refresh_time": 1200,
                "enable_rcmd_guide": true
              },
              "items": [
                {
                  "card_type": "banner_v8",
                  "card_goto": "banner"
                },
                {
                  "card_type": "small_cover_v9",
                  "card_goto": "live",
                  "idx": 1795847720,
                  "title": "live-room",
                  "cover": "https://i0.hdslb.com/bfs/live/test.jpg",
                  "player_args": { "room_id": 22637261, "type": "live" },
                  "rcmd_reason_style": { "text": "直播中", "text_color": "#FFFFFF" },
                  "desc_button": { "text": "关注" },
                  "three_point": {}
                },
                {
                  "card_type": "small_cover_v2",
                  "card_goto": "av",
                  "idx": 1795847719,
                  "title": "mobile-video",
                  "cover": "https://i0.hdslb.com/bfs/archive/test.jpg",
                  "args": { "aid": 123456, "up_id": 77, "up_name": "tester" },
                  "three_point_v2": [{ "title": "稍后再看", "reasons": [{ "id": 1, "name": "不感兴趣" }] }]
                }
              ]
            }
            """.trimIndent()
        val parsed =
            kotlinx.serialization.json
                .Json {
                    ignoreUnknownKeys = true
                    coerceInputValues = true
                }.decodeFromString<RcmdIndexData>(rawJson)

        assertThat(parsed.config.column).isEqualTo(4)
        assertThat(parsed.config.inlineSound).isEqualTo(0)
        assertThat(parsed.items).hasSize(3)
        assertThat(parsed.items[1].playerArgs?.type).isEqualTo("live")
        assertThat(parsed.items[1].playerArgs?.aid).isEqualTo(0L)
        assertThat(parsed.items[2].args.aid).isEqualTo(123456L)
    }

    // ------------------------------------------------------------------
    // 测试夹具
    // ------------------------------------------------------------------

    private fun fakeVideoInfo(
        aid: Long = 1L,
        title: String = "title",
    ) = VideoInfo(
        bvid = "BV$aid",
        aid = aid,
        videos = 1,
        tid = 0,
        tname = "test",
        copyright = 1,
        pic = "http://pic.test/$aid",
        title = title,
        pubdate = 1700000000,
        desc = "desc",
        state = 0,
        duration = 120,
        rights = VideoRights(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, arcPay = 0),
        owner = VideoOwner(mid = 1L, name = "up", face = "http://face.test"),
        stat = VideoStat(aid = aid, _view = 1000L, danmaku = 50, like = 10),
        dynamic = "",
        cid = aid * 10,
        dimension = Dimension(1920, 1080, 0),
    )

    private fun fakeRcmdItem(id: Long = 1L) =
        RcmdTopData.RcmdItem(
            businessInfo = null,
            bvid = "BV$id",
            cid = id * 10,
            duration = 120,
            enableVt = 0,
            goto = "av",
            id = id,
            isFollowed = 0,
            isStock = 0,
            pic = "http://pic.test/$id",
            pos = 0,
            pubdate = 1700000000,
            showInfo = 0,
            title = "rcmd-$id",
            trackId = "t$id",
            uri = "uri$id",
            stat = RcmdTopData.RcmdItem.Stat(danmaku = 30, like = 10, view = 5000, vt = 0),
            owner = RcmdTopData.RcmdItem.Owner(face = "http://face.test", mid = 1L, name = "up"),
        )

    private fun rcmdDataEmpty() =
        RcmdTopData(
            item = emptyList(),
            mid = 1L,
            preloadExposePct = 0.0,
            preloadFloorExposePct = 0.0,
        )

    private fun fakeRcmdIndexData(items: List<RcmdIndexData.RcmdItem>) =
        RcmdIndexData(
            config =
                RcmdIndexData.Config(
                    autoRefreshTime = 0,
                    autoRefreshTimeByActive = 0,
                    autoRefreshTimeByAppear = 0,
                    autoplayCard = 0,
                    cardDensityExp = 0,
                    column = 0,
                    enableRcmdGuide = false,
                    feedCleanAbtest = 0,
                    homeTransferTest = 0,
                    inlineSound = 0,
                    isBackToHomepage = false,
                    showInlineDanmaku = 0,
                    storyModeV2GuideExp = 0,
                    toast = kotlinx.serialization.json.JsonNull,
                    visibleArea = 0,
                ),
            items = items,
        )

    private fun fakeAppRcmdItem(idx: Int = 1) =
        RcmdIndexData.RcmdItem(
            args =
                RcmdIndexData.RcmdItem.Args(
                    aid = (idx * 10).toLong(),
                    rid = 0,
                    rname = "",
                    tid = 0,
                    tname = "",
                    upId = 1L,
                    upName = "up",
                ),
            cardGoto = "av",
            cardType = "small_cover_v5",
            cover = "http://cover.test/$idx",
            coverLeftText1 = "5000",
            coverLeftText2 = "10",
            coverRightText = "5:00",
            idx = idx,
            param = "${idx * 10}",
            title = "app-rcmd-$idx",
            uri = "bilibili://video/${idx * 10}",
            threePointV2 = emptyList(),
        )
}
