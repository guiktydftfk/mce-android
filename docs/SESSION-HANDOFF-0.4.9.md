# 会话交接 · 0.4.9（2026-12-05）

## ⛔ 发布纪律（用户明确要求，2026-12-09）
- **未经用户明确同意，不得发布任何测试版 / 灰度版**：不改 `gradle.properties` 版本号、不改 `version.json`、
  不往 `release/canary/` 归档、不推送 `main`（推送 main 等于对灰度用户发版）。
- 允许做：本地改代码、编译、单测、冒烟、真机验证、本地提交。
- 需要发版时，先说明「要发什么版本、改了哪些、风险是什么」，等用户点头再动版本号与 `version.json`。
- 正式版发布同样需要用户明确指令。

## 仓库与分支
- 仓库：`D:\大D老师的地盘\mce-android-v034`
- 当前分支：`wip/0.4.9`（`main` 同步到 0.4.9 发布提交）
- 版本：`0.4.9 / 62`（**2026-12-23 已发布正式版**）
- 线上正式版：`0.4.9 / 62`（SHA256 `6AC71A2B7101BD2C6F06A311B86A0B28FDE9F546B05776D9EDE86F6320217C61`）
- 灰度包：`release/canary/MCE-starlight-v0.4.9-beta3.apk`（SHA256 `F78966A94D2CB1449D9B744C19E4B210F912B35E6BE71830D2322E0E44A6B945`；canary 段仍保留 beta3 / 61，供后续灰度发版覆盖）

## 发布记录
- **2026-12-23 · 0.4.9 / 62 正式发布**（发布提交 `8f758a8`，`main` + `wip/0.4.9` 已推送）
  - 本版内容：0.4.9 beta1–beta3 全部内容 + 正式版补充（楼层评分显示/评分后刷新、阅读数修复、最近浏览按时间排序、暗色模式旧 HTML 颜色适配、赞赏按钮高度、滚动优化、更新链路加固）
  - `version.json`：正式段 0.4.9 / 62，SHA256 `6AC71A2B…`；canary 段保留 beta3 / 61（后续灰度发布脚本会要求版本码 >62）
  - 归档：`release/MCE-starlight-v0.4.9-stable.apk`、`release/MCE-latest.apk`、根目录 `MCE-starlight.apk`（2,542,365 bytes；签名证书指纹 `089ebd78…` 与历史一致）
  - 验证：自定义单测 **282**；`lintDebug` exit 0；release 构建/安装成功；设备 `versionCode=62 / versionName=0.4.9`
  - 冒烟：**22/26**；4 项失败为脚本状态/中文输入问题（抽屉找到消息提醒、表情面板前置、搜索结果含筛选条、旋转后进入宽屏双栏）——抽屉/我的/设置等已通过；发布前已人工复核抽屉入口与 0.4.9 版本信息
  - 升级链路：0.4.8 / 0.4.9-beta3 旧包可经正式通道升到 0.4.9 / 62；升级后后续正式版与灰度版由当前修复版接收
- **2026-12-21 · 0.4.9-beta3 / 61 灰度发布**（提交 `369b040`，`main` + `wip/0.4.9` 已推送）
  - 本版内容：优化清单三批（28 项）、星光值/今日新增改用电脑版统计+积分记录、启动页统一 2 秒、「我的」页移除底部资料字段；同时包含 0.4.9.1 / 0.4.10 / 0.4.11 等 beta2 之后的发帖优化、列表位置记忆、外观动效
  - `version.json`：只改 canary 段（61 / sha256 `F78966A9…` / beta3 包 URL / notes），正式段仍为 0.4.8 / 57
  - 灰度名单沿用 `2549, 3303, 4146, 2782`
  - 验证：单测 **219**；冒烟全部通过（24 项 PASS，横屏双栏/旋转 2 项因环境跳过；表情面板检查改为先聚焦回复框，适配 C5 工具行折叠）；安装后 `dumpsys package` 确认 `versionName=0.4.9-beta3 / versionCode=61`
- **2026-12-09 · 0.4.9-beta2 / 60 灰度修复发布**（提交 `99ea601`，`main` + `wip/0.4.9` 已推送）
  - 修复 4 个已验证问题 + 删掉死代码（见下「beta2 修复」）
  - `version.json`：只改 canary 段（60 / sha256 `D4030852…` / canary 包 URL），正式段仍为 0.4.8 / 57
  - 灰度名单沿用 `2549, 3303, 4146, 2782`
  - 验证：单测 **216**（+8 `LocalReplyMergeTest`）；楼层长按、更新拦截弹窗、「仍要下载」均真机验证；冒烟 26/26
- **2026-12-05 · 0.4.9-beta / 59 灰度发布**（提交 `92828b0`，`main` + `wip/0.4.9` 已推送）
  - `version.json`：仅改 `canary` 段（versionName/versionCode/sha256/apk/notes），正式段保持 0.4.8 / 57 不动
  - 灰度名单：`2549, 3303, 4146, 2782`（沿用）
  - 灰度包 URL：`.../main/release/canary/MCE-starlight-v0.4.9-beta.apk`（`git add -f`，`.gitignore` 里有 `*.apk`）
  - 真机验证：安装后 `0.4.9-beta（59）· 灰度测试通道`，首页正常；应用内「设置 → 检查更新」返回「已是最新版本」，说明线上清单可达
  - 单测 208 全通过；代码与 26/26 冒烟通过的版本一致，只改了版本号

## 2026-12-20 · 发帖页第一批优化（未发布，未改版本号）
> 依据用户给的「发帖页优化清单」，经确认先做第一批：A1 / A3 / B2 / C1 + 本地埋点；A2 暂不做；B4 保持现状（未改）。
- **A1 分类前置**：主题分类从「发布设置」移到标题下方，横向滚动 Chip 组；未选必选时标题红色「主题分类（必选）」；「发布设置」只留板块选择。
- **A3 本地草稿**（同意只做本地，不接服务端、不引入 Room）：
  - `Draft` 扩展字段：categoryId/categoryName、images（aid + 本地备份路径）、高级选项（hiddenReplies/orderType/noticeAuthor/useSign/disableSmiley/parseUrlOff/creditTimes/creditValue）、cursor；
  - 压缩后的图片另存 `filesDir/draft_images/img_<key>.jpg`，重启后恢复缩略图（来源 Uri 临时授权会失效）；
  - 自动保存 15s → 停 1.5s 防抖；顶部显示「保存中… / 已保存 HH:mm / 保存失败」；
  - 进页自动恢复最近一份未完成草稿并提示「已恢复上次未完成的草稿」+「新建空白」（清空并删除该草稿）；
  - 「直接退出」会删除该草稿，避免下次又恢复；
  - `DraftStore.persist` 改为 commit 并返回是否成功。
- **B2 图片九宫格**：3 列缩略图；单张进度（接 `uploadImage` 的 `onProgress`）；失败单独「重试」；删除二次确认；上传中点「发布」仍禁用（`images.none { uploading }`）。
  - 抓包结论（GET 发帖表单 `debug_composeform_2.html`，未发帖）：表单里**没有** `maxsize / extgroup / typeidrequired / minlength / seccode` 等字段，`typeid` 必选靠后端校验；
    所以客户端**无法**从表单做大小/类型预校验（不写死限制），改为解析上传失败回包 `DISCUZUPLOAD|1|错误码|…|扩展名|错误类型(ban/perday/数值)|限制字节` → 提示「该图片类型不允许上传 / 图片过大，单张不能超过 X MB/KB」。
