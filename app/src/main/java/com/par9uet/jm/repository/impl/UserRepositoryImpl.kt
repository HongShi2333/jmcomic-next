package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.CollectComicOrderFilter
import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.TrackingComicPage
import com.par9uet.jm.network.BackgroundApiRequest
import com.par9uet.jm.repository.BaseRepository
import com.par9uet.jm.repository.UserRepository
import com.par9uet.jm.utils.log
import com.par9uet.jm.utils.logError
import com.par9uet.jm.retrofit.model.LoginResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.SignInDataResponse
import com.par9uet.jm.retrofit.model.SignInResponse
import com.par9uet.jm.retrofit.model.UserCollectComicListResponse
import com.par9uet.jm.retrofit.model.UserHistoryComicListResponse
import com.par9uet.jm.retrofit.model.UserHistoryCommentListResponse
import com.par9uet.jm.retrofit.service.UserService
import com.par9uet.jm.storage.CookieStorage
import com.par9uet.jm.storage.UserStorage
import com.par9uet.jm.store.InitManager
import com.par9uet.jm.store.LocalSettingManager
import io.github.jukomu.jmcomic.api.enums.ClientType
import io.github.jukomu.jmcomic.api.model.ForumQuery
import io.github.jukomu.jmcomic.api.model.FavoriteQuery
import io.github.jukomu.jmcomic.api.model.JmAlbumMeta
import io.github.jukomu.jmcomic.api.model.JmCategoryMeta
import io.github.jukomu.jmcomic.api.model.JmComment
import io.github.jukomu.jmcomic.api.model.JmCommentList
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInStatus
import io.github.jukomu.jmcomic.api.model.JmTrackingPage
import io.github.jukomu.jmcomic.api.model.JmUserInfo
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration
import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.net.OkHttpBuilder
import io.github.jukomu.jmcomic.core.parser.ApiParser
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Cookie
import okhttp3.FormBody
import java.io.IOException
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong


class UserRepositoryImpl(
    private val service: UserService,
    private val localSettingManager: LocalSettingManager,
    initManager: InitManager,
    private val cookieStorage: CookieStorage,
    private val embeddedClientManager: EmbeddedClientManager,
    private val userStorage: UserStorage,
) : BaseRepository(initManager), UserRepository {

    private data class FavoritePageCacheEntry(
        val data: UserCollectComicListResponse,
        val expiresAt: Long,
        val hasDetailTags: Boolean,
    )

    // 首页预热、PagingSource 和文件夹列表可能在同一帧触发同一页请求。
    // 用短时缓存 + in-flight 合并，避免重复访问收藏接口，同时不长期持有用户数据。
    private val favoritePageCache = ConcurrentHashMap<String, FavoritePageCacheEntry>()
    private val favoritePageRequests = ConcurrentHashMap<String, CompletableDeferred<NetWorkResult<UserCollectComicListResponse>>>()
    private val favoriteCacheGeneration = AtomicLong(0L)
    private val trackingSessionMutex = Mutex()

    override fun invalidateCollectComicListCache() {
        synchronized(favoritePageCache) {
            favoriteCacheGeneration.incrementAndGet()
            favoritePageCache.clear()
        }
    }

    override suspend fun login(username: String, password: String): NetWorkResult<LoginResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    val userInfo = withEmbeddedClient { client ->
                        client.login(username, password).also { embeddedClientManager.rememberAuthenticatedHost() }
                    }
                    NetWorkResult.Success(userInfo.toLoginResponse())
                } catch (e: Exception) {
                    logError("UserRepositoryImpl", "内置API登录失败 type=${e.javaClass.name}", e)
                    NetWorkResult.Error("内置API登录失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.login(username, password)
        }
    }

    override suspend fun getCollectComicList(
        page: Int,
        order: CollectComicOrderFilter,
        folderId: Int,
        enrichTags: Boolean,
    ): NetWorkResult<UserCollectComicListResponse> =
        getCollectComicListInternal(page, order, folderId, enrichTags, backgroundTraffic = false)

    override suspend fun getBackgroundCollectComicList(
        page: Int,
        order: CollectComicOrderFilter,
        folderId: Int,
        enrichTags: Boolean,
    ): NetWorkResult<UserCollectComicListResponse> =
        getCollectComicListInternal(page, order, folderId, enrichTags, backgroundTraffic = true)

    private suspend fun getCollectComicListInternal(
        page: Int,
        order: CollectComicOrderFilter,
        folderId: Int,
        enrichTags: Boolean,
        backgroundTraffic: Boolean,
    ): NetWorkResult<UserCollectComicListResponse> {
        val cacheKey = favoritePageCacheKey(page, order, folderId)
        val cacheGeneration = synchronized(favoritePageCache) {
            val generation = favoriteCacheGeneration.get()
            favoritePageCache[cacheKey]
                ?.takeIf { entry ->
                    entry.expiresAt > System.currentTimeMillis() &&
                        (!enrichTags || entry.hasDetailTags)
                }
                ?.let { return NetWorkResult.Success(it.data) }
            generation
        }

        val request = CompletableDeferred<NetWorkResult<UserCollectComicListResponse>>()
        val requestKey = "$cacheKey|${if (enrichTags) "details" else "summary"}|" +
            "${if (backgroundTraffic) "background" else "foreground"}|generation=$cacheGeneration"
        val activeRequest = favoritePageRequests.putIfAbsent(requestKey, request)
        if (activeRequest != null) return activeRequest.await()

        return try {
            val result = retryNetworkRequest("收藏漫画", shouldRetry = { !useEmbeddedApi() }) {
                fetchCollectComicList(page, order, folderId, enrichTags, backgroundTraffic)
            }
            if (result is NetWorkResult.Success) {
                synchronized(favoritePageCache) {
                    if (favoriteCacheGeneration.get() == cacheGeneration) {
                        val oldEntry = favoritePageCache[cacheKey]
                        if (enrichTags || oldEntry?.hasDetailTags != true) {
                            favoritePageCache[cacheKey] = FavoritePageCacheEntry(
                                data = result.data,
                                expiresAt = System.currentTimeMillis() + if (enrichTags) {
                                    FAVORITE_PAGE_DETAIL_CACHE_TTL_MS
                                } else {
                                    FAVORITE_PAGE_CACHE_TTL_MS
                                },
                                hasDetailTags = enrichTags,
                            )
                        }
                    }
                }
            }
            request.complete(result)
            result
        } catch (error: Throwable) {
            request.completeExceptionally(error)
            throw error
        } finally {
            favoritePageRequests.remove(requestKey, request)
        }
    }

    override suspend fun getTrackingComicList(page: Int): NetWorkResult<TrackingComicPage> =
        getTrackingComicListInternal(page, backgroundTraffic = false)

    override suspend fun getBackgroundTrackingComicList(page: Int): NetWorkResult<TrackingComicPage> =
        getTrackingComicListInternal(page, backgroundTraffic = true)

    private suspend fun getTrackingComicListInternal(
        page: Int,
        backgroundTraffic: Boolean,
    ): NetWorkResult<TrackingComicPage> =
        trackingRequest("加载连载追踪", comicId = null) { client ->
            val (_, trackingPage) = findTrackingSession(client, endpoint = "album_tracking") {
                if (backgroundTraffic) {
                    embeddedClientManager.withBackgroundTraffic { readTrackingPage(page) }
                } else readTrackingPage(page)
            }
            val comics = trackingPage.item().orEmpty().mapNotNull { item ->
                val comicId = item.id().toIntOrNull() ?: return@mapNotNull null
                com.par9uet.jm.data.models.Comic.create(
                    id = comicId,
                    name = item.name().orEmpty(),
                    authorList = emptyList(),
                    coverUrl = item.image().orEmpty(),
                ).copy(supportsTracking = true, isTracking = true)
            }
            TrackingComicPage(total = trackingPage.totalCnt()?.filter(Char::isDigit)?.toIntOrNull(), list = comics)
        }

    override suspend fun getComicTrackingStatus(comicId: Int): NetWorkResult<Boolean> =
        trackingRequest("读取追踪状态", comicId) { client ->
            findTrackingSession(client, "album_sertracking") { readTrackingStatus(comicId) }.second
        }

    override suspend fun setComicTracking(comicId: Int, tracking: Boolean): NetWorkResult<Boolean> =
        changeTracking(comicId, tracking)

    override suspend fun toggleComicTracking(comicId: Int): NetWorkResult<Boolean> =
        changeTracking(comicId, target = null)

    private suspend fun changeTracking(comicId: Int, target: Boolean?): NetWorkResult<Boolean> =
        trackingRequest("更改追踪状态", comicId) { client ->
            val (host, current) = findTrackingSession(client, "album_sertracking") { readTrackingStatus(comicId) }
            val desired = target ?: !current
            if (current == desired) return@trackingRequest current
            currentCoroutineContext().ensureActive()

            var postError: Exception? = null
            try {
                embeddedClientManager.withTrackingHost(host) {
                    embeddedClientManager.accountRequest(
                        "album_sertracking",
                        form = FormBody.Builder().add("id", comicId.toString()).build(),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                postError = error
            }
            // The server toggles state. Verify even after a failed response,
            // since the change may have been applied before the connection ended.
            val verified = try {
                readTrackingSession(client, host) { readTrackingStatus(comicId) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                throw postError ?: error
            }
            if (verified != desired) throw postError ?: IllegalStateException("服务器未确认追踪状态变更")
            verified
        }

    private fun readTrackingPage(page: Int): JmTrackingPage {
        val payload = embeddedClientManager.accountRequest(
            "album_tracking",
            form = FormBody.Builder().add("page", page.toString()).build(),
        )
        return ApiParser.parseTrackingPage(payload.listData("item", emptyCount = "totalCnt").toString())
    }

    private fun readTrackingStatus(comicId: Int): Boolean {
        return try {
            embeddedClientManager.accountRequest("album_sertracking", query = "id" to comicId.toString()).trackingStatus()
        } catch (error: AccountPayloadException) {
            // Some lines acknowledge the request without returning a status.
            // The signed-in tracking list can still verify membership.
            log("UserRepositoryImpl", "追踪状态响应需用列表确认 host=${embeddedClientManager.lastApiRequestDomain()} comicId=$comicId")
            val seen = mutableSetOf<String>()
            for (page in 1..MAX_TRACKING_STATUS_PAGES) {
                val result = readTrackingPage(page)
                val ids = result.item().orEmpty().mapNotNull { it.id() }
                if (ids.any { it.toIntOrNull() == comicId }) return true
                if (ids.isEmpty()) return false
                val previousSize = seen.size
                seen.addAll(ids)
                if (seen.size == previousSize) throw error
                val total = result.totalCnt()?.filter(Char::isDigit)?.toIntOrNull()
                if (total != null && total > 0 && seen.size >= total) return false
            }
            throw error
        }
    }

    private suspend fun <T> trackingRequest(
        stage: String,
        comicId: Int?,
        action: suspend (JmApiClient) -> T,
    ): NetWorkResult<T> = withContext(Dispatchers.IO) {
        trackingSessionMutex.withLock {
            try {
                currentCoroutineContext().ensureActive()
                embeddedClientManager.clearLastApiRequestDomain()
                NetWorkResult.Success(action(embeddedClientManager.getClient()))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                trackingApiFailure(stage, comicId, error)
            }
        }
    }

    private suspend fun <T> findTrackingSession(
        client: JmApiClient,
        endpoint: String,
        hosts: List<String> = embeddedClientManager.trackingHosts(endpoint),
        read: () -> T,
    ): Pair<String, T> {
        var lastFailure: Exception? = null
        var authFailure: Exception? = null
        // Only reads can try multiple lines. Once a toggle is sent, its
        // verification stays on the same line and never repeats the write.
        for (host in hosts) {
            currentCoroutineContext().ensureActive()
            try {
                return host to readTrackingSession(client, host, read)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (error.isTrackingAuthFailure()) {
                    if (endpoint != JmConstants.API_HISTORY_LIST) throw error
                    authFailure = error
                    continue
                }
                val causes = generateSequence<Throwable>(error) { it.cause }.take(5).toList()
                val decodeFailed = causes.any {
                    it is AccountPayloadException || it.message.orEmpty().contains("decrypt", ignoreCase = true)
                }
                if (decodeFailed) embeddedClientManager.reportTrackingDecodeFailure(host, endpoint)
                val historyServiceFailure = endpoint == JmConstants.API_HISTORY_LIST && error is AccountApiException
                if (!decodeFailed && !historyServiceFailure && causes.none { it is IOException }) throw error
                lastFailure = error
            }
        }
        throw lastFailure ?: authFailure ?: IOException("没有可用的账户接口地址 ($endpoint)")
    }

    private fun <T> readTrackingSession(client: JmApiClient, host: String, read: () -> T): T =
        embeddedClientManager.withTrackingHost(host) {
            try {
                read()
            } catch (error: Exception) {
                if (!error.isTrackingAuthFailure()) throw error
                val user = userStorage.get()
                if (user.id <= 0 || user.username.isBlank() || user.password.isBlank()) throw error
                val session = client.login(user.username, user.password)
                if (session.uid.toIntOrNull() != user.id) throw error
                embeddedClientManager.rememberAuthenticatedHost()
                read()
            }
        }

    private fun Throwable.isTrackingAuthFailure(): Boolean = generateSequence(this) { it.cause }
        .take(5).any { error ->
            if (error is AccountApiException) return@any error.loginRequired
            val detail = error.message.orEmpty()
            Regex("""\b401\b""").containsMatchIn(detail) ||
                listOf("尚未登入", "请先登录", "請先登入", "未登录").any { it in detail }
        }

    private fun trackingApiFailure(stage: String, comicId: Int?, error: Exception): NetWorkResult.Error {
        val expired = error.isTrackingAuthFailure()
        val cause = generateSequence<Throwable>(error) { it.cause }.take(5).last()
        val detail = (error as? AccountPayloadException)?.message
            ?: (error as? AccountApiException)?.status?.let { "账户响应状态 $it" }
        logError(
            "UserRepositoryImpl",
            "连载追踪失败 stage=$stage comicId=$comicId host=${embeddedClientManager.lastApiRequestDomain()} " +
                "exception=${error.javaClass.simpleName} cause=${cause.javaClass.simpleName} unauthorized=$expired " +
                "detail=${detail ?: "-"}",
            error,
        )
        return if (expired) NetWorkResult.Error("连载追踪登录已失效，请重新登录后重试", 401)
        else NetWorkResult.Error("$stage 失败，请稍后重试")
    }

    private suspend fun fetchCollectComicList(
        page: Int,
        order: CollectComicOrderFilter,
        folderId: Int,
        enrichTags: Boolean,
        backgroundTraffic: Boolean,
    ): NetWorkResult<UserCollectComicListResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    currentCoroutineContext().ensureActive()
                    val client = embeddedClientManager.getClient()
                    val query = FavoriteQuery.Builder()
                        .folderId(folderId)
                        .page(page)
                        .build()
                    val favPage = embeddedClientManager.withFavoriteOrder(order.value) {
                        if (backgroundTraffic) {
                            embeddedClientManager.withBackgroundTraffic { client.getFavorites(query) }
                        } else {
                            client.getFavorites(query)
                        }
                    }
                    val metas = favPage.content().orEmpty()
                    // 首次列表请求只使用收藏接口元数据，保证列表和封面可以先展示。
                    // 预加载流程在封面完成后会再次以 enrichTags=true 补齐详情标签。
                    val listWithTags = if (enrichTags) {
                        coroutineScope {
                            metas.chunked(ALBUM_TAG_CONCURRENCY).flatMap { batch ->
                                batch.map { meta ->
                                    async {
                                        meta to withTimeoutOrNull(ALBUM_TAG_TIMEOUT_MS) {
                                            try {
                                                if (backgroundTraffic) {
                                                    embeddedClientManager.withBackgroundTraffic {
                                                        client.getAlbum(meta.id().orEmpty())
                                                    }
                                                } else {
                                                    client.getAlbum(meta.id().orEmpty())
                                                }
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (_: Exception) {
                                                null
                                            }
                                        }
                                    }
                                }.map { it.await() }
                            }
                        }.map { (meta, album) ->
                                meta.toListItem(
                                    fullTags = album?.tags().orEmpty().ifEmpty { meta.tags().orEmpty() },
                                    roles = album?.actors().orEmpty(),
                                    works = album?.works().orEmpty(),
                                )
                        }
                    } else {
                        metas.map { it.toListItem() }
                    }
                    NetWorkResult.Success(
                        UserCollectComicListResponse(
                            count = favPage.totalItems(),
                            folder_list = favPage.folderList(),
                            list = listWithTags,
                            total = favPage.totalItems()
                        )
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    NetWorkResult.Error("内置API获取收藏列表失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            if (backgroundTraffic) {
                service.getBackgroundCollectComicList(
                    page = page,
                    order = order.value,
                    folderId = folderId,
                    backgroundRequest = BackgroundApiRequest(),
                )
            } else {
                service.getCollectComicList(page, order.value, folderId)
            }
        }
    }

    private fun favoritePageCacheKey(
        page: Int,
        order: CollectComicOrderFilter,
        folderId: Int,
    ): String {
        val source = if (useEmbeddedApi()) "embedded" else "network"
        val sessionFingerprint = cookieStorage.get()
            .joinToString("|") { "${it.domain}:${it.path}:${it.name}=${it.value}" }
            .hashCode()
        return "$source|$page|${order.value}|$folderId|$sessionFingerprint"
    }

    private companion object {
        const val ALBUM_TAG_CONCURRENCY = 2
        const val ALBUM_TAG_TIMEOUT_MS = 4_000L
        const val FAVORITE_PAGE_CACHE_TTL_MS = 5_000L
        const val FAVORITE_PAGE_DETAIL_CACHE_TTL_MS = 120_000L
        const val MAX_TRACKING_STATUS_PAGES = 6
    }

    override suspend fun getHistoryComicList(): NetWorkResult<UserHistoryComicListResponse> {
        if (!useEmbeddedApi()) return safeApiCall { service.getHistoryComicList(1) }
        return withContext(Dispatchers.IO) {
            val endpoint = JmConstants.API_HISTORY_LIST
            try {
                val client = embeddedClientManager.getClient()
                val (_, result) = trackingSessionMutex.withLock {
                    findTrackingSession(client, endpoint, embeddedClientManager.historyHosts()) {
                        val payload = embeddedClientManager.accountRequest(endpoint, "page" to "1").historyData()
                        val albums = try {
                            ApiParser.parseHistoryList(payload.toString())
                        } catch (error: RuntimeException) {
                            throw AccountPayloadException("观看历史列表解析失败", error)
                        }
                        UserHistoryComicListResponse(
                            list = albums.map { it.toHistoryListItem() },
                            total = payload.get("total").integerValue() ?: -1,
                        )
                    }
                }
                NetWorkResult.Success(result)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                logError("UserRepositoryImpl", "读取云端观看历史失败", error)
                if (error.isTrackingAuthFailure()) {
                    NetWorkResult.Error("观看历史登录已失效，请重新登录", 401)
                } else {
                    NetWorkResult.Error("观看历史加载失败")
                }
            }
        }
    }

    override suspend fun deleteHistoryComic(id: Int): NetWorkResult<Unit> {
        return withContext(Dispatchers.IO) {
            try {
                withEmbeddedClient { client ->
                    client.deleteWatchHistory(id.toString())
                }
                NetWorkResult.Success(Unit)
            } catch (e: Exception) {
                logError("UserRepositoryImpl", "删除历史记录 id=$id 失败: ${e.message}")
                NetWorkResult.Error("删除历史记录失败：${e.message ?: "未知错误"}")
            }
        }
    }

    override suspend fun getHistoryCommentList(
        page: Int,
        userId: Int
    ): NetWorkResult<UserHistoryCommentListResponse> {
        return retryNetworkRequest("评论历史") {
            if (useEmbeddedApi()) {
                withContext(Dispatchers.IO) {
                    try {
                        currentCoroutineContext().ensureActive()
                        NetWorkResult.Success(withEmbeddedClient { client ->
                            val query = ForumQuery.user(userId.toString())
                                .page(page)
                                .build()
                            val commentList = client.getComments(query)
                            UserHistoryCommentListResponse(
                                list = commentList.list.map { it.toHistoryCommentListItem() },
                                total = commentList.total
                            )
                        })
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        NetWorkResult.Error("内置API获取评论历史失败：${e.message ?: "未知错误"}")
                    }
                }
            } else {
                safeApiCall {
                    service.getCommentList(page, userId)
                }
            }
        }
    }

    override suspend fun getSignData(userId: Int): NetWorkResult<SignInDataResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    NetWorkResult.Success(withEmbeddedClient { client ->
                        val status = client.getDailyCheckInStatus(userId.toString())
                        status.toSignInDataResponse()
                    })
                } catch (e: Exception) {
                    NetWorkResult.Error("内置API获取签到数据失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.getSignInData(userId)
        }
    }

    override suspend fun signIn(userId: Int, dailyId: Int): NetWorkResult<SignInResponse> {
        if (useEmbeddedApi()) {
            return withContext(Dispatchers.IO) {
                try {
                    withEmbeddedClient { client ->
                        client.doDailyCheckin(userId.toString(), dailyId.toString())
                    }
                    NetWorkResult.Success(SignInResponse(msg = "签到成功"))
                } catch (e: Exception) {
                    NetWorkResult.Error("内置API签到失败：${e.message ?: "未知错误"}")
                }
            }
        }
        return safeApiCall {
            service.signIn(userId, dailyId)
        }
    }

    private fun useEmbeddedApi(): Boolean {
        val source = localSettingManager.localSettingState.value.comicApiSource
        return source == COMIC_API_SOURCE_BUILTIN || source == COMIC_API_SOURCE_MIXED
    }

    private fun <T> withEmbeddedClient(block: (JmApiClient) -> T): T {
        return block(embeddedClientManager.getClient())
    }

    private fun JmComment.toHistoryCommentListItem(): UserHistoryCommentListResponse.ListItem {
        return UserHistoryCommentListResponse.ListItem(
            AID = aid(),
            BID = bid(),
            CID = commentId(),
            UID = userId(),
            username = username(),
            nickname = nickname(),
            likes = likes().toString(),
            gender = gender(),
            update_at = updateAt(),
            addtime = postDate(),
            parent_CID = parentCommentId(),
            name = name(),
            content = content(),
            photo = photo() ?: "",
            spoiler = if (spoiler()) "1" else "0",
            replys = replys()?.map { it.toHistoryCommentListItem() }
        )
    }

    private fun JmAlbumMeta.toListItem(
        fullTags: List<String> = tags().orEmpty(),
        roles: List<String> = emptyList(),
        works: List<String> = emptyList(),
    ): UserCollectComicListResponse.ListItem {
        return UserCollectComicListResponse.ListItem(
            id = id().orEmpty(),
            author = authors().orEmpty().firstOrNull().orEmpty(),
            description = description(),
            name = title().orEmpty(),
            image = image().orEmpty(),
            category = category().toCollectCategory(),
            category_sub = subCategory().toCollectCategory(),
            tags = if (fullTags.isEmpty()) null else fullTags,
            actors = roles.ifEmpty { null },
            works = works.ifEmpty { null },
        )
    }

    private fun JmAlbumMeta.toHistoryListItem(): UserHistoryComicListResponse.ListItem {
        return UserHistoryComicListResponse.ListItem(
            id = id().orEmpty(),
            author = authors().orEmpty().firstOrNull().orEmpty(),
            description = description(),
            name = title().orEmpty(),
            image = image().orEmpty(),
            category = category().toHistoryCategory(),
            category_sub = subCategory().toHistoryCategory()
        )
    }

    private fun JmCategoryMeta?.toHistoryCategory(): UserHistoryComicListResponse.ListItem.Category {
        return UserHistoryComicListResponse.ListItem.Category(
            id = this?.id(),
            title = this?.title()
        )
    }

    private fun JmCategoryMeta?.toCollectCategory(): UserCollectComicListResponse.ListItem.Category {
        return UserCollectComicListResponse.ListItem.Category(
            id = this?.id(),
            title = this?.title()
        )
    }

    private fun JmUserInfo.toLoginResponse(): LoginResponse {
        return LoginResponse(
            uid = uid.toIntOrNull() ?: 0,
            username = username,
            email = email,
            photo = avatarUrl,
            coin = coin.toString(),
            album_favorites = albumFavorites,
            level_name = levelName,
            level = level,
            nextLevelExp = nextLevelExp.toInt(),
            exp = currentExp.toInt(),
            expPercent = expPercent,
            album_favorites_max = maxAlbumFavorites,
        )
    }

    private fun JmDailyCheckInStatus.toSignInDataResponse(): SignInDataResponse {
        return SignInDataResponse(
            daily_id = dailyId,
            three_days_coin = threeDaysCoin,
            three_days_exp = threeDaysExp,
            seven_days_coin = sevenDaysCoin,
            seven_days_exp = sevenDaysExp,
            event_name = eventName,
            background_pc = backgroundPc,
            background_phone = backgroundPhone,
            currentProgress = currentProgress,
            record = record.map { week ->
                week.map { item ->
                    SignInDataResponse.RecordItem(
                        date = item.date,
                        signed = item.signed ?: false,
                        bonus = item.bonus,
                    )
                }
            }
        )
    }
}
