# 会话交接 · 0.4.9（2026-12-05）

## ⛔ 发布纪律（用户明确要求，2026-12-09）
- **未经用户明确同意，不得发布任何测试版 / 灰度版**：不改 `gradle.properties` 版本号、不改 `version.json`、
  不往 `release/canary/` 归档、不推送 `main`（推送 main 等于对灰度用户发版）。
- 允许做：本地改代码、编译、单测、冒烟、真机验证、本地提交。
- 需要发版时，先说明「要发什么版本、改了哪些、风险是什么」，等用户点头再动版本号与 `version.json`。
- 正式版发布同样需要用户明确指令。

## 仓库与分支
- 仓库：`D:\大D老师的地盘\mce-android-v034`
- 当前分支：`wip/0.4.9`（与 `main` 同一提交，均已推送）
- 版本：`0.4.9-beta2 / 60`（**已发布灰度**，2026-12-09；正式版仍为 0.4.8 / 57）
- 线上正式版：`0.4.8 / 57`（SHA256 `81B624F7A675016F831D96AE0905F27D2B617FD17825AF5126195DC7C142C864`）
- 灰度包：`release/canary/MCE-starlight-v0.4.9-beta2.apk`（SHA256 `D40308525A7C54F8C26A21E21FF54612DCD34463722C0EBBA58E4DBFDE53BC80`）

## 发布记录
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
1. **sha256**：下次发版必须同步 `version.json`，否则更新会被全部拦下
2. `ScanScreen` 选图（`content://` + `allowContentAccess=false`）待实测
3. 更新下载失败后的重试/续传（目前只有备用源切换一次）
4. **0.4.9 转正式版**：灰度观察无问题后，把 `version.json` 正式段转 0.4.9（同步 sha256）、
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