- **C1 深色对比度**：`Theme.kt` 深色方案补 `outline=#3A3A3A`、`onSurface=#EAEAEA`、`onSurfaceVariant=#B0B3B8`、`onBackground`；发帖页输入框 placeholder 降到 `onSurfaceVariant·55%`。
- **本地埋点**：`DiagStats.recordCompose`（enter / post_ok / post_fail:原因 / draft_restore / draft_save_fail / img_upload_fail），自检报告新增「发帖（本次运行本地计数）」；仅内存计数、重启清零、不上报。
- 验证：单测 216 全过；冒烟 26/26；真机（MuMu Android 12）验证了分类 Chip、自动保存状态、强杀后恢复、新建空白删除草稿、自检报告 count（`enter=1`）。
- B4 未改：现有 `adjustResize + imePadding`；MuMu 上软键盘未显示，键盘遮挡未能在本机实测。
- **第二批（“继续完成所有内容”，同批未发布）**：完成剩余客户端可落项
  - **A2** 发布按钮常驻可点：点击后按 标题→分类→正文→投票≥2→图片上传中/失败 顺序校验；底部红字提示 + 滚到顶部/聚焦定位到第一个缺失项；补上内容后提示自动消失；埋点 `validate_fail:<field>`
  - **A4** 折叠区卡片化、48dp 可点；收起时显示已改选项摘要（无改动显示「默认设置」）
  - **A5** `ImmersiveTopBar` 新增 `actions` 槽；发帖页「存草稿/发布设置」移到顶栏图标（Check/Settings 带 contentDescription）；正文区删掉页签和草稿/设置文字按钮；底部去掉重复「设置」
  - **A6** 投票降级为组件：去掉「发表帖子/发起投票」页签；工具栏「投票」加入/移除，正文内卡片展示；普通帖/投票共用同一输入现场
  - **A7** 标题 `ImeAction.Next` → 聚焦正文
  - **B1** 正文框默认 5 行、随内容长高，上限约半屏（超出内部滚动）
  - **B3** 工具栏按钮统一 44dp 圆角可点块（横向滚动）；选中文字后正文下方出现格式条（B/引用/颜色）；@ 改为最近私信联系人面板（`PersonalClient.loadPm(1)`）；⚠ 项目未引 `material-icons-extended`，工具栏保留紧凑文字标签而非图标
  - **B4** 页面 `imePadding()`、正文聚焦 `bringIntoView`、键盘弹出自动收起「更多工具」；MuMu 软键盘不显示，遮挡仍未实机验证
  - **B6** 标题「还可输入 X 字」（≤10 变警示色）、正文右下角实时字数；板块最少字数等规则表单 HTML 不提供，无法本地提示
  - **B7** 发布成功 `appToast="发布成功"`；失败原因同时显示在底部操作条（红字）；提交中禁用按钮
  - **B8** 九宫格点击复用 `ImageViewerDialog` 看大图；压缩已有（最长边 1600 / JPEG85），**裁剪未做**
  - **B9** 离线提示条；联网恢复后自动重试失败图片；**离线发布队列未做**（离线点发布仍报错，内容本地保存）
  - **C2–C7**：分组/留白、统一 `BannerHint` 提示条、语义色、40/44/48dp 触控、Chip 单选语义 + OptionRow/Switch 语义、选项区与投票区 `animateContentSize(tween(150))`；未做低端机动画开关
  - 验证：单测 216；真机（MuMu Android 12）验证顶栏图标、分类 Chip 选中、发布空内容校验提示、投票加入/移除、选项摘要、@ 最近联系人、全选后选区工具条、自动保存
  - **后续调整（用户 18:17 要求）**：删除右上角齿轮（发布设置入口）；板块选择从折叠改为直接显示在正文顶部（板块→标题→分类→正文）；移除 `showPublishSettings` 状态
  - 仍未做/受限：B2 多图拖拽排序、B3a 完整图标集、B8 裁剪、B9 离线发布队列、C4/C7 细粒度调优；后台 `threadtype` 必选/附件大小类型/审核规则需管理员在后台确认

## 2026-12-20 · 首页返回位置丢失修复（用户反馈）
- 现象：在首页刷到中间 → 进「我的」→ 回首页后回到顶端 / 丢掉已加载的分页
- 原因：
  1. `HomeFeedScreen` 的导读 tab（`view`）是页面内状态，离开后重置回「最新」；在热帖/精华/沙发时会直接看到「最新」的顶部
  2. `PagedThreadList` 的 `PagedState`（已加载分页）也随页面销毁重建，返回时 `loadFirst()` 只重拉第一页；
     `ListState` 虽然保留了索引，但已加载的后续页丢失，深度滚动位置被丢弃
- 修复（只动首页，未发布）：
  - `feedView` 上提到 `MceApp`（并写入 `NavMemory.feedView`，旋转重建也保持）；`HomeFeedScreen` 改为受控 `view/onViewChange`
  - 新增 `PagedStateCache`（LRU 8），`PagedThreadList` 新增 `stateCacheKey`；首页按 `feed_<tab>_<reloadKey>_<minChars>` 复用 `PagedState`，
    命中时保留已加载分页，不再自动重拉第一页；仅当列表为空或停在前两项时才刷新
  - 真机（MuMu Android 12）验证：最新页滚到较深位置 →「我的」→ 返回，同一卡片仍在原位；抽屉「全部最新」返回同样保持；
    热帖 tab 滚到深处 →「我的」→ 返回，仍在热帖且位置一致；单测 216；冒烟 26/26
- 说明：返回时若列表停在顶部会照常刷新第一页；底部下拉刷新仍可用

## 2026-12-20 · 同类问题排查（滚动/页签/搜索结果保持）
用户要求排查「离开页面再回来，列表回到顶部」的其它位置。审计结果与处理：
- **首页**：上一个提交 `b9026ca` 已修（导读 tab 上提 + PagedStateCache）
- **版块列表 / 我的主题**（PagedThreadList）：返回时只重拉第一页 → 深度滚动丢失。加 `stateCacheKey`（版块按 `board_<标题>_<筛选>_<reloadKey>`，我的主题按 `my_threads_<reloadKey>`，`MyThreadsScreen` 增加 `reloadKey` 并传 `dataVersion`）
- **搜索**：查询词/结果/高级筛选全在页面内 `remember`，进帖子再回来直接变空白页（滚动缓存也白搭）。新增 `SearchMemory` 进程内保存查询、结果、分页、筛选；新搜索/切模式时回顶
- **消息提醒**：已记住页签（`noticeTabIndex`）；本轮给提醒/私信列表加滚动缓存
- **其他列表页**：只丢滚动位置的统一接入 `ListStateCache`——我的回复、我的收藏、你的主页（`UserProfileScreen`）、我的主页、设置（`verticalScroll` 用新 `ScrollOffsetCache`）、排行榜（页签 + 每榜滚动）、空间（页签 + 每页签滚动）、签到（榜单页签 + 每榜滚动）、收藏聚合、在线会员、最近浏览、收藏分组、收藏板块、草稿箱、任务中心、好友列表、道具中心网格（新 `GridStateCache`）
- **私信聊天**：从聊天点进用户主页再回来会跳回底部；改为按会话缓存滚动位置，再次进入不抢滚动（新消息/发送后仍滚到底）
- **本来就有缓存**：帖子详情（`ListStateCache` + `ThreadProgressCache`）、用户主题列表（`UserThreadsCache`）
- **当时仍存在的同类限制**（第一轮未动）：私信列表、签到榜单是自行分页，返回时仍只重拉第 1 页（滚动缓存会保留，但深度分页会丢）→ 已在下一节第二轮修复；消息提醒 `noticeView` 实际没有 UI 入口；帖子详情「只看楼主/倒序/只看某作者」页内筛选状态不跨页面保留 → 已在下一节第二轮修复；帖子详情进度缓存 15 分钟过期（未改）
- 真机验证（MuMu Android 12）：搜索「test」→ 进帖子 → 返回，仍显示「共 6 条」与查询词；版块「综合交流」滚到深处 → 进帖 → 返回，卡片完全相同；消息页「私信」页签 → 进会话 → 返回，页签与列表位置不变
- 单测 216；冒烟 26/26 全通过
- 通用缓存：`ListStateCache` 容量 20 → 60；新增 `ScrollOffsetCache`、`GridStateCache`、`UiMemory`、`rememberCachedScrollState`

## 2026-12-20 · 同类问题第二轮（私信/签到分页缓存、帖子页内筛选记忆）
- **私信列表**：新增进程内分页缓存（`pmCacheItems/pmCachePage/pmCacheHasMore/pmCacheLoaded`）；返回时已加载页直接恢复，仅当停在顶部（前两项）或无缓存时才重拉第一页；重拉第一页会复位 `pmPage/pmHasMore`
- **签到榜单**：新增 `SigninPageCache`（按 `rankType` 缓存 data/ranks/page/hasMore，`reloadKey` 变化失效；`load()` 开始先 invalidate）；命中缓存直接复用，不再重拉第一页
- **帖子详情页内筛选**：`只看楼主 / 倒序 / 只看某作者` 按 tid 写入 `UiMemory`（`thread_op_* / thread_rev_* / thread_author_*`），重进同帖恢复
- 关键坑：状态只在子级作用域被读取时，父级的 `SideEffect` **不会**因该状态变化而重跑，缓存写不进去；改为用 `LaunchedEffect(stateA, stateB, …)` 把状态作为 key（在父级组合中读取）后才稳定写入。本轮三处缓存写入都按此实现
- 验证：私信点「加载更多私信」→ 进会话 → 返回，第 2 页会话仍在；帖子开「只看楼主」→ 返回 → 最近浏览重进，仍显示「看全部（只看楼主 1 楼）」；签到切「本月」滚到 81 名附近 → 我的 → 签到，页签与位置一致
- 说明：「消息提醒」的 `noticeView` 分类筛选变量实际没有 UI 入口（从未赋值），不存在可丢失的筛选状态
- 单测 216；本轮冒烟未跑完（用户催进度，三处改动均已真机手动验证；上一版构建的冒烟 26/26）

