package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicRankPeriod
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import com.par9uet.jm.data.models.ComicSearchRequest
import com.par9uet.jm.repository.BaseRepository
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.buildDiverseHomeCategory
import com.par9uet.jm.repository.rankPersonalizedTagResults
import com.par9uet.jm.data.models.MAX_RECOMMENDATION_TAG_COUNT
import com.par9uet.jm.retrofit.model.CollectComicResponse
import com.par9uet.jm.retrofit.model.ComicDetailRelatedListItemResponse
import com.par9uet.jm.retrofit.model.ComicDetailResponse
import com.par9uet.jm.retrofit.model.ComicDetailSeriesListItemResponse
import com.par9uet.jm.retrofit.model.ComicListResponse
import com.par9uet.jm.retrofit.model.ComicPicListResponse
import com.par9uet.jm.retrofit.model.CommentComicResponse
import com.par9uet.jm.retrofit.model.CommentListResponse
import com.par9uet.jm.retrofit.model.HomeSwiperComicListItemResponse
import com.par9uet.jm.retrofit.model.LikeComicResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.WeekRecommendComicResponse
import com.par9uet.jm.retrofit.model.WeekResponse
import com.par9uet.jm.retrofit.parseHtmlDetailed
import com.par9uet.jm.retrofit.parseRange
import com.par9uet.jm.retrofit.parseSpeed
import com.par9uet.jm.retrofit.service.ComicService
import com.par9uet.jm.storage.CookieStorage
import com.par9uet.jm.store.InitManager
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.network.BackgroundApiRequest
import com.par9uet.jm.network.TimedComicWebSearch
import com.par9uet.jm.store.RemoteSettingManager
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.log
import com.par9uet.jm.utils.logError
import io.github.jukomu.jmcomic.api.enums.ClientType
import io.github.jukomu.jmcomic.api.enums.Category
import io.github.jukomu.jmcomic.api.enums.FavoriteFolderType
import io.github.jukomu.jmcomic.api.enums.ForumMode
import io.github.jukomu.jmcomic.api.enums.OrderBy
import io.github.jukomu.jmcomic.api.enums.SearchMainTag
import io.github.jukomu.jmcomic.api.enums.TimeOption
import io.github.jukomu.jmcomic.api.model.ForumQuery
import io.github.jukomu.jmcomic.api.model.JmAlbum
import io.github.jukomu.jmcomic.api.model.JmAlbumMeta
import io.github.jukomu.jmcomic.api.model.JmCategoryMeta
import io.github.jukomu.jmcomic.api.model.JmComment
import io.github.jukomu.jmcomic.api.model.JmCommentList
import io.github.jukomu.jmcomic.api.model.JmImage
import io.github.jukomu.jmcomic.api.model.JmSearchPage
import io.github.jukomu.jmcomic.api.model.JmWeeklyPicksDetail
import io.github.jukomu.jmcomic.api.model.JmWeeklyPicksCategory
import io.github.jukomu.jmcomic.api.model.JmWeeklyPicksList
import io.github.jukomu.jmcomic.api.model.JmWeeklyPicksType
import io.github.jukomu.jmcomic.api.model.SearchQuery
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration
import io.github.jukomu.jmcomic.core.net.OkHttpBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Mutex
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import android.os.Build
import java.time.Duration
import java.util.concurrent.TimeUnit

