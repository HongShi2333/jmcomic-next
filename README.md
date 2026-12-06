<div align="center">

<img src="app/src/main/res/mipmap-hdpi/logo_round.webp" alt="JMcomic Next" width="120" />

# JMcomic Next

用 Jetpack Compose 重写的 JM 漫画客户端 · 手机端 + Wear OS 手表端

[![Android 6.0+](https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin 2.3.20](https://img.shields.io/badge/Kotlin-2.3.20-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-green)](LICENSE)
[![Release](https://img.shields.io/github/v/release/FrandreJoestar/jmcomic-next?display_name=tag&sort=semver)](https://github.com/FrandreJoestar/jmcomic-next/releases)

[下载最新 Release](https://github.com/FrandreJoestar/jmcomic-next/releases/latest)

</div>

> [!WARNING]
> 本项目包含 NSFW 内容。请根据自身情况与当地法律法规谨慎使用。

JMcomic Next 是一个 Android 漫画客户端，界面使用 Kotlin、Jetpack Compose 与 Material 3 实现。本仓库是 [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next) 的二次修改版本，并在此基础上继续维护。

- 手机端 `:app`（Android 6.0+）与手表端 `:jm-mobile-clock`（Wear OS，Android 7.1+）是两个独立可安装应用。
- 数据流按 `Service / DAO / Storage → Repository → ViewModel → StateFlow → Composable` 分层，UI 层不直接请求数据。

## 二改声明与仓库关系

| 仓库 | 角色 |
| --- | --- |
| [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next) | 上游基础仓库，本仓库从它二次开发而来 |
| [FrandreJoestar/jmcomic-next](https://github.com/FrandreJoestar/jmcomic-next) | 当前维护的仓库，提交、Issue、PR 与 Releases 都在这里 |
| [Dedicatus546/jm-mobile](https://github.com/Dedicatus546/jm-mobile) | 更早的原始项目，Compose 版客户端的最初来源 |
| [JUKOMU/JMComic-Api-Java](https://github.com/JUKOMU/JMComic-Api-Java) | 默认内置数据源 |

本仓库不代表上游官方，也不以上游名义发布。如果问题来自上游原有实现，建议优先向上游反馈；本仓库仅维护自身新增和修改的部分。

本仓库在上游基础上主要修改：

- 重构阅读器菜单，将阅读模式、亮度、设置拆分为独立面板，并完善页码与滑块交互。
- 支持跨章节连续阅读，可在同一页面流中前后滑动切换章节。
- 新增纯本地收藏夹，并与在线收藏一起在「我的收藏」中展示。
- 适配 JMComic-Api v1.1.13，修复内置客户端初始化、登录预加载与默认 API 线路。
- 新增 GitHub Actions 自动构建与 Release 发布流程。

## 截图

| 首页 | 详情（日间） | 详情（夜间） | 搜索 |
| :---: | :---: | :---: | :---: |
| <a href="readme-assets/首页.jpg"><img src="readme-assets/首页.jpg" width="180" /></a> | <a href="readme-assets/详情（日间模式）.jpg"><img src="readme-assets/详情（日间模式）.jpg" width="180" /></a> | <a href="readme-assets/详情（夜间模式）.jpg"><img src="readme-assets/详情（夜间模式）.jpg" width="180" /></a> | <a href="readme-assets/搜索1.jpg"><img src="readme-assets/搜索1.jpg" width="180" /></a> |

| 搜索结果 | 每周必看 | 签到 | 个人中心 |
| :---: | :---: | :---: | :---: |
| <a href="readme-assets/搜索2.jpg"><img src="readme-assets/搜索2.jpg" width="180" /></a> | <a href="readme-assets/每周必看.jpg"><img src="readme-assets/每周必看.jpg" width="180" /></a> | <a href="readme-assets/签到.jpg"><img src="readme-assets/签到.jpg" width="180" /></a> | <a href="readme-assets/个人中心.jpg"><img src="readme-assets/个人中心.jpg" width="180" /></a> |

## 功能

### 浏览与发现

- 首页轮播推荐、分类入口与自定义分类排序；网格列数可固定或自适应。
- 推荐来源可选内置推荐、网络推荐或基于账号偏好的个性化推荐。
- 搜索支持关键词、主分类筛选、排序方式与搜索历史。
- 从标签或分类进入日榜 / 周榜 / 月榜。
- 详情页展示封面、作者、标签、章节、评论与相关推荐，支持收藏、点赞与评论回复。
- 每周必看、收藏列表、阅读历史、评论历史。

### 阅读

- 滚动阅读与分页阅读，阅读模式、亮度、设置拆分为独立面板。
- 支持在同一页面流中跨章节连续阅读：上一章、当前章、下一章之间插入过渡页，可双向自由滑动。
- 无限链式加载后续章节，焦点章节自动切换；页码与底部滑块按当前章节复位。
- 页码贴底描边显示，拖动滑块时每页提供震动反馈。
- 按当前页前后范围预解码图片，图片以原始尺寸解码后再做切片还原。
- 记住上次阅读的章节与页码，切换到过渡页时保存上一章阅读记录。

### 收藏

- 在线收藏：使用账号收藏列表，支持收藏夹切换、排序和搜索。
- 本地收藏夹：Room 本地存储，支持多选收藏夹、新建收藏夹与长按移出。
- 收藏弹窗同时展示「在线收藏夹」与「本地收藏夹」：在线单选，本地多选。
- 「我的收藏」页面合并展示在线收藏与本地收藏内容；本地收藏使用独立的本地数据表，不依赖在线收藏接口。

### 下载与缓存

- WorkManager 后台下载，Room 记录进度、状态、封面路径和压缩包路径。
- 下载封面与章节图片后写入本地缓存，支持本地图片目录与 zip 包两种离线阅读来源。
- 已缓存漫画可导出为 PDF。
- 提供缓存完整性检查与缓存清理入口。

### 用户与社区

- 登录、自动登录、签到与用户信息展示。
- 评论列表、发表评论与回复评论。
- 阅读历史与评论历史。

### AI 与个性化

- AI 对话：本地会话管理、流式响应与可选思考块展示。
- 本地设置：API 域名、图片分流、主题模式、阅读模式、预加载数量等。
- 深色模式：支持浅色、深色与跟随系统。
- 应用锁、配色预设、标签排除、DoH、备份恢复、日志查看器与应用内检查更新。

## 技术栈

| 类型 | 使用内容 |
| --- | --- |
| 语言 | Kotlin 2.3.20，JVM 17 |
| UI | Jetpack Compose（BOM 2026.01.00）、Material 3、Material Icons Extended |
| 导航 | AndroidX Navigation Compose 2.9.6 |
| 架构与状态 | ViewModel、StateFlow、Compose State |
| 依赖注入 | Koin 4.2.0 |
| 网络 | Retrofit 3.0.0、OkHttp 4.12.0、Gson |
| 内置数据源 | JMComic-Api-Java v1.1.13 |
| 图片加载 | Coil 2.7.0 |
| 本地数据库 | Room 2.8.4、Room Paging |
| 分页 | Paging 3.4.2 |
| 后台任务 | WorkManager 2.11.1 |
| 日历组件 | Kizitonwose Calendar Compose |
| 构建 | Gradle 9.6.1、AGP 9.1.0、KSP 2.3.4、Gradle Kotlin DSL |

## 项目结构

```text
.
├── app/                          手机端 Android 应用模块（:app）
│   ├── build.gradle.kts          应用构建配置、版本读取与发布签名
│   ├── proguard-rules.pro        Release 混淆规则
│   └── src/main/
│       ├── AndroidManifest.xml   权限、入口 Activity、桌面图标别名
│       ├── java/com/par9uet/jm/  Kotlin 源码
│       └── res/                  图标、主题、字符串等资源
├── jm-mobile-clock/              手表端 Wear OS 模块（:jm-mobile-clock）
├── gradle/libs.versions.toml     依赖与插件版本目录
├── readme-assets/                README 截图
├── .github/workflows/release.yml GitHub Actions 自动构建与发布
├── CHANGELOG                     变更记录
├── LICENSE                       GPL-3.0
├── version.properties            唯一的版本号来源
└── settings.gradle.kts           仓库源与模块声明
```

| 模块 | applicationId | minSdk | 说明 |
| --- | --- | --- | --- |
| `:app` | `jmcomicoi.net` | 23 | 手机端 |
| `:jm-mobile-clock` | `jmcomicoi.net.clock` | 25 | Wear OS 手表端 |

两个模块的 `namespace` 都是 `com.par9uet.jm`。`applicationId` 与 `namespace` 一旦改动，已安装用户将无法覆盖升级，源码与资源引用也会大面积失效，不要修改。

核心源码位于 `app/src/main/java/com/par9uet/jm`：

```text
com.par9uet.jm
├── cache/          缓存目录、封面缓存与下载缓存
├── coil/           Coil ImageLoader 配置
├── data/models/    业务数据模型
├── database/       Room 数据库、DAO、下载任务与本地收藏实体
├── di/             Koin 模块：App / Coil / Comic / Database / Retrofit / User
├── network/        DoH、封面地址解析、时间排行抓取
├── repository/     接口与 impl/，网络与本地数据的唯一入口
├── retrofit/       Service、拦截器、响应转换与响应模型
├── storage/        SharedPreferences 封装与加解密
├── store/          全局状态（用户、设置、下载、更新、初始化）
├── task/           AppInitTask 启动任务接口
├── ui/             Compose 页面、组件、主题、ViewModel、分页源
├── utils/          通用工具、PDF 导出、图片处理与日志
├── worker/         WorkManager 后台任务
├── App.kt          Compose 应用根节点
├── JmApplication.kt Application，启动 Koin 与 WorkManager 注入
└── MainActivity.kt Activity 入口，启用 edge-to-edge 并挂载 Compose
```

## 环境要求

- JDK 17 或更高版本（CI 使用 Temurin 21）。
- Android SDK：`compileSdk 36`、`targetSdk 35`、`minSdk 23`。
- 能识别 AGP 9.1 的 Android Studio，或直接使用命令行构建。
- Gradle Wrapper 已包含在仓库中，请始终使用 `gradlew` / `gradlew.bat`。

项目使用 `google()`、`mavenCentral()` 与 `gradlePluginPortal()` 作为依赖源，配置位于 `settings.gradle.kts`。

## 快速开始

```bash
git clone https://github.com/FrandreJoestar/jmcomic-next.git
cd jmcomic-next
```

用 Android Studio 打开仓库根目录，等待 Gradle 同步完成后运行 `app` 模块。首次同步会自动生成 `local.properties`，该文件记录本机 SDK 路径，不要提交。

常用命令：

| 目的 | 命令 |
| --- | --- |
| 编译 Kotlin | `gradlew.bat :app:compileDebugKotlin` |
| Debug APK | `gradlew.bat :app:assembleDebug` |
| Release APK | `gradlew.bat :app:assembleRelease` |
| 手表端编译 | `gradlew.bat :jm-mobile-clock:compileDebugKotlin` |

Linux / macOS 把 `gradlew.bat` 换成 `./gradlew` 即可。产物文件名带版本号和 Git 短 hash：

```text
jm-mobile_v{versionName}_{gitHash}.apk
jm-mobile-clock_v{versionName}_{gitHash}.apk
```

## 架构概览

### 数据流

```text
Retrofit Service / Room DAO / SecureStorage
                ↓
           Repository
                ↓
           ViewModel
                ↓
      StateFlow / Compose State
                ↓
        Composable Screen
```

UI 状态优先复用 `ui/models` 中的 `CommonUIState`、`ListUIState`、`PageAppendUIState`，分页列表走 Paging 3（`ui/pagingSource`）。

### 依赖注入

`JmApplication` 在启动时通过 Koin 注册以下模块：

| 模块 | 内容 |
| --- | --- |
| `appModule` | 协程作用域、各 Storage、Manager、AI 仓库与全局 ViewModel |
| `coilModule` | 全局 ImageLoader 与封面缓存 |
| `comicModule` | 漫画仓库与漫画相关 ViewModel |
| `retrofitModule` | Retrofit、OkHttp、拦截器与 Service |
| `userModule` | 用户仓库与用户 ViewModel |
| `databaseModule` | Room 数据库、下载 DAO、本地收藏 DAO、下载 Manager 与 Worker |

### 启动流程

初始化任务来自所有实现 `AppInitTask` 的对象，按 `AppTaskInfo.sort` 串行执行，主要包括：本地设置 → Retrofit / Cookie → 远端设置 → 用户、搜索历史与阅读历史。全部完成后 `InitManager` 的 `deferred` 被完成，网络请求可通过 `InitInterceptor` 等待初始化状态。

### 页面导航

主导航定义在 `ui/screens/AppScreen.kt`，默认入口为 `tab/home`。

| 路由 | 页面 |
| --- | --- |
| `tab/{tabName}` | 底部 Tab 容器 |
| `comicDetail/{id}` | 漫画详情 |
| `comicChapter/{id}?currentChapterId={cid}` | 章节列表 |
| `comicRead/{id}` / `localComicRead/{id}` | 在线阅读 / 本地阅读 |
| `comicSearch` / `comicSearchResult/{searchContent}` | 搜索入口与搜索结果 |
| `comicRanking/{targetType}/{targetValue}?period={period}` | 日 / 周 / 月排行 |
| `comicRecommend` | 每周必看 |
| `comicRelate/{id}` / `comment/{comicId}` | 相关推荐 / 评论 |
| `download` / `downloadComicDetail/{id}` | 下载管理 / 已缓存漫画详情 |
| `userCollectComic` / `userHistoryComic` / `userHistoryComment` | 收藏、阅读历史、评论历史 |
| `appLocalSetting` / `appLockSetting` / `colorPalette` / `blockedTags` | 本地设置、应用锁、配色、标签排除 |
| `dohSetting` / `cacheCleanup` / `backupRestore` | DoH、缓存清理、备份恢复 |
| `personaManager` / `logViewer` / `about` | 人设管理、日志、关于 |
| `sign` / `login` / `extractCode` | 签到、登录、提取编码 |

## 关键实现

### 数据源与网络

- `builtin`：通过 JMComic-Api-Java 的内置客户端直接请求，共享同一个 `JmApiClient` 实例，登录态与 Cookie 在仓库之间复用。
- `network`：Retrofit 请求本地设置中的 API 域名，域名由 `BaseUrlInterceptor` 在运行时替换。
- `mixed`：优先使用内置客户端，部分接口解析失败时回退网络接口。

`EmbeddedClientManager` 负责创建并初始化内置客户端。JMComic-Api-Java 从 `v1.1.13` 起不再在构造函数中自动初始化域名，因此需要显式调用 `initializeAsync()`；Android 6 使用预先验证的兼容域名，避免启动时等待域名探测。

网络读请求统一包裹在 `retryNetworkRequest` 中，失败按退避策略重试；DoH 作为进程级 `Dns` 实现，可让应用自有的 OkHttp 客户端走加密 DNS。

漫画图片列表不是标准 JSON：内置客户端与网络接口都会拿到章节页面，再由 `retrofit/DataDecode.kt` 中的解析逻辑提取图片地址、扰乱阈值与速度参数。

### 图片解码

`ComicPicImageState` 负责加载、扰乱还原与本地解码缓存：

- 以原始尺寸解码，避免缩放出白线。
- GIF、漫画 ID 不高于扰乱阈值，或服务端速度参数为 `1` 时不做切片还原。
- 需要还原时以 `comicId + page` 的 MD5 作为 seed，纵向分片后重绘为正确顺序。
- 解码结果以 WebP 写入 `cacheDir/pic_decode/{comicId}`，下次直接读缓存。

### 下载与缓存目录

| 目录 | 内容 |
| --- | --- |
| `cacheDir/download` | 已下载漫画图片与 zip 包 |
| `cacheDir/pic_decode/{comicId}` | 阅读页解码缓存 |
| `cacheDir/comic_covers` | Coil 封面缓存 |
| `cacheDir/common` | 其他临时文件 |

下载入口位于 `DownloadManager.downloadComic()`：先向 Room 插入一条 `pending` 记录，再交给 WorkManager 执行。Worker 下载封面与章节图片、解码后写入缓存、更新进度并压缩为 zip；失败会按策略重试，最终把状态更新为 `error`。

### 本地收藏

Room 数据库 `AppDatabase` 当前版本为 v5，包含：

- `download_comics`：下载任务与缓存信息。
- `local_favorite_folders`：本地收藏夹。
- `local_favorite_comics`：本地收藏关系，`comicId + folderId` 联合主键，支持同一部漫画加入多个收藏夹。

`LocalFavoriteManager` 负责收藏夹与收藏关系的读写；数据库升级通过 `MIGRATION_4_5` 创建两张本地收藏表。

### PDF 导出与 AI 对话

PDF 导出工具位于 `utils/PdfExport.kt`，依赖系统目录授权 URI（SAF），按页码排序图片并生成同尺寸 PDF 页面，文件名为 `{漫画名}_{漫画ID}.pdf`。

AI 对话相关代码位于 `AiChatRepository`、`AiChatStorage`、`AiChatViewModel` 与 `AiChatScreen`：会话保存在 `SecureStorage`，Repository 使用 OkHttp 逐行读取流式响应；若上游服务要求设备标识或 Cookie，需要自行补充合法配置。

### 本地存储

- `SharedPreferences`：保存用户信息、Cookie、本地设置、搜索历史与 AI 会话。
- `Room`：保存下载任务、本地收藏夹与收藏关系。

`SecureStorage` 对写入 SharedPreferences 的内容做统一序列化和加密处理。`CryptoManager` 优先使用 Android Keystore 的 AES/GCM 密钥；如果 Keystore 不可用，会退化为带 `plain:` 前缀的 Base64 编码，便于兼容异常设备。

## 版本与发布

`version.properties` 是唯一版本来源，`app` 与 `jm-mobile-clock` 都读取它：

```properties
VERSION_CODE=128
VERSION_NAME=1.3.1
```

发版规则：

- `VERSION_CODE` 必须为正整数，每次发版 +1，只增不减、不复用历史值。
- `VERSION_NAME` 使用 `MAJOR.MINOR.PATCH`，逐段单调递增，不带 `v` 前缀。
- 标签统一为 `v{VERSION_NAME}`。

`.github/workflows/release.yml` 在推送 `v*` 标签或手动触发时构建 Release APK，并自动创建/更新 GitHub Release：

- 自动读取 `version.properties`，生成 Release 说明并上传 APK 附件。
- Release 说明包含本次提交、版本号、提交 hash、安装说明与二改声明。
- 当前 Release 仍使用 `debug` signingConfig，适合个人测试与侧载。

发布新版本：

```bash
git tag v1.3.1
git push origin v1.3.1
```

> [!IMPORTANT]
> 当前 Release APK 使用 debug 签名，每台构建机生成的签名都不同，无法互相覆盖安装，也不适合正式分发。正式发布前请在 `app/build.gradle.kts` 中配置自己的 release 签名，并在工作流中注入对应密钥。

## 开发约定

- 新增页面：在 `ui/screens` 创建 Compose 页面 → 需要状态时在 `ui/viewModel` 添加 ViewModel → 在 Koin 模块注册 → 在 `AppScreen.kt` 添加路由。
- 新增接口：在 `retrofit/service` 添加方法 → 在 `retrofit/model` 添加响应模型 → 在 `repository` 添加抽象方法 → 在 `repository/impl` 通过 `safeApiCall` 或 `safeStringCall` 包装 → ViewModel 消费。
- 新增持久化：小体量配置放入 `storage` 并通过 `SecureStorage` 保存；需要查询、分页的数据新增 Room Entity、DAO 并注册到 `databaseModule`。
- 新增后台任务：在 `worker` 实现 Worker，通过 Koin 注册，避免在 UI 层直接启动长时间任务。
- 提交前至少运行一次 `:app:compileDebugKotlin`；修改构建脚本、R8 规则或 workflow 时额外运行 `:app:assembleRelease`。

## 常见问题

### Gradle 同步失败

先确认 Android Studio、JDK、Android SDK 版本：项目使用 AGP 9.1、Kotlin 2.3 与 Compose BOM 2026.01，旧版 IDE 可能无法识别插件或 `compileSdk 36`。

### 接口请求失败或出现 HTTP 500 / 401

- HTTP 500 通常来自不可用的远端设置线路。可在设置页切换 API 域名，或确认当前版本已迁移到可用默认线路。
- 401 `請先登入會員` 表示内置 API 登录态失效，请检查账号密码或重新登录。

### 图片显示白线或错位

阅读页依赖原始尺寸解码与本地解码缓存。可尝试清理应用缓存后重新打开；若只在特定分流下出现，切换到其他图片分流再试。

### 下载任务一直失败

下载依赖网络、图片域名、解码与本地写入。先确认在线阅读正常，再检查下载目录是否有该漫画的目录与图片/zip。

### PDF 导出失败

导出需要系统目录授权，请选择可写目录，并确认对应漫画已完成缓存、本地图片可读。

### AI 对话不可用

AI 对话依赖上游服务状态、Cookie 与设备标识。相关常量为空时，如果上游服务限制未登录访问，请先补充自己的合法访问配置。

## 已知注意点

- `ComicService.collectComic()` 同时被 `collectComic()` 和 `unCollectComic()` 调用，取消收藏是否真正生效取决于上游接口行为。
- `DownloadComic.status` 注释只写了 `pending || downloading || complete`，DAO 和 Worker 实际还会使用 `error`、`paused` 等状态，后续可统一为枚举或 sealed class。
- `Coil` 磁盘缓存配置注释写的是 `200MB`，实际代码为 `1024L * 1024 * 1024`，即约 1GB。
- Release 构建目前仍使用 debug signingConfig，正式分发前应改为 release 签名配置。

## 致谢

本项目离不开 [LINUX DO 论坛](https://linux.do) 与 [RawChat 团队](https://linux.do/u/RawChat) 的支持，也感谢上游基础仓库 [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next)、更早的 [Dedicatus546/jm-mobile](https://github.com/Dedicatus546/jm-mobile) 与 [JUKOMU/JMComic-Api-Java](https://github.com/JUKOMU/JMComic-Api-Java)。

<details>
<summary>完整致谢名单</summary>

LINUX DO 提供建议的佬友：[dijunwanshou](https://linux.do/u/dijunwanshou/summary)、[zeroLin](https://linux.do/u/zerolin/summary)、[dunxuan](https://linux.do/u/dunxuan/summary)、[lyston](https://linux.do/u/lyston/summary)、[catnap](https://linux.do/u/catnap/summary)、[JasonGui](https://linux.do/u/jasongui/summary)、[sswh317](https://linux.do/u/sswh317/summary)、[Jealousy](https://linux.do/u/jealousy/summary)、[lxy521031](https://linux.do/u/lxy521031/summary)、[Timothy](https://linux.do/u/timothy/summary)、[sylarQAQ](https://linux.do/u/sylarqaq/summary)、[cftyhn](https://linux.do/u/cftyhn/summary)、[chowhound](https://linux.do/u/chowhound/summary)。

GitHub 提交 issue 的朋友：[yinshu2002](https://github.com/yinshu2002)、[lyston11](https://github.com/lyston11)、[Nines70](https://github.com/Nines70)、[lin39c5bb](https://github.com/lin39c5bb)、[ZhangXusen](https://github.com/ZhangXusen)、[Luo923](https://github.com/Luo923)、[snakeJohn](https://github.com/snakeJohn)、[franklleee](https://github.com/franklleee)、[788gdd](https://github.com/788gdd)、[ban-code-art](https://github.com/ban-code-art)、[EntID-Ke](https://github.com/EntID-Ke)、[yevonou](https://github.com/yevonou)、[j1v-software](https://github.com/j1v-software)、[Hanestl](https://github.com/Hanestl)、[LanHuXiangYuan](https://github.com/LanHuXiangYuan)、[yxxbc](https://github.com/yxxbc)、[Yanzietta](https://github.com/Yanzietta)、[funnytime75](https://github.com/funnytime75)、[xiban123](https://github.com/xiban123)、[plane714](https://github.com/plane714)、[swhje](https://github.com/swhje)。

为项目添砖加瓦的朋友：[Jea1ousy](https://github.com/Jea1ousy)、[linze0721](https://github.com/linze0721)、[hifumi_mizuhara](https://linux.do/u/hifumi_mizuhara)、[serious198706](https://github.com/serious198706)、[funnytime75](https://github.com/funnytime75)。

以及一直提出需求的 QQ 群友们。

</details>

## 免责声明

本项目仅供学习、研究与技术交流使用。项目作者与任何第三方服务、原始应用或内容提供方无关。

使用者应自行遵守当地法律法规以及相关服务条款。因使用本项目产生的任何法律、版权、账号、数据或财务风险均由使用者自行承担。

## License

本项目遵循仓库中的 `LICENSE` 文件，许可证为 GPL-3.0。原项目版权和许可证信息请参考 [HongShi2333/jmcomic-next](https://github.com/HongShi2333/jmcomic-next) 与 [Dedicatus546/jm-mobile](https://github.com/Dedicatus546/jm-mobile)。