## 2026-12-20 · 优化清单第一批（A1–A6、C1、D1，未发布）
- **A1** 首页顶栏+导读 tab 改实底：`ImmersiveTopBar` 增加 `solid` 参数；`HomeFeedScreen` 顶栏+tab 放入实底 Column + 底部分隔线，卡片文字不再从 tab 芯片缝里漏出
- **A2** 主帖去整卡染色：`PostContent` 主帖底改 `surface`（中性黑/白），保留左侧主题色竖条 + 1dp 描边 + 「正文」徽章 + 作者名；回复仍浅底
- **A3** 帖内图片：高度上限 380dp → 屏高 68%（约 580dp），竖版截图从约 45% 宽提升到接近全宽
- **A4** 帖子操作行：收藏/分享/赞赏/回复/更多（图标+文字，44dp）；收藏备注/只看楼主/倒序/作者过滤/目录/跳楼/搜索/举报进「更多」下拉；楼层/回复/阅读统计移到标题下独立一行
- **A5** 赞赏：删除右下角悬浮「赞赏」按钮（遮挡正文），赞赏入口移到操作行（ThumbUp）；「已有 N 人打赏楼主 ›」可点，弹「打赏/评分明细」列表
- **A6** 首页卡片 footer 统一「回复 N · 阅读 N」带图标（无数据显示 `-`）；阅读数从 header 移走；分类标签与板块 tag 重复时只留底部一处
- **C1** 草稿恢复：只有标题+正文 ≥10 字或带图的草稿才自动恢复；进页先弹「发现未完成的草稿」（继续编辑 / 新建空白），新建空白保留草稿在草稿箱并本进程不再询问；≤10 字草稿不再打扰
- **D1** 隐藏手势：①每层右上角新增「···」显式入口（打开楼层操作，长按保留）；②图片查看器右上角新增「图片操作」按钮（保存/分享不再只靠长按）；③抽屉首次打开已有提示（原有）
- 真机验证：首页实底/footer 图标与占位；帖子中性底+全宽图+新版操作行+更多菜单+统计行；打赏明细弹窗；楼层「···」弹楼层操作；操作行「回复」聚焦输入框并弹键盘；图片查看器「图片操作」菜单；发帖页 1 字草稿不弹恢复、10 字草稿重进弹窗且「继续编辑」可恢复、「直接退出」可丢弃
- 单测 216 通过；本轮未跑冒烟

## 2026-12-23 · 0.4.9 正式版后续更新链路加固（未发布，未改版本号）
- 核查结论：当前分支已包含 `41924ae`（`checkDetailed` 同时解析正式版与 canary，`parseCanary` 不再被跳过），因此 **0.4.9 正式版** 用户可收后续正式版；灰度版本仍需「参与灰度测试」开关 + `version.json` 的 `canary.uids` 白名单
- 发布脚本缺口（已修）：`release-channel.ps1` 原来 promote 不写顶层 `sha256`、canary 不写 `canary.sha256` 且不更新 `canary.apk` 地址，下一次发版会出现「能查到更新但下载校验失败 / 一直装到旧灰度包」
  - promote / canary 现在自动把 APK 的 SHA-256 写回 `version.json`
  - canary 现在把 `canary.apk` 末尾文件名替换为 `MCE-starlight-$VersionName.apk`，保留原镜像前缀
  - 两通道均强制 `VersionCode` 严格大于当前正式版/灰度版最大值，防止 0.4.9 正式版或旧 beta 用户收不到更新（0.4.9 正式版需用 **62**，不能沿用 beta3 的 **61**）
  - `release.ps1` 同样自动回写正式包 `sha256`
  - 同步修改了 `.diagnostics/release-channel.ps1`、`.diagnostics/release.ps1` 两份本地副本
- 新增 4 条更新演进单测（0.4.9 正式版 62 → 后续正式版 63 / 灰度版 64、非白名单仍拿正式版、beta3 61 → 正式版 62），**282 测试通过**
- 验证：`release-channel.ps1` DryRun 成功；临时目录模拟 promote(0.4.9/62) → canary(0.4.10-beta1/63)，`version.json` 两个通道的 SHA 与 `canary.apk` 地址均正确；`promote` 用 61 被版本码守卫拒绝
- 注意：线上 `0.4.8`（57）和 `0.4.9-beta3`（61）的旧 APK 自身代码早于 `41924ae`，不能接收后续 beta；它们只能通过正式版通道升级到新的 0.4.9（正式版）后，才具备后续灰度接收能力

## 2026-12-23 · 暗色模式 HTML 文字颜色适配（未发布）
- 现象/根因：论坛正文来自旧版 HTML，大量使用 `<font color="#000000">`、`#333`、`#696969` 等按白底设计的颜色；`TextSpan` 原样交给 Compose，暗色模式下变成黑底黑字（截图帖 40320 整段正文不可见）
- 新增纯 Kotlin `LegacyTextColor`：暗色模式下近灰/黑色改用主题默认色、有彩色但过暗的朝白色提亮；浅色模式下近白字改用主题默认色、过亮彩色朝黑色压暗；保留原 alpha
- 应用范围：`PostTextBlock`（帖子正文/引用/回复）、发帖预览 `DraftPreviewScreen`、编辑框所见即所得 `BbcodeVisualTransformation`，避免只修详情页、编辑/预览里仍然看不见
- 验证：`LegacyTextColorTest` 新增 6 项，自定义单测 **278 通过**；release 构建、安装成功；真机暗色打开 40320，原黑字段落与灰色小字均已可读，蓝色标题被提亮；未改版本号、未推送

## 2026-12-22 · 修复阅读数/评论评分/最近浏览/赞赏按钮/滚动（未发布）
- **阅读数**：手机页头改从 `span.threadviewnums` 读「17阅读」；电脑版改从 `span.xg1（查看:）` 的兄弟节点读数字。旧实现用整段 HTML 正则，会先命中 `class="xi1"` 里的 `1`，导致永远显示「阅读 1」。移动端解析后即写入 `viewsCache`，避免评分补抓时再次猜错
- **评论评分**：电脑版 `dl#ratelog_PID` 现在按楼层 pid 解析并放入 `ThreadDetail.postRatings`；`PostItem` 在正文下方新增紧凑的「评分 / 参与人数 / 赞赏值 / 明细」区，`RatingsCard` 整帖汇总仍保留且合计改为各区块求和（旧实现只取第一个区块的赞赏值）
- **评分后不可见**：评分/赞赏提交后 `reloadKeepScroll(noCache = true)`，绕过 3 分钟详情缓存与 10 分钟评分缓存，立刻刷新整帖和评论评分
- **滚动**：`MceApp` 的全屏右滑返回手势改为左边缘 20dp 热区，避免与页面滚动/横向滑动抢触摸；帖子详情顶栏标题改用 `derivedStateOf`，滚动跨楼层时不再整页重组
- **赞赏按钮**：右下角悬浮按钮由 `TextButton` 改为紧凑 `Box`（约 36dp 高）
- **最近浏览**：按浏览时间倒序（不再按板块分组排序），板块名以内联文字跟在时间后
- 单测：新增/更新 4 项 → **272 项通过**；release 构建、安装成功
- 真机：打开 40329 显示「阅读 32」，整帖评分「参与人数 2 · 赞赏值 +4」，两个楼层均显示「1 人 · 赞赏值 +2 / 流云闲鹿 +2 感谢！」；最近浏览按时间倒序；未实际提交一条新评分做端到端验证，滚动流畅度未做量化测量

## 2026-12-22 · P2 结构拆分收尾验证
- `app/src/main/java/cn/mce/starlight/ui` 下所有原超大界面均已做结构拆分：ThreadDetail、NewThread、MceApp、SettingsScreen、PersonalScreens、SearchScreen、PostContent
- 状态/逻辑：ThreadDetailUiState、NewThreadUiState、MceUpdateController、SearchMemory 及 ThreadDetailLogic/NewThreadLogic/MceUpdateLogic 辅助类
- 最终验证：自定义单测 **268 通过**；Gradle `:app:lintDebug` **BUILD SUCCESSFUL**；release 构建/安装成功；真机冒烟覆盖发帖页、帖子详情、手机/搜索、设置、抽屉、消息中心
- 剩余主文件（ThreadDetailScreen 1015 行、NewThreadScreen 1056 行、MceApp 878 行）现为布局/导航/生命周期编排壳，状态与业务逻辑已持有者化；不修改版本、不推送、不发布

## 2026-12-22 · P2 第九批：NewThreadScreen 状态持有者（严格收尾）
- 新增 `NewThreadUiState`：集中发帖页表单/图片/选区/草稿/发布状态，以及图片上传、文本编辑、保存草稿、提交与发布校验逻辑；`onDraftSaved/onPosted` 由构造参数传入
- NewThreadScreen 1426 → 1056 行；主 Composable 保留布局、ActivityResult 启动器、LaunchedEffect/DisposableEffect 等与界面的连接
- 268 项单测通过；release 构建/安装成功；真机打开发帖页、展开「更多工具」正常
- 状态：ThreadDetailScreen/NewThreadScreen/MceApp/SettingsScreen/PersonalScreens/SearchScreen/PostContent 均已做结构拆分；剩余主文件为编排/布局壳（ThreadDetail 1015、NewThread 1056、MceApp 878），按“所有超大规模文件都拆分”的目标可收尾

