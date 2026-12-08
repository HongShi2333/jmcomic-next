# 云端观看历史与 JMComic Java SDK 1.1.13

## 读取流程

1. 用异步工厂初始化 API 客户端。等待初始化成功后，在同一个客户端上执行 `login(username, password)`，由客户端保留账户会话。Android 调用放在后台线程。JM Mobile 使用共享内置客户端，并由应用接管线路选择和 Android 5 的 Java 兼容处理。  
   [JmClient 文档](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/docs/sources/api/jmclient.md) · [Android 接入文档](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/docs/sources/android.md)
2. 从 `getWatchHistory(1)` 开始读取，翻页时依次调用 `getWatchHistory(2)` 等。`JmApiClient` 向 `/watch_list` 发起 GET 请求，查询参数为 `page`。客户端为请求签名并解密响应，然后从 `data.list` 提取 `JmAlbumMeta`。返回类型只包含记录列表，原始响应中的 `total` 和其他分页信息不会随方法返回。  
   [JmClient 接口](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-api/src/main/java/io/github/jukomu/jmcomic/api/client/JmClient.java#L269) · [JmApiClient 实现](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-core/src/main/java/io/github/jukomu/jmcomic/core/client/impl/JmApiClient.java#L720) · [ApiParser 实现](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-core/src/main/java/io/github/jukomu/jmcomic/core/parser/ApiParser.java#L551)
3. HTML 客户端读取已登录账户的 `/user/{username}/favorite/watchlist`，从 `form#watch_form` 提取作品编号和标题。1.1.13 的实现明确忽略 `page` 参数，适合对照网页端返回的记录。使用网页版时需要自己的登录会话。  
   [JmHtmlClient 实现](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-core/src/main/java/io/github/jukomu/jmcomic/core/client/impl/JmHtmlClient.java#L554) · [HtmlParser 实现](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-core/src/main/java/io/github/jukomu/jmcomic/core/parser/HtmlParser.java#L608)

## MuMu 账户实测

2026 年 12 月 7 日，已登录账户在两个不同页码上收到以下响应。应用日志核对了 HTTP 最终 URL 和解密后的原始数据。

| 请求 | HTTP 状态 | 最终 `page` | 原始 `data.total` | 原始 `data.list` |
| --- | --- | --- | --- | --- |
| `GET /watch_list?page=1` | 200 | 1 | 19 | 19 条 |
| `GET /watch_list?page=2` | 200 | 2 | 19 | 与第一页相同的 19 条 |

三条现用线路均出现重复，复测时另有一次 HTTP 500。成功响应的 `CF-Cache-Status` 为 `DYNAMIC`，原始数据无响应页码，也没有其他数组字段提供下一批记录。`total=19` 是接口报告的值，账号实际保存的历史总数仍待确认。

应用配置的线路和 1.1.13 源码内的默认线路只部分重合。补充 SDK 默认线路后，`www.cdnutc.club`、`www.cdnutc.cc` 的第 2 批也完整重复了第 1 批，`www.cdnutc.me` 返回 HTTP 500。SDK 的网页版入口使用单独的网页会话，测试环境访问网页登录入口超时。  
[SDK 默认线路](https://github.com/JUKOMU/JMComic-Api-Java/blob/v1.1.13/jmcomic-core/src/main/java/io/github/jukomu/jmcomic/core/constant/JmConstants.java)

## 当前应用行为

按已确认的观看历史接口范围，手机端只读取账号云端提供的最近一批记录，通常至多 20 条。打开页面时请求 `GET /watch_list?page=1`，页面用一个滚动列表展示。界面已移除分页、下拉刷新和重试入口。删除云端记录后会重新读取首批。

此前在 MuMu 比较过带分页器与无分页器的版本。同一账号首次获得 19 条，服务器对第 2 批返回了相同记录，多条线路偶发 HTTP 500。前面的表格保留该次排查结果。