class ComicRepositoryImpl(
    private val service: ComicService,
    initManager: InitManager,
    private val localSettingManager: LocalSettingManager,
    private val cookieStorage: CookieStorage,
    private val embeddedClientManager: EmbeddedClientManager,
    private val dohManager: DohManager,
    private val remoteSettingManager: RemoteSettingManager,
) : BaseRepository(initManager), ComicRepository {

    companion object {
        private val imageCache = mutableMapOf<Int, List<JmImage>>()
        private val imageUrlCache = mutableMapOf<Int, List<String>>()
        private val imageCdnHosts = listOf(
            "cdn-msp.jmapiproxy1.cc",
            "cdn-msp.jmapiproxy2.cc",
            "cdn-msp2.jmapiproxy2.cc",
            "cdn-msp3.jmapiproxy2.cc",
            "cdn-msp.jmapinodeudzn.net",
            "cdn-msp3.jmapinodeudzn.net",
        )
        private val comicPicListCache = java.util.LinkedHashMap<String, TimedComicPicList>(
            COMIC_PIC_LIST_CACHE_MAX_ENTRIES,
            0.75f,
            true,
        )
        private val comicPicListInFlight = mutableMapOf<String, CompletableDeferred<NetWorkResult<ComicPicListResponse>>>()
        private const val COMIC_PIC_LIST_CACHE_TTL_MS = 5 * 60 * 1000L
        private const val COMIC_PIC_LIST_CACHE_MAX_ENTRIES = 16
        private const val MAX_PERSONALIZED_HOME_CANDIDATES =
            MAX_RECOMMENDATION_TAG_COUNT * 80
    }

    private data class TimedComicPicList(
        val response: ComicPicListResponse,
        val expiresAtMillis: Long,
    )

    private val cleanHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .dns(dohManager)
            .applyTlsCompat()
            .build()
    }

    private val timedWebSearch by lazy { TimedComicWebSearch(cleanHttpClient) }
    // A canceled UI refresh may still be inside a blocking JM SDK call. Serialize
    // recommendation batches so rapid refreshes cannot leave overlapping bursts.
    private val personalizedRecommendationMutex = Mutex()

    private fun fixImageUrl(url: String): String {
        // 库的 buildImageList 会将域名前缀拼接到 filename 前。
        // 但 API 有时返回的 image 字段本身就是完整 URL，导致双重拼接：
        // https://cdn-msp.jmapiproxy1.cc/media/photos/1452549/https://tencent.jmdanjonproxy.xyz/media/photos/1452549/00004.webp?t=...
        // 正确的 URL 应该从第二个 https:// 开始
        val trimmed = url.trim()
        val nestedHttps = trimmed.lastIndexOf("https://")
        val nestedHttp = trimmed.lastIndexOf("http://")
        val nestedProtocol = if (nestedHttps > nestedHttp) nestedHttps else nestedHttp
        return if (nestedProtocol > 0) trimmed.substring(nestedProtocol) else trimmed
    }

    private fun imageUrlCandidates(url: String): List<String> {
        val normalized = fixImageUrl(url)
        val parsed = normalized.toHttpUrlOrNull() ?: return listOf(normalized)
        if (!parsed.encodedPath.contains("/media/photos/")) return listOf(normalized)

        return buildList {
            add(normalized)
            imageCdnHosts.forEach { host ->
                if (!host.equals(parsed.host, ignoreCase = true)) {
                    add(parsed.newBuilder().host(host).build().toString())
                }
            }
        }.distinct()
    }

    private fun buildImageRequest(url: String): Request {
        return Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36")
            .header("Referer", "https://18comic.vip")
            .build()
    }

    override suspend fun getComicDetail(id: Int): NetWorkResult<ComicDetailResponse> =
        getComicDetail(id, backgroundTraffic = false)

    override suspend fun getComicDetail(
        id: Int,
        backgroundTraffic: Boolean,
    ): NetWorkResult<ComicDetailResponse> {
        return retryNetworkRequest("漫画详情", shouldRetry = { !useEmbeddedApi() }) {
            if (useEmbeddedApi()) {
                getComicDetailFromEmbeddedApi(id, backgroundTraffic)
            } else {
                safeApiCall {
                    if (backgroundTraffic) {
                        service.getBackgroundComicDetail(id, BackgroundApiRequest())
                    } else {
                        service.getComicDetail(id)
                    }
                }
            }
        }
    }

    override suspend fun likeComic(id: Int): NetWorkResult<LikeComicResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.toggleAlbumLike(id.toString())
                    }
                    NetWorkResult.Success(LikeComicResponse(code = 200, msg = "success", status = "ok"))
                } catch (e: Exception) {
                    NetWorkResult.Error("内置 API 点赞失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.likeComic(id)
        }
    }

    override suspend fun collectComic(id: Int): NetWorkResult<CollectComicResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.toggleAlbumFavorite(id.toString(), "0")
                    }
                    NetWorkResult.Success(CollectComicResponse(msg = "success", status = "ok", type = "collect"))
                } catch (e: Exception) {
                    NetWorkResult.Error("内置 API 收藏失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.collectComic(id)
        }
    }

    override suspend fun unCollectComic(id: Int): NetWorkResult<CollectComicResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.toggleAlbumFavorite(id.toString(), "0")
                    }
                    NetWorkResult.Success(CollectComicResponse(msg = "success", status = "ok", type = "uncollect"))
                } catch (e: Exception) {
                    NetWorkResult.Error("内置 API 取消收藏失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.collectComic(id)
        }
    }

    override suspend fun getHomeSwiperComicList(): NetWorkResult<List<HomeSwiperComicListItemResponse>> {
        return getHomeSwiperComicList { }
    }

    override suspend fun getHomeSwiperComicList(
        onFirstContent: (List<HomeSwiperComicListItemResponse>) -> Unit,
    ): NetWorkResult<List<HomeSwiperComicListItemResponse>> {
        return retryNetworkRequest("首页漫画", shouldRetry = { !useEmbeddedApi() }) {
            if (useEmbeddedApi()) {
                getHomeSwiperComicListFromEmbeddedApi(onFirstContent)
            } else {
                coroutineScope {
                    val hotCategoriesJob = async { getHomeHotCategories() }
                    val regularCategoriesJob = async {
                        safeApiCall {
                            service.getBackgroundHomeSwiperComicList(BackgroundApiRequest())
                        }
                    }
                    val hotCategories = hotCategoriesJob.await()
                    if (hotCategories.isNotEmpty()) onFirstContent(hotCategories)
                    when (val result = regularCategoriesJob.await()) {
                        is NetWorkResult.Error -> result
                        is NetWorkResult.Success -> {
                            val allCategories = (
                                hotCategories +
                                    result.data.filterNot { item ->
                                        item.id in setOf("builtin_week_hot", "builtin_month_hot")
                                    }
                                ).distinctBy { it.id }
                            onFirstContent(allCategories)
                            NetWorkResult.Success(allCategories)
                        }
                    }
                }
            }
        }
    }

    override suspend fun getHomeHotCategories(): List<HomeSwiperComicListItemResponse> =
        withContext(Dispatchers.IO) {
            try {
                val client = getEmbeddedClient()
                coroutineScope {
                    val hotSlots = Semaphore(2)
                    val week = async {
                        hotSlots.withPermit {
                            embeddedClientManager.withBackgroundTraffic {
                                client.getCategories(
                                    SearchQuery.Builder()
                                        .orderBy(OrderBy.MOST_LIKED)
                                        .time(TimeOption.WEEK)
                                        .page(1)
                                        .build()
                                ).content().orEmpty().map { it.toHomeListItem() }
                            }
                        }
                    }
                    val month = async {
                        hotSlots.withPermit {
                            embeddedClientManager.withBackgroundTraffic {
                                client.getCategories(
                                    SearchQuery.Builder()
                                        .orderBy(OrderBy.MOST_LIKED)
                                        .time(TimeOption.MONTH)
                                        .page(1)
                                        .build()
                                ).content().orEmpty().map { it.toHomeListItem() }
                            }
                        }
                    }
                    listOf(
                        HomeSwiperComicListItemResponse(
                            "builtin_week_hot",
                            "本周热门",
                            "builtin_week_hot",
                            "builtin",
                            "",
                            week.await(),
                        ),
                        HomeSwiperComicListItemResponse(
                            "builtin_month_hot",
                            "本月热门",
                            "builtin_month_hot",
                            "builtin",
                            "",
                            month.await(),
                        ),
                    ).filter { it.content.isNotEmpty() }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                logError("ComicRepositoryImpl", "加载首页周期热门失败：${error.message}")
                emptyList()
            }
        }

    override suspend fun getRandomHomeRecommendations(): List<com.par9uet.jm.data.models.Comic> =
        withContext(Dispatchers.IO) {
            val items = withEmbeddedClient(backgroundTraffic = true) { client ->
                client.getRandomRecommend().orEmpty().map { it.toHomeListItem() }
            }
            HomeSwiperComicListItemResponse("random", "随机推荐", "random", "builtin", "", items)
                .toHomeComicSwiperItem().list.distinctBy { it.id }.shuffled()
        }

    override suspend fun getPersonalizedHomeRecommendations(
        tags: List<String>,
        page: Int,
    ): List<com.par9uet.jm.data.models.Comic> =
        getPersonalizedHomeRecommendations(tags, page, emptyMap()) {}

    override suspend fun getPersonalizedHomeRecommendations(
        tags: List<String>,
        page: Int,
        onPartialResult: (List<com.par9uet.jm.data.models.Comic>) -> Unit,
    ): List<com.par9uet.jm.data.models.Comic> =
        getPersonalizedHomeRecommendations(tags, page, emptyMap(), onPartialResult)

    override suspend fun getPersonalizedHomeRecommendations(
        tags: List<String>,
        page: Int,
        tagWeights: Map<String, Float>,
        onPartialResult: (List<com.par9uet.jm.data.models.Comic>) -> Unit,
    ): List<com.par9uet.jm.data.models.Comic> {
        personalizedRecommendationMutex.lock()
        try {
            return coroutineScope {
                // Leave one background lane for hot/latest homepage requests;
                // so tag requests do not flood the same API host.
                val slots = Semaphore(if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.M) 1 else 2)
                val orderedTags = tags.asSequence()
                    .map(String::trim)
                    .filter(String::isNotBlank)
                    .distinctBy(String::lowercase)
                    .take(MAX_RECOMMENDATION_TAG_COUNT)
                    .toList()
                if (orderedTags.isEmpty()) return@coroutineScope emptyList()

                val resultsByTag = orderedTags
                    .map { it to emptyList<com.par9uet.jm.data.models.Comic>() }
                    .toMutableList()
                val completedResults =
                    Channel<Pair<Int, List<com.par9uet.jm.data.models.Comic>>>(orderedTags.size)
                val jobs = orderedTags.mapIndexed { index, tag ->
                    async(Dispatchers.IO) {
                        val requestStartedAt = System.nanoTime()
                        val comics = try {
                            slots.withPermit {
                                suspend fun searchTag(requestPage: Int) = getComicListWithMainTag(
                                    page = requestPage,
                                    order = ComicSearchOrderFilter.MOST_LIKE_COUNT,
                                    searchContent = tag,
                                    mainTag = SearchMainTag.TAG.value,
                                    backgroundTraffic = true,
                                )
                                val first = searchTag(page.coerceAtLeast(1))
                                val result = if (page > 1 && first is NetWorkResult.Success &&
                                    first.data.content.isEmpty()
                                ) searchTag(1) else first
                                when (result) {
                                    is NetWorkResult.Success -> result.data.toComicList().shuffled().map { comic ->
                                        // Search endpoints may omit tags; retain the tag that
                                        // produced this result so weighting/feedback stay accurate.
                                        comic.copy(tagList = (comic.tagList + tag).distinct())
                                    }
                                    is NetWorkResult.Error -> {
                                        logError(
                                            "ComicRepositoryImpl",
                                            "个性化标签 [$tag] 推荐加载失败：${result.message}",
                                        )
                                        emptyList()
                                    }
                                }
                            }
                        } catch (error: CancellationException) {
                            throw error
                        } catch (error: Exception) {
                            logError(
                                "ComicRepositoryImpl",
                                "个性化标签 [$tag] 推荐异常 ${error.javaClass.simpleName}: ${error.message}",
                            )
                            emptyList()
                        }
                        log(
                            "ComicRepositoryImpl",
                            "个性推荐标签请求完成：序号=${index + 1}/${orderedTags.size}, " +
                                "结果数=${comics.size}, 耗时=${TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - requestStartedAt)}ms",
                        )
                        completedResults.send(index to comics)
                    }
                }.toList()

                repeat(orderedTags.size) {
                    val (index, comics) = completedResults.receive()
                    resultsByTag[index] = orderedTags[index] to comics
                    val partial = rankPersonalizedTagResults(
                        tagResults = resultsByTag,
                        maxItems = MAX_PERSONALIZED_HOME_CANDIDATES,
                        tagWeights = tagWeights,
                    )
                    if (partial.isNotEmpty()) onPartialResult(partial)
                }
                jobs.awaitAll()
                completedResults.close()
                rankPersonalizedTagResults(
                    tagResults = resultsByTag,
                    maxItems = MAX_PERSONALIZED_HOME_CANDIDATES,
                    tagWeights = tagWeights,
                )
            }
        } finally {
            personalizedRecommendationMutex.unlock()
        }
    }

    override suspend fun getComicPicList(id: Int, shunt: String): NetWorkResult<ComicPicListResponse> {
        val source = localSettingManager.localSettingState.value.comicApiSource
        val cacheKey = "$source:$shunt:$id"
        synchronized(comicPicListCache) {
            val cached = comicPicListCache[cacheKey]
            if (cached != null && cached.expiresAtMillis > System.currentTimeMillis()) {
                synchronized(imageUrlCache) {
                    imageUrlCache[id] = cached.response.list
                }
                return NetWorkResult.Success(cached.response)
            }
            if (cached != null) comicPicListCache.remove(cacheKey)
        }

        val pendingResult = CompletableDeferred<NetWorkResult<ComicPicListResponse>>()
        val existingRequest = synchronized(comicPicListInFlight) {
            comicPicListInFlight[cacheKey].also { existing ->
                if (existing == null) comicPicListInFlight[cacheKey] = pendingResult
            }
        }
        if (existingRequest != null) return existingRequest.await()

        try {
            val result = retryNetworkRequest(
                operation = "章节图片列表",
                shouldRetry = { error ->
                    if (useEmbeddedApi()) {
                        // The embedded branch already rotates through a bounded
                        // set of API domains and then tries the chapter HTML
                        // route. Replaying that whole sequence three more times
                        // made a missing chapter stall for minutes.
                        false
                    } else {
                        val message = error.message
                        !Regex("""HTTP (?:403|404|429|451|5\d\d)\b""").containsMatchIn(message) &&
                            !Regex("""markers=[^;]*(?:cloudflare|forbidden|captcha)""", RegexOption.IGNORE_CASE)
                                .containsMatchIn(message)
                    }
                },
            ) {
                try {
                    if (useEmbeddedApi()) {
                        val embeddedResult = getComicPicListFromEmbeddedApi(id)
                        if (embeddedResult is NetWorkResult.Success<ComicPicListResponse>) {
                            embeddedResult
                        } else {
                            // The embedded client can fail while parsing the second scramble
                            // request even though the chapter HTML endpoint is reachable. Use
                            // the chapter-specific network endpoint as a compatibility path;
                            // this is still keyed by the selected chapter id and cannot reuse
                            // the album's first chapter.
                            when (val htmlResult = getComicPicListFromNetworkApi(id, shunt)) {
                                is NetWorkResult.Success -> htmlResult
                                is NetWorkResult.Error -> {
                                    val embeddedError =
                                        (embeddedResult as? NetWorkResult.Error)?.message
                                            ?: "内置 API 未返回章节图片"
                                    NetWorkResult.Error(
                                        "章节 $id 的内置 API 与 HTML 模板线路均失败。" +
                                            " 内置 API：$embeddedError；HTML线路：${htmlResult.message}"
                                    )
                                }
                            }
                        }
                    } else {
                        getComicPicListFromNetworkApi(id, shunt)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    NetWorkResult.Error("获取章节图片列表失败：${error.message ?: "未知错误"}")
                }
            }
            if (result is NetWorkResult.Success<ComicPicListResponse>) {
                // Keep a URL-only copy as well. HTML/network image lists do not
                // have JmImage objects, but the reader still needs a direct
                // download fallback when Coil cannot decode the page.
                synchronized(imageUrlCache) {
                    imageUrlCache[id] = result.data.list
                }
                synchronized(comicPicListCache) {
                    comicPicListCache[cacheKey] = TimedComicPicList(
                        response = result.data,
                        expiresAtMillis = System.currentTimeMillis() + COMIC_PIC_LIST_CACHE_TTL_MS,
                    )
                    while (comicPicListCache.size > COMIC_PIC_LIST_CACHE_MAX_ENTRIES) {
                        comicPicListCache.entries.iterator().run {
                            if (hasNext()) {
                                next()
                                remove()
                            }
                        }
                    }
                }
            }
            pendingResult.complete(result)
            return result
        } catch (error: CancellationException) {
            pendingResult.cancel(error)
            throw error
        } finally {
            synchronized(comicPicListInFlight) {
                if (comicPicListInFlight[cacheKey] === pendingResult) {
                    comicPicListInFlight.remove(cacheKey)
                }
            }
        }
    }

    private suspend fun getComicPicListFromNetworkApi(id: Int, shunt: String): NetWorkResult<ComicPicListResponse> {
        return when (val res = safeStringCall {
            service.getComicPicList(id, shunt)
        }) {
            is NetWorkResult.Success<String> -> {
                val htmlStr = res.data
                val pair = parseRange(htmlStr)
                val parsedHtml = parseHtmlDetailed(htmlStr)
                val imageList = parsedHtml.imageUrls.map(::fixImageUrl)
                if (imageList.isEmpty()) {
                    val diagnostic =
                        "章节ID=$id, 图片线路=$shunt, aid=${pair.first}, scrambleId=${pair.second}, ${parsedHtml.diagnostic}"
                    logError("ComicRepositoryImpl", "章节图片 HTML 解析失败：$diagnostic")
                    val blockedByServer = Regex(
                        """markers=[^;]*(?:cloudflare|forbidden|captcha)""",
                        RegexOption.IGNORE_CASE,
                    ).containsMatchIn(parsedHtml.diagnostic)
                    val reason = if (blockedByServer) {
                        "章节模板被网站安全验证或访问策略拒绝"
                    } else {
                        "章节图片页面结构无法解析"
                    }
                    NetWorkResult.Error("$reason：$diagnostic")
                } else {
                    if (pair.first == 0 || pair.second == 0) {
                        logError(
                            "ComicRepositoryImpl",
                            "章节图片已解析但解码参数缺失：章节ID=$id, 图片线路=$shunt, " +
                                "aid=${pair.first}, scrambleId=${pair.second}, ${parsedHtml.diagnostic}",
                        )
                    }
                    NetWorkResult.Success(
                        ComicPicListResponse(
                            list = imageList,
                            __aId = pair.first,
                            __scrambleId = pair.second,
                            __speed = parseSpeed(htmlStr)
                        )
                    )
                }
            }

            is NetWorkResult.Error -> {
                logError(
                    "ComicRepositoryImpl",
                    "章节图片模板请求失败：章节ID=$id, 图片线路=$shunt, detail=${res.message}",
                )
                NetWorkResult.Error(
                    "章节图片模板请求失败（章节ID=$id，线路=$shunt）：${res.message}"
                )
            }
        }
    }

    override suspend fun getComicList(
        page: Int,
        order: ComicSearchOrderFilter,
        searchContent: String,
    ): NetWorkResult<ComicListResponse> {
        return getComicListWithMainTag(page, order, searchContent, SearchMainTag.SITE_SEARCH.value)
    }

    override suspend fun getComicListWithMainTag(
        page: Int,
        order: ComicSearchOrderFilter,
        searchContent: String,
        mainTag: Int,
    ): NetWorkResult<ComicListResponse> =
        getComicListWithMainTagInternal(page, order, searchContent, mainTag, backgroundTraffic = false)

    private suspend fun getComicListWithMainTag(
        page: Int,
        order: ComicSearchOrderFilter,
        searchContent: String,
        mainTag: Int,
        backgroundTraffic: Boolean,
    ): NetWorkResult<ComicListResponse> =
        getComicListWithMainTagInternal(page, order, searchContent, mainTag, backgroundTraffic)

    private suspend fun getComicListWithMainTagInternal(
        page: Int,
        order: ComicSearchOrderFilter,
        searchContent: String,
        mainTag: Int,
        backgroundTraffic: Boolean,
    ): NetWorkResult<ComicListResponse> {
        val request = ComicSearchRequest.from(searchContent, mainTag, order)
        if (request.usesWebTimeRanking) {
            return timedWebSearch.load(
                webHost = remoteSettingManager.remoteSettingState.value.webHost,
                page = page,
                query = request.webSearchQuery,
                mainTag = mainTag,
                period = requireNotNull(order.period),
                category = request.category,
            )
        }
        return retryNetworkRequest("漫画列表", shouldRetry = { !backgroundTraffic && !useEmbeddedApi() }) {
            if (useEmbeddedApi()) {
                getComicListFromEmbeddedApi(
                    page = page,
                    order = order,
                    searchContent = searchContent,
                    mainTag = mainTag,
                    category = request.category,
                    backgroundTraffic = backgroundTraffic,
                )
            } else {
                safeApiCall {
                    if (request.category != null) {
                        if (backgroundTraffic) {
                            service.getBackgroundComicCategoryRankList(
                                page = page,
                                order = "",
                                category = request.category.apiValue,
                                orderByTime = request.categoryOrder,
                                backgroundRequest = BackgroundApiRequest(),
                            )
                        } else {
                            service.getComicCategoryRankList(
                                page = page,
                                category = request.category.apiValue,
                                orderByTime = request.categoryOrder,
                            )
                        }
                    } else if (backgroundTraffic) {
                        service.getBackgroundComicList(
                            page = page,
                            order = request.order,
                            searchContent = searchContent,
                            mainTag = mainTag,
                            time = request.time,
                            backgroundRequest = BackgroundApiRequest(),
                        )
                    } else {
                        service.getComicList(
                            page = page,
                            order = request.order,
                            searchContent = searchContent,
                            mainTag = mainTag,
                            time = request.time,
                        )
                    }
                }
            }
        }
    }

    override suspend fun getComicTagRankList(
        page: Int,
        tagName: String,
        period: ComicRankPeriod,
    ): NetWorkResult<ComicListResponse> {
        val order = ComicSearchOrderFilter.entries.first { it.period == period }
        return getComicListWithMainTag(page, order, tagName, SearchMainTag.TAG.value)
    }

    override suspend fun getComicCategoryRankList(
        page: Int,
        category: ComicRankCategory,
        period: ComicRankPeriod,
    ): NetWorkResult<ComicListResponse> {
        if (!category.supportsCategoryRanking) {
            return getComicTagRankList(page, category.label, period)
        }
        return retryNetworkRequest("分类[${category.label}]${period.label}") {
            if (useEmbeddedApi()) {
                getComicCategoryRankListFromEmbeddedApi(page, category, period)
            } else {
                safeApiCall {
                    service.getComicCategoryRankList(
                        page = page,
                        category = category.apiValue,
                        orderByTime = "${OrderBy.MOST_VIEWED.value}_${period.apiValue}",
                    )
                }
            }
        }
    }

    override suspend fun getWeekData(): NetWorkResult<WeekResponse> {
        return retryNetworkRequest("周刊数据") {
            if (useEmbeddedApi()) {
                withContext(Dispatchers.IO) {
                    try {
                        NetWorkResult.Success(withEmbeddedClient { client ->
                            val picks = client.getWeeklyPicksList()
                            WeekResponse(
                                categories = picks.categories.map { category ->
                                    WeekResponse.CategoryItem(
                                        id = category.id(),
                                        time = category.time(),
                                        title = category.title()
                                    )
                                },
                                type = picks.type.map { type ->
                                    WeekResponse.TypeItem(
                                        id = type.id(),
                                        title = type.title()
                                    )
                                }
                            )
                        })
                    } catch (e: Exception) {
                        NetWorkResult.Error("内置 API 获取周刊数据失败：${e.message ?: "未知错误"}")
                    }
                }
            } else {
                safeApiCall {
                    service.getWeekData()
                }
            }
        }
    }

    override suspend fun getWeekRecommendComicList(
        page: Int,
        categoryId: String,
        typeId: String,
    ): NetWorkResult<WeekRecommendComicResponse> {
        return retryNetworkRequest("周刊漫画") {
            if (useEmbeddedApi()) {
                withContext(Dispatchers.IO) {
                    try {
                        NetWorkResult.Success(withEmbeddedClient { client ->
                            val detail = client.getWeeklyPicksDetail(categoryId)
                            WeekRecommendComicResponse(
                                total = detail.list.size,
                                // The embedded endpoint returns the complete issue.
                                // Slice it here so subsequent remote pages aren't duplicates.
                                list = detail.list
                                    .drop((page.coerceAtLeast(1) - 1) * 20)
                                    .take(20)
                                    .map { albumMeta ->
                                    WeekRecommendComicResponse.ListItem(
                                        id = albumMeta.id(),
                                        author = albumMeta.authors().joinToString(", "),
                                        description = albumMeta.description(),
                                        name = albumMeta.title(),
                                        image = albumMeta.image() ?: "",
                                        category = WeekRecommendComicResponse.ListItem.Category(
                                            id = albumMeta.category()?.id(),
                                            title = albumMeta.category()?.title()
                                        ),
                                        category_sub = WeekRecommendComicResponse.ListItem.Category(
                                            id = albumMeta.subCategory()?.id(),
                                            title = albumMeta.subCategory()?.title()
                                        ),
                                        liked = false,
                                        is_favorite = false,
                                        update_at = 0,
                                        tags = albumMeta.tags().orEmpty().takeIf { it.isNotEmpty() }
                                    )
                                }
                            )
                        })
                    } catch (e: Exception) {
                        NetWorkResult.Error("内置 API 获取周刊详情失败：${e.message ?: "未知错误"}")
                    }
                }
            } else {
                safeApiCall {
                    service.getWeekRecommendComicList(
                        page,
                        categoryId,
                        typeId
                    )
                }
            }
        }
    }

    override suspend fun getCommentList(
        page: Int,
        comicId: Int
    ): NetWorkResult<CommentListResponse> {
        return retryNetworkRequest("评论列表") {
            if (useEmbeddedApi()) {
                withContext(Dispatchers.IO) {
                    try {
                        NetWorkResult.Success(withEmbeddedClient { client ->
                            val query = ForumQuery.album(comicId.toString())
                                .mode(ForumMode.ALL)
                                .page(page)
                                .build()
                            val commentList = client.getComments(query)
                            CommentListResponse(
                                list = commentList.list.map { it.toCommentListItem() },
                                total = commentList.total.toString()
                            )
                        })
                    } catch (e: Exception) {
                        NetWorkResult.Error("内置 API 获取评论列表失败：${e.message ?: "未知错误"}")
                    }
                }
            } else {
                safeApiCall {
                    service.getCommentList(
                        page,
                        comicId,
                        "manhua"
                    )
                }
            }
        }
    }

    override suspend fun comment(
        content: String,
        comicId: Int,
        commentId: Int?
    ): NetWorkResult<CommentComicResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        if (commentId != null) {
                            client.replyToComment(comicId.toString(), content, commentId.toString())
                        } else {
                            client.postComment(comicId.toString(), content)
                        }
                    }
                    NetWorkResult.Success(
                        CommentComicResponse(
                            msg = "success",
                            status = "ok",
                            aid = comicId,
                            cid = 0,
                            spoiler = "0"
                        )
                    )
                } catch (e: Exception) {
                    NetWorkResult.Error("内置 API 评论失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.comment(
                content,
                comicId,
                commentId ?: 0,
            )
        }
    }

    override suspend fun likeComment(commentId: Int): NetWorkResult<CommentComicResponse> {
        return safeApiCall {
            service.likeComment(commentId)
        }
    }

    override suspend fun createFavoriteFolder(name: String): NetWorkResult<Unit> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.manageFavoriteFolder(FavoriteFolderType.ADD, "0", name, "")
                    }
                    NetWorkResult.Success(Unit)
                } catch (e: Exception) {
                    logError("ComicRepositoryImpl", "创建收藏夹失败：${e.message}")
                    NetWorkResult.Error("内置API创建收藏夹失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return NetWorkResult.Error("网络API暂不支持收藏夹管理")
    }

    override suspend fun deleteFavoriteFolder(folderId: String): NetWorkResult<Unit> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.manageFavoriteFolder(FavoriteFolderType.DELETE, folderId, "", "")
                    }
                    NetWorkResult.Success(Unit)
                } catch (e: Exception) {
                    logError("ComicRepositoryImpl", "删除收藏夹失败：${e.message}")
                    NetWorkResult.Error("内置API删除收藏夹失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return NetWorkResult.Error("网络API暂不支持收藏夹管理")
    }

    override suspend fun renameFavoriteFolder(folderId: String, newName: String): NetWorkResult<Unit> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.manageFavoriteFolder(FavoriteFolderType.EDIT, folderId, newName, "")
                    }
                    NetWorkResult.Success(Unit)
                } catch (e: Exception) {
                    logError("ComicRepositoryImpl", "重命名收藏夹失败：${e.message}")
                    NetWorkResult.Error("内置API重命名收藏夹失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return NetWorkResult.Error("网络API暂不支持收藏夹管理")
    }

    override suspend fun moveComicToFolder(comicId: Int, folderId: String): NetWorkResult<Unit> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.manageFavoriteFolder(FavoriteFolderType.MOVE, folderId, "", comicId.toString())
                    }
                    NetWorkResult.Success(Unit)
                } catch (e: Exception) {
                    logError("ComicRepositoryImpl", "移动漫画到收藏夹失败：${e.message}")
                    NetWorkResult.Error("内置API移动漫画到收藏夹失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return NetWorkResult.Error("网络API暂不支持收藏夹管理")
    }

    override suspend fun getComicIdsByTag(tagName: String, maxPages: Int): Set<Int> {
        if (tagName.isBlank()) return emptySet()
        return withContext(Dispatchers.IO) {
            try {
                val client = getEmbeddedClient()
                val ids = mutableSetOf<Int>()
                for (page in 1..maxPages.coerceAtLeast(1)) {
                    val query = SearchQuery.Builder()
                        .text(tagName)
                        .mainTag(SearchMainTag.TAG)
                        .page(page)
                        .build()
                    val result = retryNetworkRequest("标签[$tagName]第${page}页") {
                        try {
                            NetWorkResult.Success(client.search(query))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            NetWorkResult.Error("搜索标签失败：${e.message ?: "未知错误"}")
                        }
                    }
                    val searchPage = when (result) {
                        is NetWorkResult.Success -> result.data
                        is NetWorkResult.Error -> {
                            logError("ComicRepositoryImpl", "搜索标签 [$tagName] 第${page}页失败：${result.message}")
                            null
                        }
                    }
                    if (searchPage == null) break
                    val content = searchPage.content().orEmpty()
                    if (content.isEmpty()) break
                    content.forEach { meta ->
                        meta.id().toIntOrNull()?.let { ids += it }
                    }
                    val total = searchPage.totalItems()
                    if (total <= page * 20) break
                    if (page < maxPages) delay(150)
                }
                log("ComicRepositoryImpl", "标签 [$tagName] 获取到 ${ids.size} 个漫画ID")
                ids
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logError("ComicRepositoryImpl", "获取标签 [$tagName] 漫画ID失败：${e.message}")
                emptySet()
            }
        }
    }

    private fun useEmbeddedApi(): Boolean {
        val source = localSettingManager.localSettingState.value.comicApiSource
        return source == COMIC_API_SOURCE_BUILTIN || source == COMIC_API_SOURCE_MIXED
    }

    private fun getEmbeddedClient(): JmApiClient = embeddedClientManager.getClient()

    private fun <T> withEmbeddedClient(
        backgroundTraffic: Boolean = false,
        block: (JmApiClient) -> T,
    ): T {
        val client = getEmbeddedClient()
        return if (backgroundTraffic) {
            embeddedClientManager.withBackgroundTraffic { block(client) }
        } else {
            block(client)
        }
    }

    private suspend fun getComicDetailFromEmbeddedApi(
        id: Int,
        backgroundTraffic: Boolean,
    ): NetWorkResult<ComicDetailResponse> {
        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                NetWorkResult.Success(withEmbeddedClient(backgroundTraffic) { client ->
                    client.getAlbum(id.toString()).toComicDetailResponse()
                })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NetWorkResult.Error("内置 API 获取漫画详情失败：${e.message ?: "未知错误"}")
            }
        }
    }

    private suspend fun getHomeSwiperComicListFromEmbeddedApi(
        onFirstContent: (List<HomeSwiperComicListItemResponse>) -> Unit,
    ): NetWorkResult<List<HomeSwiperComicListItemResponse>> {
        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                val client = getEmbeddedClient()
                coroutineScope {
                    // Home category expansion is background traffic. Keep it to one
                    // active request so recommendation + home work cannot consume
                    // every slot of the shared API gate used by chapter reading.
                    val homeSlots = Semaphore(1)
                    suspend fun loadCategoryPages(buildQuery: (Int) -> SearchQuery): List<HomeSwiperComicListItemResponse.ListItem> {
                        // Home cards are locally paged; one remote page per
                        // category is enough for the first screen. Fetching a
                        // second page for every tab doubled startup API traffic.
                        return (1..1).flatMap { page ->
                            try {
                                homeSlots.withPermit {
                                    currentCoroutineContext().ensureActive()
                                    embeddedClientManager.withBackgroundTraffic {
                                        client.getCategories(buildQuery(page)).content().orEmpty().map { it.toHomeListItem() }
                                    }
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                emptyList()
                            }
                        }.distinctBy { it.id }
                    }
                    // Give weekly/monthly hot lists the first API slots and publish
                    // them as soon as both first pages are ready.
                    val weekHotDeferred = async {
                        try {
                            val items = homeSlots.withPermit {
                                embeddedClientManager.withBackgroundTraffic {
                                    client.getCategories(
                                        SearchQuery.Builder()
                                            .orderBy(OrderBy.MOST_LIKED)
                                            .time(TimeOption.WEEK)
                                            .page(1)
                                            .build()
                                    ).content().orEmpty().map { it.toHomeListItem() }
                                }
                            }
                            if (items.isNotEmpty()) {
                                onFirstContent(
                                    listOf(
                                        HomeSwiperComicListItemResponse(
                                            "builtin_week_hot", "本周热门", "builtin_week_hot", "builtin", "", items
                                        )
                                    )
                                )
                            }
                            items
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logError("ComicRepositoryImpl", "加载本周热门失败：${e.message}")
                            emptyList()
                        }
                    }
                    val monthHotDeferred = async {
                        try {
                            val items = homeSlots.withPermit {
                                embeddedClientManager.withBackgroundTraffic {
                                    client.getCategories(
                                        SearchQuery.Builder()
                                            .orderBy(OrderBy.MOST_LIKED)
                                            .time(TimeOption.MONTH)
                                            .page(1)
                                            .build()
                                    ).content().orEmpty().map { it.toHomeListItem() }
                                }
                            }
                            if (items.isNotEmpty()) {
                                onFirstContent(
                                    listOf(
                                        HomeSwiperComicListItemResponse(
                                            "builtin_month_hot", "本月热门", "builtin_month_hot", "builtin", "", items
                                        )
                                    )
                                )
                            }
                            items
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logError("ComicRepositoryImpl", "加载本月热门失败：${e.message}")
                            emptyList()
                        }
                    }
                    val hotCategories = listOf(
                        HomeSwiperComicListItemResponse(
                            "builtin_week_hot", "本周热门", "builtin_week_hot", "builtin", "",
                            weekHotDeferred.await(),
                        ),
                        HomeSwiperComicListItemResponse(
                            "builtin_month_hot", "本月热门", "builtin_month_hot", "builtin", "",
                            monthHotDeferred.await(),
                        ),
                    ).filter { it.content.isNotEmpty() }

                    // 并发拉取各分类首页数据，单个分类失败不影响其他分类
                    val latestDeferred = async {
                        try {
                            homeSlots.withPermit {
                                embeddedClientManager.withBackgroundTraffic {
                                    client.getLatest(1).content().orEmpty().map { it.toHomeListItem() }
                                }
                            }.also { items ->
                                currentCoroutineContext().ensureActive()
                                if (items.isNotEmpty()) onFirstContent(
                                    hotCategories + HomeSwiperComicListItemResponse(
                                        "builtin_latest", "最新上架", "builtin_latest", "builtin", "", items
                                    ),
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    val randomDeferred = async {
                        try {
                            homeSlots.withPermit {
                                embeddedClientManager.withBackgroundTraffic {
                                    client.getRandomRecommend().orEmpty().map { it.toHomeListItem() }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    val serializationDeferred = async {
                        try {
                            homeSlots.withPermit {
                                embeddedClientManager.withBackgroundTraffic {
                                    client.getSerialization(1).content().orEmpty().map { it.toHomeListItem() }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                    }
                    // 按分类 + 排序维度
                    val doujinDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.DOUJIN).page(page).build() } }
                    val singleDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.SINGLE).page(page).build() } }
                    val shortDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.SHORT).page(page).build() } }
                    val koreanDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.KOREAN).page(page).build() } }
                    val americanDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.AMERICAN).page(page).build() } }
                    val cosplayDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.COSPLAY).page(page).build() } }
                    val image3dDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().category(Category.IMAGE_3D).page(page).build() } }
                    // 按排序维度
                    // 阅读量会长期被长篇连载和韩漫占据，首页的短周期热门改用
                    // 同周期“最多喜欢”，更接近用户主动认可的内容质量。
                    val mostLikedDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().orderBy(OrderBy.MOST_LIKED).time(TimeOption.ALL).page(page).build() } }
                    val mostImagesDeferred = async { loadCategoryPages { page -> SearchQuery.Builder().orderBy(OrderBy.MOST_IMAGES).time(TimeOption.ALL).page(page).build() } }

                    val builtinCategories = listOf(
                        HomeSwiperComicListItemResponse("builtin_latest", "最新上架", "builtin_latest", "builtin", "", latestDeferred.await()),
                        hotCategories.firstOrNull { it.id == "builtin_week_hot" },
                        hotCategories.firstOrNull { it.id == "builtin_month_hot" },
                        HomeSwiperComicListItemResponse("builtin_most_liked", "最多喜欢", "builtin_most_liked", "builtin", "", mostLikedDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_random", "随机推荐", "builtin_random", "builtin", "", randomDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_serialization", "连载系列", "builtin_serialization", "builtin", "", serializationDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_doujin", "同人", "builtin_doujin", "builtin", "", doujinDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_single", "单本", "builtin_single", "builtin", "", singleDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_short", "短篇", "builtin_short", "builtin", "", shortDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_korean", "韩漫", "builtin_korean", "builtin", "", koreanDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_american", "美漫", "builtin_american", "builtin", "", americanDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_cosplay", "Cosplay", "builtin_cosplay", "builtin", "", cosplayDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_3d", "3D", "builtin_3d", "builtin", "", image3dDeferred.await()),
                        HomeSwiperComicListItemResponse("builtin_most_images", "图片最多", "builtin_most_images", "builtin", "", mostImagesDeferred.await()),
                    ).filterNotNull().filter { it.content.isNotEmpty() }

                    val diverseCategory = buildDiverseHomeCategory(builtinCategories)
                    val allCategories = listOfNotNull(diverseCategory) + builtinCategories
                    if (allCategories.isEmpty()) {
                        NetWorkResult.Error("内置 API 未返回首页漫画")
                    } else {
                        NetWorkResult.Success(allCategories)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NetWorkResult.Error("内置 API 获取首页数据失败：${e.message ?: "未知错误"}")
            }
        }
    }

    private suspend fun getComicPicListFromEmbeddedApi(id: Int): NetWorkResult<ComicPicListResponse> {
        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                val client = embeddedClientManager.getClient()
                val chapterId = id.toString()
                val failures = mutableListOf<String>()
                fun <T> load(endpoint: String, request: () -> T): T? {
                    embeddedClientManager.clearLastApiRequestDomain()
                    return try {
                        request()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        val cause = error.cause ?: error
                        failures += "$endpoint host=${embeddedClientManager.lastApiRequestDomain()} " +
                            "${cause.javaClass.simpleName}: ${cause.message.orEmpty().take(240)}"
                        null
                    }
                }
                val photo = load("getPhoto") { client.getPhoto(chapterId) }
                val chapterImages = photo?.images().orEmpty()
                fun matchesChapter(images: List<io.github.jukomu.jmcomic.api.model.JmImage>) =
                    images.isNotEmpty() && images.all { it.photoId() == chapterId }

                val matchedPhoto = photo?.takeIf { matchesChapter(chapterImages) }
                val images = if (matchedPhoto != null) {
                    chapterImages
                } else {
                    if (photo != null) failures += "getPhoto 未返回当前章节图片（${chapterImages.size} 张）"
                    currentCoroutineContext().ensureActive()
                    val fallback = load("getComicRead") { client.getComicRead(chapterId).images() }.orEmpty()
                    if (!matchesChapter(fallback)) {
                        failures += "getComicRead 未返回当前章节图片（${fallback.size} 张）"
                        val detail = failures.joinToString("；")
                        logError("ComicRepositoryImpl", "内置章节加载失败 chapterId=$id $detail")
                        return@withContext NetWorkResult.Error(detail)
                    }
                    fallback
                }
                synchronized(imageCache) { imageCache[id] = images }
                NetWorkResult.Success(
                    ComicPicListResponse(
                        list = images.map { fixImageUrl(it.getDownloadUrl()) },
                        __aId = matchedPhoto?.albumId()?.toIntOrNull() ?: id,
                        __scrambleId = matchedPhoto?.scrambleId()?.toIntOrNull()
                            ?: images.firstOrNull()?.scrambleId()?.toIntOrNull() ?: 0,
                        __speed = "0",
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NetWorkResult.Error("内置 API 获取图片列表失败：${e.message ?: "未知错误"}")
            }
        }
    }

    override suspend fun downloadImageBytes(comicId: Int, imageIndex: Int): ByteArray? {
        // Prefer the URL list that created the current reader state. The JmImage
        // cache can belong to an earlier API source or a previous retry.
        val imageUrl = synchronized(imageUrlCache) {
            imageUrlCache[comicId]?.getOrNull(imageIndex)?.let(::fixImageUrl)
        } ?: synchronized(imageCache) {
            imageCache[comicId]?.getOrNull(imageIndex)?.let { fixImageUrl(it.getDownloadUrl()) }
        }
            ?: return null
        return withContext(Dispatchers.IO) {
            for ((candidateIndex, candidateUrl) in imageUrlCandidates(imageUrl).withIndex()) {
                try {
                    logError(
                        "ComicRepositoryImpl",
                        "下载图片 comicId=$comicId index=$imageIndex candidate=$candidateIndex URL=$candidateUrl",
                    )
                    val request = buildImageRequest(candidateUrl)
                    cleanHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            logError(
                                "ComicRepositoryImpl",
                                "下载图片失败 comicId=$comicId index=$imageIndex candidate=$candidateIndex: HTTP ${response.code} URL=$candidateUrl",
                            )
                        } else {
                            val bytes = response.body?.bytes()
                            if (bytes == null || bytes.isEmpty()) {
                                logError(
                                    "ComicRepositoryImpl",
                                    "下载图片返回空内容 comicId=$comicId index=$imageIndex candidate=$candidateIndex URL=$candidateUrl",
                                )
                            } else if (isHtmlImageResponse(response.header("Content-Type"), bytes)) {
                                logError(
                                    "ComicRepositoryImpl",
                                    "下载图片返回网页内容 comicId=$comicId index=$imageIndex candidate=$candidateIndex URL=$candidateUrl",
                                )
                            } else {
                                return@withContext bytes
                            }
                        }
                    }
                } catch (e: Exception) {
                    logError(
                        "ComicRepositoryImpl",
                        "下载图片异常 comicId=$comicId index=$imageIndex candidate=$candidateIndex: ${e.message} URL=$candidateUrl",
                    )
                }
            }
            null
        }
    }

    private fun isHtmlImageResponse(contentType: String?, bytes: ByteArray): Boolean {
        if (contentType?.contains("text/html", ignoreCase = true) == true) return true
        val prefix = String(bytes, 0, minOf(bytes.size, 64), Charsets.UTF_8).trimStart()
        return prefix.startsWith("<!doctype", ignoreCase = true) ||
            prefix.startsWith("<html", ignoreCase = true)
    }

    private suspend fun getComicListFromEmbeddedApi(
        page: Int,
        order: ComicSearchOrderFilter,
        searchContent: String,
        mainTag: Int = SearchMainTag.SITE_SEARCH.value,
        category: ComicRankCategory? = null,
        backgroundTraffic: Boolean = false,
    ): NetWorkResult<ComicListResponse> {
        return withContext(Dispatchers.IO) {
            try {
                currentCoroutineContext().ensureActive()
                NetWorkResult.Success(withEmbeddedClient(backgroundTraffic) { client ->
                    val queryBuilder = SearchQuery.Builder()
                        .text(searchContent)
                        .page(page)
                        .orderBy(order.toEmbeddedOrderBy())
                    queryBuilder.time(order.period?.toEmbeddedTimeOption() ?: TimeOption.ALL)
                    val result = if (category != null) {
                        queryBuilder.category(category.toEmbeddedCategory())
                        client.getCategories(queryBuilder.build())
                    } else {
                        if (mainTag == SearchMainTag.TAG.value) {
                            queryBuilder.mainTag(SearchMainTag.TAG)
                        }
                        client.search(queryBuilder.build())
                    }
                    result.toComicListResponse(searchContent)
                })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                NetWorkResult.Error("内置 API 搜索漫画失败：${e.message ?: "未知错误"}")
            }
        }
    }

    private suspend fun getComicCategoryRankListFromEmbeddedApi(
        page: Int,
        category: ComicRankCategory,
        period: ComicRankPeriod,
    ): NetWorkResult<ComicListResponse> = withContext(Dispatchers.IO) {
        try {
            currentCoroutineContext().ensureActive()
            NetWorkResult.Success(withEmbeddedClient { client ->
                val query = SearchQuery.Builder()
                    .category(category.toEmbeddedCategory())
                    .orderBy(OrderBy.MOST_VIEWED)
                    .time(period.toEmbeddedTimeOption())
                    .page(page)
                    .build()
                client.getCategories(query).toComicListResponse(category.label)
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            NetWorkResult.Error("内置 API 获取分类排行失败：${e.message ?: "未知错误"}")
        }
    }

    private fun ComicRankPeriod.toEmbeddedTimeOption(): TimeOption = when (this) {
        ComicRankPeriod.DAY -> TimeOption.TODAY
        ComicRankPeriod.WEEK -> TimeOption.WEEK
        ComicRankPeriod.MONTH -> TimeOption.MONTH
    }

    private fun ComicRankCategory.toEmbeddedCategory(): Category = when (this) {
        ComicRankCategory.DOUJIN -> Category.DOUJIN
        ComicRankCategory.SINGLE -> Category.SINGLE
        ComicRankCategory.SHORT -> Category.SHORT
        ComicRankCategory.OTHER -> Category.OTHER
        ComicRankCategory.KOREAN -> Category.KOREAN
        ComicRankCategory.AMERICAN -> Category.AMERICAN
        ComicRankCategory.COSPLAY -> Category.COSPLAY
        ComicRankCategory.IMAGE_3D -> Category.IMAGE_3D
    }

    private fun ComicSearchOrderFilter.toEmbeddedOrderBy(): OrderBy {
        return when (this) {
            ComicSearchOrderFilter.NEWEST -> OrderBy.LATEST
            ComicSearchOrderFilter.DAY_RANK,
            ComicSearchOrderFilter.WEEK_RANK,
            ComicSearchOrderFilter.MONTH_RANK,
            ComicSearchOrderFilter.MOST_VIEW_COUNT -> OrderBy.MOST_VIEWED
            ComicSearchOrderFilter.MOST_PIC_COUNT -> OrderBy.MOST_IMAGES
            ComicSearchOrderFilter.MOST_LIKE_COUNT -> OrderBy.MOST_LIKED
        }
    }

    private fun JmAlbum.toComicDetailResponse(): ComicDetailResponse {
        return ComicDetailResponse(
            id = id().toIntOrNull() ?: 0,
            name = title().orEmpty(),
            description = description().orEmpty(),
            author = authors().orEmpty(),
            total_views = views().toDisplayCount(),
            likes = likes().toDisplayCount(),
            comment_total = commentCount(),
            tags = tags().orEmpty(),
            actors = actors().orEmpty(),
            works = works().orEmpty(),
            is_favorite = isFavorite,
            liked = liked(),
            related_list = relatedAlbums().orEmpty().map {
                ComicDetailRelatedListItemResponse(
                    id = it.id().orEmpty(),
                    name = it.title().orEmpty(),
                    author = it.authors().orEmpty().firstOrNull().orEmpty(),
                    image = it.image().orEmpty()
                )
            },
            series = photoMetas().orEmpty().map {
                ComicDetailSeriesListItemResponse(
                    id = it.id().orEmpty(),
                    name = it.title().orEmpty(),
                    sort = it.sortOrder().toString()
                )
            },
            series_id = seriesId().orEmpty(),
            price = price().orEmpty(),
            purchased = purchased().equals("true", ignoreCase = true),
            image = image().orEmpty(),
        )
    }

    private fun JmSearchPage.toComicListResponse(searchContent: String): ComicListResponse {
        return ComicListResponse(
            search_query = searchContent,
            total = totalItems().toString(),
            redirect_aid = null,
            content = content().orEmpty().map { it.toContentListItem() }
        )
    }

    private fun JmAlbumMeta.toContentListItem(): ComicListResponse.ContentListItem {
        return ComicListResponse.ContentListItem(
            id = id().orEmpty(),
            author = authors().orEmpty().firstOrNull().orEmpty(),
            description = description(),
            name = title().orEmpty(),
            image = image().orEmpty(),
            category = category().toContentCategory(),
            category_sub = subCategory().toContentCategory(),
            liked = false,
            is_favorite = false,
            update_at = 0,
            tags = tags().orEmpty().takeIf { it.isNotEmpty() }
        )
    }

    private fun JmAlbumMeta.toHomeListItem(): HomeSwiperComicListItemResponse.ListItem {
        return HomeSwiperComicListItemResponse.ListItem(
            id = id().orEmpty(),
            author = authors().orEmpty().firstOrNull().orEmpty(),
            description = description(),
            name = title().orEmpty(),
            image = image().orEmpty(),
            category = category().toHomeCategory(),
            category_sub = subCategory().toHomeCategory(),
            liked = false,
            is_favorite = false,
            update_at = 0,
            tags = tags().orEmpty().takeIf { it.isNotEmpty() }
        )
    }

    private fun JmCategoryMeta?.toContentCategory(): ComicListResponse.ContentListItem.Category {
        return ComicListResponse.ContentListItem.Category(
            id = this?.id(),
            title = this?.title()
        )
    }

    private fun JmCategoryMeta?.toHomeCategory(): HomeSwiperComicListItemResponse.ListItem.Category {
        return HomeSwiperComicListItemResponse.ListItem.Category(
            id = this?.id(),
            title = this?.title()
        )
    }

    private fun JmComment.toCommentListItem(): CommentListResponse.ListItem {
        return CommentListResponse.ListItem(
            AID = null,
            BID = commentId(),
            CID = commentId(),
            UID = userId(),
            username = username(),
            nickname = nickname(),
            likes = likes.toString(),
            gender = gender(),
            update_at = updateAt(),
            addtime = postDate(),
            parent_CID = parentCommentId(),
            name = nickname(),
            content = content(),
            photo = photo() ?: "",
            spoiler = if (spoiler()) "1" else "0",
            replys = replys().orEmpty().map { it.toCommentListItem() }
        )
    }

    private fun String?.toDisplayCount(): Int {
        val text = this?.trim().orEmpty()
        if (text.isBlank()) return 0
        val multiplier = when {
            text.endsWith("K", ignoreCase = true) -> 1_000
            text.endsWith("M", ignoreCase = true) -> 1_000_000
            else -> 1
        }
        val numeric = if (multiplier == 1) text else text.dropLast(1)
        return (numeric.toDoubleOrNull()?.times(multiplier)
            ?: text.filter(Char::isDigit).toDoubleOrNull()
            ?: 0.0).toInt()
    }
}