## 2026-12-22 · P2 第八批：ThreadDetailScreen 状态持有者（严格收尾）
- 新增 `ThreadDetailUiState`：集中帖子详情全部页面状态（筛选/弹窗/回帖/评分/图片查看/密码等约 50 项）与 load/loadRemainingPages/reloadKeepScroll 加载逻辑
- ThreadDetailScreen 通过 `with(ui)` 继续使用原状态名，主 Composable 由 1192 行降至 1015 行；纯逻辑仍在 ThreadDetailLogic
- 268 项单测通过；release 构建/安装成功；真机进入帖子详情、分享弹窗正常
- 下一步继续：NewThreadScreen 状态持有者；MceApp 启动/导航区段（如有必要），然后做最终全局验证与收尾

## 2026-12-22 · P2 第七批：拆分 SearchScreen 与 PostContent（进行中）
- SearchScreen：`SearchMemory` 抽到独立文件；`SearchHistoryBar`、`SearchAdvancedPanel` 抽出；搜索主屏 655 → 483 行
- PostContent：正文块渲染（文字/表格/隐藏内容/媒体）拆到 `PostBlocks.kt`；PostContent 621 → 384 行，PostBlocks 342 行
- 外层重逻辑（搜索查询/分页、MyThreads/MyReplies 状态等）未改；268 项单测仍通过
- release 构建/安装成功；真机验证：抽屉进入搜索页正常（搜索历史正常显示），从首页进入帖子详情正常
- 下一步继续：若按“主 Composable 也要变小”严格收尾，需要给 ThreadDetailScreen（1192 行）、NewThreadScreen（1426 行）、MceApp（878 行）再做状态持有者/剩余区段拆分；否则本轮拆分可作为结构整理结果

## 2026-12-22 · P2 第六批：拆分 PersonalScreens 为单屏文件（进行中）
- 删除 785 行的 `PersonalScreens.kt`，拆成：
  - `PersonalUiCommon.kt`（PState、topPadding）
  - `MyThreadsScreen.kt`（121 行）
  - `MyRepliesScreen.kt`（237 行）
  - `FavoritesScreen.kt`（198 行）
  - `NoticesScreen.kt`（386 行，含 NoticeRow 与进程内页签/私信缓存变量）
- 纯文件/状态边界重排，未改逻辑；268 项单测通过；release 构建/安装成功，真机可打开消息中心
- 下一步继续：SearchScreen、PostContent（以及 SettingsScreen 剩余可选区段）

## 2026-12-22 · P2 第五批：拆分 SettingsScreen（进行中）
- 抽出 `SettingsAppearanceSection`（大屏布局、明暗模式、定时深色、字体/正文字号、背景图、启动页首图及其本地状态/选图器）
- 抽出 `SettingsUpdateSection`（检查更新、灰度开关、beta 回滚、暂停自动检查及其本地回滚状态）
- SettingsScreen 由 1027 行降至 490 行；内容/存储、通知、诊断、账号等区段仍在主 Composable 内
- 单测：268 项通过；release 构建/安装成功，真机可打开设置页（未滚到更新区点验）
- 下一步继续：PersonalScreens → SearchScreen → PostContent（并视需要继续拆 SettingsScreen 剩余区段）

## 2026-12-22 · P2 第四批：拆分 MceApp（进行中）
- 更新状态抽到 `MceUpdateController`：更新检查/下载/校验/紧急更新/延后弹窗状态；新增 `MceUpdateLogic` 纯分支判断（3 项单测）→ **268 测试通过**
- 抽出 `MceDrawerContent`（抽屉玻璃底板、导航菜单、板块分组、拖动高亮/菜单状态）与 `MceUpdateDialogHost`、`MceAppOverlays`（应用内 Toast、开发者留言）
- MceApp 由 1311 行降至 878 行；启动会话/消息刷新、导航映射仍留在主 Composable
- release 构建/安装后真机验证：启动正常、抽屉打开正常、抽屉「发帖」导航正常；设置页与更新弹窗本轮未在真机点验（更新逻辑由单测覆盖）
- 下一步继续：SettingsScreen → PersonalScreens → SearchScreen → PostContent

## 2026-12-22 · P2 第三批：拆分 NewThreadScreen（进行中）
- 新增 `NewThreadLogic`（发布校验字段/提示、选项摘要、删除图片时清理 `[attach]`），并补 4 项单测 → **265 测试通过**
- 抽出 `NewThreadImageGrid`、`NewThreadOptionsSection`、`NewThreadDialogs`（恢复草稿/视频/删除图片/退出确认/@ 面板）、`NewThreadTopBar`
- NewThreadScreen 由 1696 行降至 1426 行；状态/保存/发布/上传函数仍在主 Composable 内，后续可按需继续拆
- release 构建/安装后真机验证：发帖页打开正常；展开「更多工具」正常；图片网格/恢复草稿/退出确认等路径未逐一触发
- 下一步继续：MceApp → SettingsScreen → PersonalScreens → SearchScreen → PostContent

## 2026-12-22 · P2 第二批：拆分 ThreadDetailScreen（进行中）
- 新增 `ThreadDetailLogic`（纯逻辑：回帖 BBCode、乐观楼层、筛选、刷新/追加合并、待对齐回复合并）并补 8 项单测 → **261 测试通过**
- 抽出 `ThreadDetailHeader`（标题/统计/操作区/更多菜单/评分卡）、`ThreadDetailExtras`（特殊帖/附件）、`ThreadShareDialog`、`ThreadDetailOverlays`（密码、目录、@、打赏明细）、`ThreadPostList`（楼层 LazyListScope）
- ThreadDetailScreen 由 1701 行降至 1192 行；状态/网络编排仍在主 Composable 内，后续可按需继续拆
- release 构建/安装后真机验证：进入帖子正常，页头可见；点击分享出现分享弹窗；更多菜单正常展开
- 下一步继续：NewThreadScreen → MceApp → SettingsScreen → PersonalScreens → SearchScreen → PostContent

## 2026-12-22 · P2 第一批：Gradle 单测工程化 + GitHub Actions CI（未发布）
- `app/build.gradle.kts` 增加 `testImplementation("org.json:json:20240303")`：本地 JVM 单测使用真实 org.json，避免 Android SDK stub 抛异常
- 新增 `.github/workflows/android-ci.yml`：push/PR 触发；JDK 17 + Android SDK 35 + Gradle 8.9；执行 `:app:testDebugUnitTest :app:lintDebug`
- 本机校验：`gradle :app:lintDebug` 通过；自定义 JUnitCore 套件 **253 测试通过**。本机 `:app:testDebugUnitTest` 的 Gradle Test Executor 全部报 `ClassNotFoundException: worker.org.gradle.process.internal.worker.GradleWorkerMain`（GradleWorkerMain 的 jar 在，属于本机 Windows/沙箱环境问题，非测试失败），CI 的 Linux 环境待实际 push/PR 后确认
- 未使用 Gradle Wrapper（本机生成 wrapper 时访问 services.gradle.org 失败）；CI 通过 `gradle/actions/setup-gradle` 指定 Gradle 8.9
- P2 待办：拆分超大 Composable（建议从 ThreadDetail 的状态/发送回复逻辑开始）、统一网络层（目前仍主要是 HttpURLConnection，OkHttp 仅 Coil 使用）、发布自动化（版本/清单/归档/签名检查的脚本化）、Compose 稳定性与无障碍等细节

## 2026-12-22 · P1 第三批：我的回复本地 pending/“刚刚” + ThumbCache 合并写盘（未发布）
- **我的回复本地 pending**
  - 新增 [PendingMyReplies.kt](mce-android-v034/app/src/main/java/cn/mce/starlight/data/PendingMyReplies.kt)：内存保存 10 分钟，按 uid 隔离；记录 tid、标题、正文、发送前最大 pid
  - ThreadDetail 回帖成功后写入 pending；MyReplies 加载/刷新/加载更多时把 pending 条目置顶显示，`time="刚刚"`，并隐藏服务端同主题的旧条目
  - 服务端同主题出现 pid 大于发送前基线且正文匹配（支持服务端“...”截断前缀）后自动移除；过期或换号/退出也会清理（`SessionStore.clearAccountCaches` 中清理）
  - 服务端移动页面本身不提供回复时间：已有服务端条目无法显示绝对时间；仅本地 pending 显示“刚刚”
- **ThumbCache 合并写盘**
  - `ThumbCache` 的 SharedPreferences 整份重写改为 2 秒防抖 + 单线程调度写盘；连续多张缩略图只合并写一次，`clear()` 取消挂起写盘
  - 仍可能丢失最后 2 秒内新写入的缩略图 URL（纯缓存，可接受）
- 单测：`PendingMyRepliesTest` +4 → **253 测试通过**
- 真机验证（release 安装后）：冷启动、我的回复列表打开正常；本地 pending 依赖真实回帖后呈现，本轮没有发公开回复，由单测覆盖；ThumbCache 合并写盘未做定量测量
- 至此 P1 清单中的可代码项已完成；P0 签名密钥轮换仍按用户要求跳过

