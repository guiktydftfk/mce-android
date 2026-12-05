# 会话交接 · 0.4.9（2026-12-05）

## 仓库与分支
- 仓库：`D:\大D老师的地盘\mce-android-v034`
- 当前分支：`wip/0.4.9`（与 `main` 同一提交，均已推送）
- 版本：`0.4.9-beta / 59`（**已发布灰度**，2026-12-05；正式版仍为 0.4.8 / 57）
- 线上正式版：`0.4.8 / 57`（SHA256 `81B624F7A675016F831D96AE0905F27D2B617FD17825AF5126195DC7C142C864`）
- 灰度包：`release/canary/MCE-starlight-v0.4.9-beta.apk`（SHA256 `0CB9D10A6F67ED180BFA54A63C661F8E6F0DC88DBF9D61A6467C8596D5B7016F`）

## 发布记录
- **2026-12-05 · 0.4.9-beta / 59 灰度发布**（提交 `92828b0`，`main` + `wip/0.4.9` 已推送）
  - `version.json`：仅改 `canary` 段（versionName/versionCode/sha256/apk/notes），正式段保持 0.4.8 / 57 不动
  - 灰度名单：`2549, 3303, 4146, 2782`（沿用）
  - 灰度包 URL：`.../main/release/canary/MCE-starlight-v0.4.9-beta.apk`（`git add -f`，`.gitignore` 里有 `*.apk`）
  - 真机验证：安装后 `0.4.9-beta（59）· 灰度测试通道`，首页正常；应用内「设置 → 检查更新」返回「已是最新版本」，说明线上清单可达
  - 单测 208 全通过；代码与 26/26 冒烟通过的版本一致，只改了版本号

## 已完成（本分支）
### 0.4.9 功能/优化
- AMOLED：删除设置开关，深色模式默认纯黑（`3563995`）
- 首屏图片门控：图片缓存为空时骨架最多 2 秒/前 3 图就绪即显示（`f905f5b`）
- 低数据流量模式：更新仅 WiFi 下载 + 失败「浏览器打开」兜底（`d821f60`）
- 图片上传进度：分块写入回调，发帖/回帖显示百分比（`d821f60`）
- 收藏更新提醒：打开收藏页比对前 3 条回复数，显示「有新回复 · N」（`8de9aa1`、`1eedf98`）
- 私信链接可点击 + 含链接消息可长按选中（`a9adc42`）
- 首屏门控遮罩吃掉触摸事件，修掉骨架期间点击穿透（本次会话）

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
- 单元测试：**208 全通过**（`quickcheck.ps1 -WithTests` + `run-tests.ps1`）
- 冒烟：**26/26 通过**（最终代码，连续两轮；beta 只改版本号，未重跑冒烟）
- Beta 包：安装后版本 `0.4.9-beta（59）· 灰度测试通道`，首页加载正常；应用内检查更新返回「已是最新版本」
- 无 App 崩溃日志

## 待办（新会话优先）
1. **sha256**：下次发版必须同步 `version.json`，否则更新会被全部拦下
2. 低流量模式移动网络无「仍要下载」覆盖入口
3. 乐观回复在服务端延迟时可能被刷新覆盖消失
4. 复核「楼层长按菜单」可触发区域（正文上的长按会被 `ClickableText` 吃掉）
5. `WebPageScreen` / `Route.Web` 死代码：删除，或补 `WebChromeClient` 后再接回
6. `ScanScreen` 选图（`content://` + `allowContentAccess=false`）待实测
7. **0.4.9 转正式版**：灰度观察无问题后，把 `version.json` 正式段转 0.4.9（同步 sha256）、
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