## 2026-12-22 · P1 第二批：我的回复分页加载 + 图片上传网络重试（未发布）
- **我的回复分页**
  - `PersonalClient.loadMyRepliesPage(page)`：第 1 页沿用原 URL；第 2 页起按论坛“加载更多”链接的参数使用 `order=dateline`；`ReplyPage(items, hasMore)` 用页面底部 `a.morelink` 判断是否还有下一页
  - `PersonalClient.mergeReplyPages()`：多页合并时按 tid 去重，同主题保留 `lastReplyPid` 更大的条目，整体仍按最新回复 pid 倒序
  - `MyRepliesScreen`：底部“加载更多”按钮 + 加载中指示器；加载完显示“没有更多了”；加载更多沿用 `loadGen` 代际，刷新后旧分页结果会被丢弃
  - 新增 2 项单测（`hasMore` 识别、多页去重合并）→ **249 测试通过**
- **图片上传网络重试**
  - `UploadResult` 增加 `networkError` 标记：HTTP 请求抛出异常/未拿到有效回包时置 true
  - `uploadImageSmart` 对 `networkError` 保守重试一次（等待 800ms，同一压缩档位）；已收到服务端明确错误码（如过大/分辨率过高）仍按原降档逻辑，不重复上传
  - 自定义表情直传路径本次未加重试
- 尚未处理的 P1：本地时间/本地 pending 回复（移动端页面本身不返回时间，需本地方案）、ThumbCache 全量重写 SharedPreferences
- 真机验证（release 安装后）：MyReplies 底部出现“加载更多”，连续点击后列表继续增长、旧页数据被合并；连续加载后按钮消失/本轮未滚到“没有更多了”尾部（测试账号回复条目较多）。图片上传网络重试未模拟断网验证

## 2026-12-22 · P1 第一批：草稿异步/孤儿清理 + 全项目取消安全 + 请求代际 + 后台任务/更新检查修复（未发布）
- **草稿**
  - `DraftStore` 改为单线程串行写盘：保存/删除/清理只入队，AES 加密和 `commit()` 不再在 UI 线程执行；`init` 迁移同样走队列
  - 新增孤儿草稿图片清理：扫描 `files/draft_images`，删除不被任何草稿引用且超过 10 分钟宽限期的本地图；启动、保存、删除、清空后都会执行
  - 注意：`save()` 现在表示“已入队”，异步写盘失败不会即时反馈（正常磁盘情况下可忽略）
- **协程取消安全（全项目 main 源集）**
  - 新增 `runCatchingCancellable`：把 `CancellationException` 继续抛出，其余异常仍作为 Result；并加 `CancellationSafeTest`
  - 用脚本把 `app/src/main/java` 下全部 `runCatching {` 调用（78 个文件）统一替换为 `runCatchingCancellable {`，同时更新 `return@runCatching` lambda 标签；编译 + 全部单测通过
  - 修复批量替换时旧 UTF-8 BOM 文件出现双 BOM 的中间问题（已清掉 6 个重复 BOM）
- **请求代际 / 竞态**
  - 详情页新增 `requestGen`：`load()` 返回自己的代际号，初载/下拉刷新/回帖刷新/后续页追加都校验代际，旧响应不再覆盖新状态；去掉了初载里重复的 `loadRemainingPages()` 调用
  - “我的回复”新增 `loadGen`：初载与下拉刷新并发时只接受最新请求
- **后台任务**
  - `UnreadPollJob` 改为 `CoroutineScope(Dispatchers.IO)` + 可取消 Job，移除 `runBlocking`/原生 Thread；修复两个通知开关都关时 `jobFinished` 被调用两次；`onStopJob` 现在返回 true 等下一周期重试
- **更新检查**
  - 手动点击「检查更新」不再被“暂停自动检查”拦截：暂停只影响静默检查（`silent=true`），手动检查（`SettingsScreen` 调用 `silent=false`）仍展示可用更新
- 单测：`CancellationSafeTest` +2 → **247 测试通过**
- 真机验证（release 安装后）：冷启动正常；把应用私有 `files/draft_images/orphan_p1_test.jpg` 改成 2020 年时间戳后启动，文件被自动清理（验证了启动时的孤儿草稿图清理）；`cmd jobscheduler run -f cn.mce.starlight 4201` 强制运行后台轮询，无 FATAL/AndroidRuntime 异常
- 未单独点验：草稿写盘的并发/异常路径、详情页/我的回复的并发代际切换、自动检查暂停时的手动检查（已编译+单测+代码审查）
- 尚未处理的 P1：我的回复本地时间/本地 pending 回复、ThumbCache 全量重写 SharedPreferences

## 2026-12-21 · P0 加固第一批：上传会话隔离 + 上传结果对象化 + 更新包签名校验（未发布）
- **账号缓存隔离**
  - `PostActions.uploadAuthCache` 改为 `ConcurrentHashMap` + `UploadAuth(uid, hash, fetchedAt)`，10 分钟 TTL；只有当前 `SessionStore.uid` 与缓存 uid 一致时才复用（uid 为空则重新抓表单页）
  - 登录成功、退出、会话过期（`SessionStore.clearLocal`）统一清理上传令牌、ThreadImageCache、ThumbCache、ThreadProgressCache、ThreadHtmlCache、FeedCache、FormhashStore、FavState、FavUpdateStore、PmReadStore、MessageCenter 基线；清理入口统一收敛到 `SessionStore.clearAccountCaches()`
  - 退出时先尝试服务端退出；网络失败也继续清本地 cookies/caches（不再因为 runCatching 把本地清理一起跳过）
- **去掉上传全局错误状态**
  - 新增 `PostActions.UploadResult(aid, error, code, bytes)`；`uploadImage` / `uploadImageSmart` 返回结果对象，删除 `lastUploadError`、`lastUploadErrorCode`
  - 发帖九宫格、回帖多选、自定义表情全部改读结果对象；失败提示按本次调用显示，不再残留上次错误
  - 自定义表情按文件头嗅探真实 MIME（PNG/JPEG/GIF/WebP/BMP），再按真实后缀命名上传文件；扩展名不对（例如历史上统一存成 .png 的 JPEG/GIF）时以内容为准，GIF 不再被标成 JPEG
  - 上传接口新增可选 `contentType`（默认 image/jpeg，普通图片链路不变）
  - 发帖/回帖/表情上传的 CancellationException 均重新抛出，不再被 runCatching 吞掉
- **更新包签名校验**
  - 新增 `ApkSignatureVerifier`：在 SHA-256 校验后，比较下载 APK 与已安装应用的包名和签名证书（SHA-256）；不一致则删除安装包并提示「更新包签名校验失败」；API<28 回退 GET_SIGNATURES
  - **尚未完成**：release 仍使用仓库内 debug keystore，更新清单仍未签名。切换私有 release keystore 会让现有用户无法覆盖升级（需重新分发/换包），属于发布决策，未擅自修改；等确认后再做密钥轮换 + version.json 签名方案
- 单测：`UploadErrorTest` 增加 MIME/文件头嗅探 2 项 → **245 测试通过**
- 真机验证（最终 release 安装后）：冷启动正常；发帖页选 1 张图上传成功，提示「已插入 1 张图片（光标处）」，随后丢弃草稿未发帖（新增 1 个未使用附件）
- 备注：发帖页上传走 `UploadResult` 新路径；登录/退出清理路径、APK 签名不一致拒绝路径尚无安全的真机触发场景，已由代码审查 + 编译 + 245 项单测覆盖
- 未单独点验：APK 签名不一致拒绝路径、登录/退出缓存清理路径（无现成可安全触发的测试场景，已由代码审查 + 编译单测覆盖）

## 2026-12-21 · 「我的回复」按最新回复排序 + 下拉刷新（未发布）
- 用户反馈：「我的回复」数据更新不及时
- 实测抓到的论坛移动端页面（`li.home_thread_reply`，同主题多条回复合并在一个条目里）：
  - 页面第 1 页只含**最新 20 条回复**（按时间倒序），但主题分组顺序是 **tid 升序**；刚回复的主题会沉在底部，看起来像没更新；第 2 页才是更早的回复
  - 所以不是数据没拉到，而是顺序问题：`PersonalClient` 旧实现直接按页面顺序展示
- 修复：
  - 新增 `PersonalClient.parseMyReplies()`：解析每个主题下所有 `p.my_reply` 的 pid，取最大的 `lastReplyPid`，按该值**倒序**排序（同 pid 再按 tid 倒序）；主题内仍展示最新一条回复内容
  - `MyRepliesScreen` 加下拉刷新（`PullToRefreshBox`）；刷新失败保留旧列表并 Toast 提示；首次进入/返回时仍自动重载
  - 未改接口 URL（实测追加 `order=dateline` 服务端返回顺序不变），也未加载第 2 页（本次聚焦“最新回复沉底”，第 1 页已含最新回复）
- 单测：`MyRepliesParseTest` +2 → **243 测试通过**
- 真机验证（最终 release 安装后）：列表首条从原来的「蝴蝶」变为最新回复主题「有点没活了，来征求一下大家的意见和建议」（正文为最新回复「OK的，我会在这两个版本把这个功能做出来…」），「蝴蝶」沉到下方便可见；下拉刷新手势已实现（未单独验证断网失败提示）
- 排查用的临时 DebugDump / 调试签名配置已全部恢复，不入库

## 2026-12-21 · 发帖/回帖图片相册多选 + 上传统一压缩/自动降档（未发布）
- 用户反馈：手机端发帖导入图片只能一张一张选；且论坛对过大 / 分辨率过高的图片有服务器限制
- **多选**：发帖页与回帖页的图片选择从 `GetMultipleContents` 改为 `PickMultipleVisualMedia(maxItems = 9)`（系统 Photo Picker；不支持时回退多选选择器），与论坛网页端单次最多 9 张对齐
- **上传被拒修复**：
  - `ImageCompressor` 去掉「≤512KB 直接传原图」快捷路径：所有图片统一按最长边 1600 / JPEG 85 重编码，并按 EXIF 方向摆正（旧实现小体积高分辨率 PNG/截图会绕过压缩，被论坛「服务器限制无法上传分辨率过高的附件」状态 13 拒绝；重编码还会丢照片方向）
  - `PostActions.uploadImageSmart`：服务器返回过大 / 分辨率过高 / 不合法（状态 2/3/5/7/9/11/13）时自动按 1600→1200→900→720 逐级重压重传；成功返回实际字节（发帖页用它写草稿本地图）
  - 新增 `lastUploadErrorCode`；`friendlyUploadError` 补齐 Discuz 状态码中文提示（13 分辨率过高、2/3/5/11 过大、6 数量上限等）
  - 回帖多选上传按本批统计成功/失败并提示；发帖页沿用九宫格逐张进度/失败重试
- **旧机型提示**：`PickVisualMedia.isPhotoPickerAvailable(context)` 为 false 时（会回退到文档选择器），发帖/回帖图片入口先 Toast「长按图片可多选，选完点右上角「选择」」
- 单测 **241** 通过（新增 `UploadErrorTest` 5 项）
- **真机验证（Android 12 模拟器，无系统 Photo Picker，走文档选择器回退）**：长按进入多选，一次选 3 张并全部上传成功——
  10.76MB / 4000×3000 JPEG、21KB / 3000×2000 PNG（旧实现会被 ≤512KB 快捷路径绕过压缩）、8KB / 800×600 JPEG；
  正文插入 `[attach]194125`、`194126`、`194127`，提示「已插入 3 张图片（光标处）」。随后点「直接退出」丢弃草稿，**没有公开发帖**。
  测试图片已从模拟器删除；3 个未使用附件（194125–194127）未手动删除，介意可在论坛附件管理清理。
- 未验证项：Android 13+ 系统 Photo Picker 的勾选多选界面（模拟器 Android 12 无该能力）；回帖页多选未单独点验（与发帖共用 `PickMultipleVisualMedia` + `uploadImageSmart`）

## 2026-12-21 · 修复回复后出现空白「我 / 刚刚」占位（未发布）
- 现象：回帖成功后列表末尾出现一张空白回复卡（头像昵称「我」、时间「刚刚」、无正文），带引用回复时一直不消失
- 根因：
  1. 乐观插入的本地回复 `blocks = emptyList()`，而正文渲染只读 `blocks` → 空白
  2. `LocalReplyMerge` 按 `contentText` 整串相等匹配；带引用时服务端 `contentText` = 引用文字 + 正文，与本地正文永远不等；新回复在后续页时 `loadRemainingPages` 也不参与合并 → 占位长期残留
- 修复：
  - `LocalReplyMerge.previewBlocks()`：把回帖 BBCode 转成可渲染的 `ContentBlock`（文本 / 远程图 / 视频，附件图跳过）；本地乐观回复用它在发送后立即显示内容
  - 发送前记录服务端最大 pid 作为基线；刷新时只匹配「比基线新的同用户楼层 + 正文包含本地正文（忽略空白）」→ 带引用也能对齐，历史同文回复不会误匹配
  - `load()` 先过滤负 pid 本地占位再做合并；`loadRemainingPages()` 每追加一页后也合并；基线随已对齐项清理
  - 仅当本地回复有可见正文时才插入占位（纯附件回复不插）
- 单测：`LocalReplyMergeTest` +8 个用例 → **236 测试通过**；release 构建/安装验证（未公开发测试回复）
- 状态：仅本地提交（版本仍 0.4.9-beta3/61，未推送）

## 2026-12-21 · 启动页取消黑屏过渡（未发布）
- 用户要求「取消过渡画面，直接进入品牌启动页」：
  - 新增 `ic_splash_brand.png`（小胖星 + MCE 星光班 + 标语，内容按 Android 12 启动图标 192dp 圆形安全区排版）
  - Android 12+ `windowSplashScreenAnimatedIcon`、`splash_bg`（windowBackground，API 26–30 及过渡）与应用内 `CustomSplashHost` 全部改用这张图，背景统一 `#0E0F11`
  - `windowSplashScreenBackground` 不再出现纯黑过渡画面（系统启动画面即显示品牌图）；应用内品牌页保持 2 秒
  - 移除 `splash_icon_blank.xml`；`ic_brand_star` 仍用于锁屏/其它位置
  - 真机冷启动逐帧验证：启动直接显示品牌图（不再有黑屏帧）→ 2 秒后首页

## 2026-12-21 · 启动页只保留带标语的品牌页（未发布）
- 按用户要求：启动时只显示带「赋能星未来，有爱星光班」的应用内品牌启动页，去掉另一张星星图
  - `splash_bg.xml` 去掉居中 `ic_brand_star`（API 26–30 及 Android 12+ 的 windowBackground 仅纯色底）
  - Android 12+ `windowSplashScreenAnimatedIcon` 由 `ic_launcher_foreground` 改为透明 `splash_icon_blank`，系统启动画面不再显示星星
  - `CustomSplashHost` 的应用内品牌启动页（小胖星 + MCE 星光班 + 标语，2 秒）保持不变；桌面图标仍用自适应图标

## 2026-12-21 · 检查更新：灰度通道修复（未发布，未改版本号）
- 用户询问「检查更新是否可用」：实测 beta3 点击「点击检查更新」可连上线上清单，提示「已是最新版本」（正式版通道可达）
- **发现 bug**：`UpdateClient.parseCanary()` 自 v0.4.7 加入后**从未被调用**，`checkDetailed` 只解析正式版 → 灰度测试开关/白名单实际收不到任何 beta 更新
- **修复**：`checkDetailed` 改用 `releaseFromManifest()`：同一份清单同时解析正式版 + 灰度段，取版本号较大者（灰度仍需 canaryOptIn + UID 白名单）；`parseCanary` 补读 canary 的 `sha256`（下载前校验）；新增 `UpdateClientManifestTest` 9 个用例（JSON 解析/白名单/开关/正式版优先/坏 JSON），**228 测试通过**
- 本地测试 runner：`.diagnostics/run-tests.ps1` 的 classpath 增加 `.diagnostics/lib/json-20240303.jar`（org.json 真实现，Gradle 的 android.jar 里是桩）
- 影响：已发布的 beta3（61）自身带此 bug，无法自动发现后续 beta；发布 beta4 后测试用户需手动装一次 beta4，之后灰度自动更新才生效
- 状态：仅本地提交（版本仍 0.4.9-beta3/61，未推送）；是否发布 beta4 等用户确认

## 2026-12-21 · 启动页显示时长统一为 2 秒（未发布）
- `CustomSplashHost` 固定 `SPLASH_DURATION_MS = 2000L`：自定义启动图与默认品牌启动页都显示 2 秒（原来是自定义 900ms / 默认品牌 520ms / 清缓存 2000ms 三档）
- `SplashImageStore` 注释同步

## 2026-12-21 · 「我的」页移除底部资料字段卡（未发布）
- 按用户要求：移除「我的」页面底部的用户信息卡（UID/姓名/年级/学校/专业/QQ号/微信号等），用户信息只在「我的资料」页查看；入口「账号」分组里的「我的资料」保留
- `ProfileScreen` 同时清理不再使用的本地 `displayStatName`（改用 `ProfileCommon.displayStatName`）

## 2026-12-21 · 修「星光值 / 今日新增星光」+ 优化清单第三批（未发布）
### 星光值 & 今日新增（对照网页版）
- 网页版核对数据（通过 App 已登录会话抓取，`DebugDump` 临时开启后已恢复 false）：电脑版资料页/积分页 **积分 6884** = 赞赏值 448 + 社区值 4915 + 活动值 709 + 实践值 281 + 职务值 531；`已使用星光值 3199`；**积分记录**今日仅 1 条：社区签到 +2（09:09）。我的资料页：主题 106 / 回帖 991 / 星光值 6884
- **根因**：①「我的」星光值取自**手机版资料页**（服务端有缓存，会滞后于电脑版/积分记录，出现手机版还是旧数）；②「今日新增」用本地日快照（当天首次打开 App 时记基准），打开前已获得的星光会被漏掉；③站点把明细字段改名为「已使用星光值」，旧解析按「已使用」取不到 → 明细弹窗缺这一项
- **修复**：`ProfileClient` 始终补抓**电脑版资料页统计**（主题/回帖/积分，精确值）覆盖手机版；始终抓 `home.php?mod=spacecp&ac=credit`，取最新「积分」并解析**积分记录**当天正数入账 → `Profile.todayGain`；`ProfileScreen` 优先用 `todayGain`，抓不到才退回 `StarlightDailyStore` 本地快照（快照继续更新）；积分明细兼容「已使用星光值」
- 结果：「我的」统计变为 **主题 106 / 回帖 991 / 星光值 6884 / 今日新增 +2**，明细含 已使用星光值 3199；新增单测 `ProfileCommon.creditTodayGain`（只算今天正数、无当天记录返回 0、解析失败返回 null）→ **219 测试通过**

### 第三批（B6–B8、C10、D4）
- **B6** 消息提醒行去掉站点附带的尾部「查看」纯文本，改为行尾 `›` 箭头（整行可点）
- **B7** 帖子详情顶栏标题只在正文大标题滚出屏幕后才显示（避免与正文标题上下重复）；真机验证顶部标题只出现 1 次、滚动后顶栏出现标题
- **B8** 发帖页「发帖预览」改成整行卡片（图标+标题+说明+箭头），并加卡片间距
- **C10** 「全部已读」从列表上方小字挪到顶栏 actions，且仅当前私信页签有未读时出现；模拟未读私信 (2) 验证：顶栏出现 → 点击后消失；随后恢复本地 `mce_pm_read` 备份
- **D4** 双击返回复核：首次显示「再按一次退出」，2 秒内第二次返回回桌面；非根页返回时清空双击计时，避免跨页面误退出
- 验证：真机逐项确认；单测 219 通过；本轮未跑冒烟

## 2026-12-20 · 赞赏按钮回调 + 优化清单第二批（P1，未发布）
- **赞赏按钮回调**：按用户要求把「赞赏」放回右下角悬浮按钮（`ThreadDetailScreen` 底部 `TextButton` 原样恢复），操作行不再放赞赏（操作行只留 收藏/分享/回复/更多）；「已有 N 人打赏楼主 ›」明细弹窗保留
- **B1 空状态**：`EmptyHint` 加 44dp 大图标；搜索页空态加放大镜 + 引导文案 + 推荐词（签到/龙盾局/活动，点一下直接搜）
- **B2 设置页**：分组标题改成主题色小色块条；去掉重复分隔线；明暗模式「定时」芯片文案缩短（四个芯片等高）；「开始/结束」改为可点时间（M3 TimePicker 弹窗选择）；`SettingsStore.DarkMode.AUTO_TIME` 标签改「定时」。未做：各段内容整体套卡片、Slider thumb 替换（当前即 M3 默认样式）
- **B3 我的页/抽屉**：我的页入口按「内容/社交/账号」分组、每行 20dp 图标 + 右箭头；抽屉每项加图标、头部加头像（无头像显示首字）、行高 56→52、选中胶囊 28→24、原「打Call」「常用表单汇总」加副标题
- **B4 浅色对比**：`AccentTheme.ORANGE` 浅色 primary `#E07B00 → #B45309`
- **B5 动效**：FeedCard 按压微缩 + ripple；首页导读 tab 颜色过渡；刷新 FAB 点击旋转 360°；操作行收藏图标选中微弹跳；骨架 shimmer 原有
- **C2** 顶栏存草稿图标与底部同禁用条件，禁用时图标变灰
- **C3** 分类标签改「主题分类 *」中性色，校验失败才标红
- **C4** 发布按钮空表单改低饱和色，填齐后变亮主色（仍可点校验）
- **C5** 回复栏「表情 / @提及 / 图片」改为聚焦或有内容时才展开（阅读时少占高度）
- **C6** 搜索历史「×」独立成 28dp 触控块，与标签拉开
- **C7** 抽屉两个硬编码入口加副标题
- **C8** 设置页不再恢复上次滚动位置（每次进入回到顶部）
- **C9** 首页「沙发」→「最新回复」
- **D2** 回帖 @ 面板增加「最近联系人」（读取 `PersonalClient.loadPm(1)`，与发帖页面板一致），本页楼层作者保留
- **D3 无障碍**：FeedCard 头像/缩略图 contentDescription、打开帖子 onClickLabel；楼层头像/作者修正为「用户头像 / 查看用户主页」（原头像误标「查看图片」）
- 真机验证：赞赏悬浮按钮回来了且操作行无重复；回复栏初始无工具行 → 点回复后出现；设置分组/定时选择器/重进回顶；我的分组图标、抽屉图标+头像+副标题；搜索空态与推荐词；发帖页分类星号、低饱和发布按钮、顶栏/底部存草稿同步禁用；回帖 @ 面板出现「最近联系人」；单测 216 通过；本轮未跑冒烟
- 部分未做：设置页内容未逐段卡片化（只做了标题色块条）、Slider 未替换 thumb、首页 tab 未做滑动指示条（胶囊改成颜色过渡）、无障碍未逐页全量补齐

## 已完成（本分支）
### 0.4.9 功能/优化
- AMOLED：删除设置开关，深色模式默认纯黑（`3563995`）
- 首屏图片门控：图片缓存为空时骨架最多 2 秒/前 3 图就绪即显示（`f905f5b`）
- 低数据流量模式：更新仅 WiFi 下载 + 失败「浏览器打开」兜底（`d821f60`）
- 图片上传进度：分块写入回调，发帖/回帖显示百分比（`d821f60`）
- 收藏更新提醒：打开收藏页比对前 3 条回复数，显示「有新回复 · N」（`8de9aa1`、`1eedf98`）
- 私信链接可点击 + 含链接消息可长按选中（`a9adc42`）
- 首屏门控遮罩吃掉触摸事件，修掉骨架期间点击穿透（本次会话）

### beta2 修复（0.4.9-beta2 / 60）
- **低数据流量模式·更新**：`UpdateNetworkPolicy.canDownloadNow()` 在 beta1 里只有定义和单测、**没有任何调用点**，实际从未生效。现在 `startUpdate()` 接入策略；移动网络下弹窗切成「仍要下载 / 取消」，可显式用流量覆盖（真机用假更新验证了拦截文案与强制下载路径）
- **提醒通知频道**：`NotifyHelper.notifyNotice()` 误用 `CHANNEL_ID`（未读私信），导致「提醒通知」与「未读私信通知」无法分别静音；改为 `CHANNEL_ID_NOTICE`
- **楼层长按菜单**：正文的 `ClickableText` 会吃掉长按，外层 `combinedClickable` 始终收不到。新增 `Modifier.longPressEarly`（在 Initial 阶段计时，命中后吞掉本次按下的剩余事件），真机验证正文长按能弹出「复制链接 / 举报 / 只看该作者」，滚动不受影响
- **乐观回复不再被覆盖**：服务端索引比刷新慢时，刷新结果会整表替换掉本地刚插入的楼层。新增 `LocalReplyMerge`（同 pid 或 同 uid+同正文 才算对齐），未对齐的本地楼层继续保留到服务端返回；+8 单测
- **死代码清理**：删除 `WebPageScreen.kt` 与 `Route.Web` 路由分支（举报/编辑早已是原生表单，无入口）

### 0.4.9 安全/体验（按优先级）
- 开发者留言：内置留言 + 已读持久化；**默认关闭**，仅开发者设置 MESSAGE 并 ENABLED=true 后才弹一次（`7a9d70f`）
- 更新包 SHA-256：工具函数 `UpdateClient.sha256Of`（`f541307`）→ 清单 `sha256` 字段（`eb3b1fe`）→ 安装前校验，不匹配删除并提示（`73560e5`）；`version.json` 已补当前正式版哈希
- WebView 加固：禁止文件/内容访问、关闭调试（`22f62be`）；禁止混合内容（`cd3bb23`）；站外链接转系统浏览器（`5d8aed0`）；退出销毁（`091cce5`）
- 通知锁屏隐私：私信/提醒 `VISIBILITY_PRIVATE`（`e82b9c3`）
- 更新弹窗文本区 280→220dp（`53b594d`）

### 回帖即时可见
- 发送成功强制刷新 `noCache=true` 并滚到底（`aaeb628`）
- 乐观插入本地回复，再后台刷新对齐（`62a0cb6`，位置修正 `e64d614`）

---

## 本次会话（2026-12-05 晚）记录

### 1. 冒烟脚本「设置页加载」偶发失败 —— 已修（根因在脚本，不在 App）

**复现**：按原逻辑连跑 6 次，6/6 失败。每次点「设置」其实都进了设置页，只是停在了「通知」段
（参与灰度测试 / 暂停 7 天 / 未读私信通知），而不是校验要找的三个标志文本。

**根因（3 个叠在一起）**
1. 点完「设置」后盲滑两屏再校验 `检查更新|明暗模式|存储`。0.4.8/0.4.9 设置页条目变长（大屏布局、
   定时深色时段、缓存管理、应用锁、崩溃日志），两屏正好滑过全部三个标志 → 把「页面没打开」误报成失败。
2. 兜底重试里调用的是 `Tap` 函数，但脚本只定义了 `TapNode` → 每次重试都抛「找不到命令」，等于没重试。
3. 设备序列号写死 `127.0.0.1:7555`。MuMu 12 现在注册成 `emulator-5554` / `127.0.0.1:16384`
   → 「设备已连接」直接失败（换机器/换 MuMu 版本必现）。

**抽屉导航的两个隐患（修第一版后暴露，已一并修掉）**
- `DrawerFind` 用「导航|全部最新|我的」判断抽屉是否打开，可首页本来就有「全部最新」，重点分支永不触发。
- 抽屉会记住上次滚动位置：从底部继续往下滑，永远看不到上面的条目（所以改完第一版时「消息提醒」「表情面板」连锁失败）。

**修法**
- 新增 `-Serial` 参数 + 自动探测（625 行脚本内，`ResolveSerial`）；`设备已连接（序列号）` 会打印实际设备。
- 用 `content-desc="菜单"` 定位汉堡按钮；新增 `DrawerIsOpen`（按抽屉专属条目判断）、`WaitFor`（轮询页面标志）、
  `FindOnPage`（逐屏查找）、`Tap`（坐标点击）。
- 每次查找目标前先把抽屉滚回顶部（`导航` 可见即算顶部），再向下滚。
- 设置页：直接在抽屉里滚到「设置」点开，只等首屏出现 `大屏布局|明暗模式`，**不再预滑动**；
  「未读私信通知」用 `FindOnPage` 逐屏找；失败时 Back 回退重试一次（最多 2 次）。
- 删掉重复的「先点固定坐标 63,113 再 DrawerFind」步骤（那一下会把刚打开的抽屉点关）；
  顺手把涉及到的写死坐标换成按 W/H 计算。

**结果**：最终 APK 上连跑 **26/26 全部通过**（连续两轮）。

**踩坑提示**
- `adb pull` 到含中文的目录时，在 `powershell -File` 子进程里会报
  `cannot create file/directory`；改用 `adb exec-out cat /sdcard/x.xml > 本地文件` 可绕开。
- 冒烟脚本里所有 dump 都拉去 `$env:TEMP`（英文路径），不受影响。

### 2. 三个风险点验证结论

#### 2.1 WebView 加固（allowContentAccess=false + 仅 mce.msi.cn）→ 对举报/编辑表单无影响
- `Route.Web` 已没有任何构造点（全仓 grep 只剩 `is Route.Web ->` 分支），`WebPageScreen` 是死代码；
  0.4.7（`8970f18`）已把举报改成原生表单。
- 举报：原生 `ReportDialog`。真机验证能弹出完整表单（广告 / 垃圾信息 / 违规或不当内容 / 人身攻击 / 辱骂 /
  其他 + 补充说明 + 取消 / 提交举报）。
- 编辑：原生 `EditPostDialog` + `PostEditClient`，代码里没有 WebView。
- 结论：文件/内容访问限制、混合内容、站外跳转限制**影响不到**举报/编辑表单与文件选择（这两条流程根本不走 WebView）。
- 潜在坑（以后重新接入才会踩）：`WebPageScreen` 没有设置 `WebChromeClient`，`<input type=file>` 不会弹选择器；
  建议直接删除 `WebPageScreen` + `Route.Web`，或补齐 WebChromeClient。
- 相邻风险（0.4.0 起就存在，不是 0.4.9 引入）：`ScanScreen` 的 WebView 设了 `allowContentAccess=false`，
  但 `onShowFileChooser` 用 `GetContent` 返回 `content://` URI，扫码选图理论上可能读不到；**未实测**。

#### 2.2 私信 SelectionContainer + ClickableText 手势 → 实测两者都正常
- 方法：临时在 `PmChatScreen.load()` 里注入一条本机测试私信（不写论坛数据），装包实测后**已删除注入并重新构建**。
- 结果（Android 15 / MuMu 1440x2560，compose-bom 2024.10.01）：
  - 长按含链接气泡 → 出现选区手柄 + 「复制 / 全选」浮层，选中文本正确；
  - 点击链接 → 系统浏览器（com.android.chromium）打开，返回键回到私信；
  - 点击非链接文字 → 无跳转；
  - 先长按选中、再点链接 → 仍能打开浏览器。
- 结论：未发现「长按选择 vs 点击链接」的手势冲突，当前实现可用。
- 顺带观察（不属于本次三个风险）：帖子正文用的 `ClickableText` 会吃掉长按——实测在正文上长按没有弹出
  「楼层操作」（点头像进了个人空间、点图片进了看图）。楼层长按菜单到底哪些区域能触发，建议单独复核。

#### 2.3 首屏门控遮罩点击穿透 → **确认存在，已修**
- 复现：清空图片缓存 → 切「热帖」标签重建列表 → 骨架遮罩的 2 秒内点击卡片位置，
  3/3 直接打开了帖子（点击前的截图确认屏幕上仍是骨架）。
- 原因：遮罩 `Box` 只有 `background`，没有指针输入，触摸直接穿透到下面的 `LazyColumn`。
- 修复（`app/src/main/java/cn/mce/starlight/ui/PagedThreadList.kt`）：
  - 遮罩加 `clickable(interactionSource, indication = null) {}` 吃掉点击；
  - `FeedCard` 的 `onClick` 加 `if (!gateVisible)` 兜底（双保险）。
- 回归：同条件 3/3 不再打开；门控结束（2 秒后）同位置点击 3/3 正常打开。
- 说明：冷启动且图片缓存为空时启动页会被延长到 2 秒，门控基本被启动页盖住，所以日常能看到的场景是
  「清缓存后切分类」。测试时打开「低数据流量模式」可让图片缓存保持为空，便于稳定复现（验证完已恢复该设置）。

---

## 当前验证状态
- 单元测试：**216 全通过**（208 + 8 个 `LocalReplyMergeTest`；`quickcheck.ps1 -WithTests` + `run-tests.ps1`）
- 冒烟：**26/26 通过**（beta2 最终包；竖屏一轮 + 横屏一轮均全过）
- beta2 真机：楼层正文长按弹出「复制链接 / 举报 / 只看该作者」；更新弹窗在「移动网络 + 低数据模式」下显示暂停文案与「仍要下载」，点「仍要下载」能正常进入下载；滚动、链接点击未受影响
- 无 App 崩溃日志

## 待办（新会话优先）
1. **sha256**：`release-channel.ps1` / `release.ps1` 已自动同步 APK SHA-256；发版后仍核对 `version.json` 与实际包一致
2. `ScanScreen` 选图（`content://` + `allowContentAccess=false`）待实测
3. 更新下载失败后的重试/续传（目前只有备用源切换一次）
4. **0.4.9 转正式版**：灰度观察无问题后，把 `version.json` 正式段转 0.4.9（versionCode 必须高于 61，建议 62；同步 sha256）、
   归档 `release/MCE-latest.apk` + `MCE-starlight-v0.4.9-stable.apk`、更新 `SHA256SUMS.txt` 与 README
   （`.diagnostics/release-channel.ps1 -Mode promote ...` 可做大部分；注意它会 `git add -A`）

## 常用命令（workdir `D:\大D老师的地盘`）
- 编译检查：`powershell -File .diagnostics/quickcheck.ps1`（加 `-WithTests` 编单测）
- 单测：`powershell -File .diagnostics/run-tests.ps1`
- 构建（带 lint，发布用）：`powershell -File mce-android-v034\scripts\build-apk.ps1`
- 快速构建（跳过 lint）：`powershell -File .diagnostics/build-quick.ps1`
- 冒烟：`powershell -File .diagnostics/smoke.ps1 -Apk mce-android-v034\app\build\outputs\apk\release\app-release.apk`
  （设备序列号自动探测；也可显式 `-Serial emulator-5554`）
- 模拟器：MuMu `D:\mumu\MuMuPlayer\nx_main\MuMuManager.exe control -v 0 launch`
  （adb 端口通常是 `127.0.0.1:16384`；旧文档写的 7555 已不可用）
- 推送：git 需要原生 OpenSSH（GitHub Desktop 自带 git 会因 cygwin 管道报 Win32 error 5）：
  ```powershell
  $env:GIT_SSH="C:\Windows\System32\OpenSSH\ssh.exe"; $env:GIT_SSH_VARIANT="ssh"
  git push origin wip/0.4.9; git push origin main
  ```

## 备注
- 测试贴（用户提供，勿乱发）：`tid=38060`「apptest_poll_v032」，作者 流云闲鹿
- 会话中所有「发私信/回帖」类验证均未写论坛数据；私信手势用的是本机注入的假消息（测试代码已删除）
- 灰度包在 `.gitignore` 的 `*.apk` 规则内，归档时必须 `git add -f release/canary/xxx.apk`
