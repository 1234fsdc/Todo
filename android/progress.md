# 进度

| 时间 | 动作 | 结果 |
|---|---|---|
| 18:25 | 建 `C:\app\AndroidSdk`（UAC 提权 + icacls 授权） | 成功 |
| 18:26 | 从腾讯镜像下 cmdline-tools（138 MB） | 成功 |
| 18:30 | 解压到 `cmdline-tools/latest` | 成功 |
| 18:34 | sdkmanager 走 clash 代理装 `platform-tools` + `platforms;android-35` + `build-tools;35.0.0` | 成功，exit 0 |
| — | 建 JDK 21 / Gradle 下载任务 | 进行中 |
| — | 写工程骨架（gradle 配置 + manifest + 资源） | 完成 |
| — | 写 Kotlin 源码 7 个文件 | 完成 |
| 18:32 | 下 JDK 21（本机只有 JDK 25，AGP 不支持） | 成功 |
| 18:50 | 下 Gradle 8.13（官方源截断到 122 MB，换腾讯镜像重下） | 成功 |
| 19:00 | **`assembleDebug` BUILD SUCCESSFUL**（2m58s，35 tasks） | **成功，9.2 MB APK** |
| 19:03 | `gradle wrapper` 生成 gradlew + wrapper jar | 成功 |
| 19:16 | 装 emulator + `system-images;android-35;default;x86_64` | 成功 |
| 19:17 | 建 AVD `test35`（Pixel 6 / API 35），45s 启动 | 成功 |
| 19:17 | `adb install` → Success，启动 pid 2131 | 成功 |

## 实机验证（模拟器 Pixel 6 / API 35）

| 验证项 | 方法 | 结果 |
|---|---|---|
| 双 Tab 渲染 | 截图 | ✅ 中文正常，纸质手账配色还原 |
| 添加待办 | 输入 → 点添加 | ✅ 写入 SharedPreferences |
| 持久化 | `am force-stop` 后重启 | ✅ 数据仍在 |
| 勾选完成 | 点勾选圈 | ✅ 删除线 + 统计更新 + 出现「删除」按钮 |
| 排序 | 新建未完成项 | ✅ 未完成在前、已完成在后 |
| AI 排轻重缓急 | 真调 `apihub.agnes-ai.cn` | ✅ 返回「【一般】Buy milk…」 |
| AI 生成待办 | 输入 `team meeting tomorrow morning` | ✅ 生成「团队会议（明天上午）」+ 自动选「工作」 |
| 保存 AI 结果 | 点保存待办 | ✅ 出现第 2 条待办 |
| 崩溃 | `logcat -b crash` | ✅ 0 条 FATAL |

## 产物
- APK：`app/build/outputs/apk/debug/app-debug.apk`（9.2 MB，debug 签名）
- 包名 `com.wxtodo.app`，minSdk 24 / target 35

## 踩过的坑
1. `C:\app` 根不可写 → UAC 提权建子目录 + `icacls` 授权
2. `dl.google.com` HTTPS 被阻断（只有 HTTP 通）→ sdkmanager 走 `SDKMANAGER_OPTS` 代理
3. `services.gradle.org` 下到 122 MB 截断 → 换腾讯镜像
4. 路径含中文 `项目2606` → AGP 拒绝；junction 无效（canonicalPath 解析回中文）→ 加 `android.overridePathCheck=true`
5. `adb input tap` 靠截图估坐标连点空两次 → 改用 `uiautomator dump` 取真实 bounds

## 第三轮：Standards 轴纯结构重构（2026-12-09）

用户要求把审查里 Standards 轴的结构问题也修掉。净减 43 行（+115 / −158）。

| 问题 | 处理 |
|---|---|
| `Chip`（TodosScreen）与 `CategoryTag`（AiWriteScreen）逐行重复 | 抽出 `CategoryChip.kt` 共用，两个私有实现删除 |
| `AiApi` 的排序比较器与 `Store.sortTodos` 重复两份 | `sortTodos` 提到 `Store.companion`，`AiApi` 直接复用 |
| `Store` 里 JSON 读写模板重复 6 处 | 收成 `readArray`/`writeArray`/`readStrings`/`writeStrings` 四个私有函数 |
| `Store.filterByCategory` 零调用者 | 删除，逻辑由 `AppViewModel.visibleTodos` 单独承担 |
| `AiApi` 硬编码 `listOf("工作","生活","学习")` | 改为 `Store.SELECTABLE_CATEGORIES` |
| `AppViewModel` 13 个 `mutableStateOf` 承担三件事 | AI 页 5 个总是一起变的字段捆成 `GenerationState`（修 Data Clumps） |
| `deleteCompleted(): Boolean` 返回值无人消费 | 改为 `Unit` |
| `history.take(10)` 魔数 | 提到 `Store.HISTORY_VISIBLE` |
| `notify()` 与私有 `snack()` 完全重复 | 删除 `notify`，改成语义化的 `copied()` 复用 `snack` |

顺带修掉上一轮遗留的 4 条：
- `window.statusBarColor` / `navigationBarColor` 在 targetSdk 35 上是空操作 → 删除，颜色交给 `themes.xml`
- `SideEffect` 每次重组写 window → 改 `LaunchedEffect(vm.darkMode)`
- 深色模式冷启动闪白 → 新增 `res/values-night/themes.xml`
- `SideEffect` 未使用的 import 清理

验证（模拟器 Pixel 6 / API 35）：
- 重编 `BUILD SUCCESSFUL`，`statusBarColor` 弃用警告消失 ✅
- 待办页 9 个分类 chip 渲染、数据完整 ✅
- AI 页分析卡片缓存命中 ✅
- 生成 → 保存 → 跳转待办页，新待办入库 ✅
- 深色开关来回切换、`dark_mode` 落盘 ✅
- 0 崩溃 ✅

## 第四轮：独立审查发现的缺陷修复（2026-12-09）

对 `1f70ef4` / `bf18609` 做的独立审查回来 8 条。逐条对照现版代码验证后，**修了 6 条，否掉 2 条**。

修复：

| 问题 | 修复 | 验证 |
|---|---|---|
| `loadedSig` 在 `finally` 里设置，失败也算「已加载」→ 一次网络抖动后错误文案永远不再刷新，磁盘里的好结果再也读不到 | 改为仅在成功时记指纹；失败时 `loadedSig = null`，缓存与重试路径保持可达 | 代码级 |
| 分析进行中切回 AI 页会因 `analysisLoading` 直接 return，新指纹永不请求 | `finally` 里比对当前指纹，不一致就补一次 `loadAnalysis()` | 代码级 |
| 「重新生成」无并发守卫，双击会发两次请求、历史里出现重复行 | `generate()` 开头 `if (gen.isGenerating) return`，按钮同时 `clickable(enabled=...)` | 代码级 |
| **`readArray` 任一条坏数据 → 返回空表 → 下次写入把整表覆盖成空（丢数据）** | 逐元素 `runCatching` 解析，坏的一条只跳过它自己 | 注入 `"oops-bad-element"` 后 6 条待办全部保留，新增后共 7 条，坏元素被丢弃 ✅ |
| `input` / `inputCategory` 用 `remember`，旋转屏幕丢输入 | 改 `rememberSaveable` | 代码级 |
| `catch (Exception)` 吞掉 `CancellationException`，误报成网络失败 | 前置 `catch (e: CancellationException) { throw e }` | 代码级 |

**否掉 2 条**：
- API key 硬编码 —— 用户已明确选择该方案，不在修复范围
- 「快捷分类应包含『全部』」—— **审查判断有误**。原版 `pages/todos/index.wxml:51` 就是 `wx:if="{{item !== '全部'}}"`，快捷分类本来就不含「全部」，默认值 `newTodoCategory: '全部'`。现版与原版一致，改了反而破坏保真

## 未做
- release 版 APK（需签名密钥）
- 真机验证（无实体设备连接，只在模拟器验证）



## 代码审查后修复（2026-12-09）

双轴审查（Standards / Spec）共出 26 条。按用户选择 A+C，只修按下述范围：

| 问题 | 修复 |
|---|---|
| `loadAnalysis` 在缓存检查前就 `return`，缓存**永不命中** | 改为记录 `loadedSig`，同一批待办才短路；磁盘缓存真正可达 |
| 单条待办删除无确认（原版有 `wx.showModal`） | 加 `ConfirmDialog` |
| 清除已完成无确认 | 加 `ConfirmDialog`，显示动态条数 |
| 清空历史无确认 | 加 `ConfirmDialog` |
| 工程内提交了本机专属 clash 代理 | 移到 `~/.gradle/gradle.properties`，仓库里只留通用配置 |

验证（模拟器 Pixel 6 / API 35，重编重装后）：
- 删除单条 → 弹「确认删除 / 确定要删除这个待办事项吗？」，取消不删、确定才删 ✅
- 清除已完成 → 弹「确定要删除 1 个已完成的待办吗？」✅
- 清空历史 → 弹「确定要清空历史记录吗？」✅
- 分析缓存 → 新增待办后分析自动更新（`Buy milk` → `Fix bug now`）✅
- 0 崩溃 ✅

**仍未修的 Spec 偏差**（本次未在 A 范围内）：
- 新待办默认分类是「工作」而非「全部」，且快捷分类排除「全部」→ 无法创建无分类待办
- 历史列表渲染 20 条，原版只显示 10 条
- 保存 AI 结果后不跳转待办页
- 复制成功无提示
- 输入框缺 2000 字上限、快捷添加缺回车提交
- 深色模式 `toggleDarkMode` 零调用者（原版同样不可达）
- 无障碍：★/✕ 按钮约 28dp，低于 48dp，无 `contentDescription`

## 第二轮修复：剩余 Spec 偏差（2026-12-09）

上面 7 条全部修掉：

| 偏差 | 修复 | 实机验证 |
|---|---|---|
| 新待办默认「工作」而非「全部」 | `inputCategory = Todo.ALL` | 新建后存储 `category=全部` ✅ |
| 历史渲染 20 条 | 渲染改为 `history.take(10)`，存储仍 20 | 代码层面（需 11+ 条才能实测） |
| 保存 AI 结果不跳转 | `saveResult(): Boolean` + `onSaved` 回调切 Tab | 保存后自动落到待办页 ✅ |
| 复制无提示 | `vm.notify("已复制到剪贴板")` | Toast 通道已验证（同机制）✅ |
| 缺 2000 字上限 | `onPromptChange` 里 `take(2000)` | 代码层面 |
| 快捷添加缺回车提交 | `KeyboardOptions(ImeAction.Done)` + `KeyboardActions` | `keyevent 66` 提交成功 ✅ |
| ★/✕ 按钮 28dp 无描述 | 改 `size(48.dp)` + `contentDescription` | uiautomator 量到 126×126px = 48dp ✅ |
| 深色模式无入口 | 标题栏 ☾/☀ 按钮切换 | 主题切换 + `dark_mode=true` 持久化 ✅ |
| 状态栏图标不跟随 | `WindowCompat.getInsetsController().isAppearanceLightStatusBars` | 深色下图标白色可读 ✅ |

重编 `BUILD SUCCESSFUL in 34s`，重装后 0 崩溃。
（`statusBarColor` / `navigationBarColor` 在 API 35 有弃用警告，功能正常。）


## 推送
- 工程移入 `Todo/android/`，提交 `1f70ef4` 推送到 `1234fsdc/Todo`（公开仓库）
- 远端核验：HEAD = `1f70ef4...`，`android/` 目录完整，无 `local.properties` / `build/` / `.gradle/`，`gradle.properties` 无代理配置

```
android/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties          # 含 clash 代理配置
├── task_plan.md / findings.md / progress.md
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/values/{strings,themes}.xml
        └── java/com/wxtodo/app/
            ├── Store.kt        待办/分类/历史/分析缓存持久化
            ├── AiApi.kt        Chat Completions 客户端
            ├── Theme.kt        纸质手账配色
            ├── AppViewModel.kt 单一状态源
            ├── TodosScreen.kt  待办页
            ├── AiWriteScreen.kt AI 代写页
            └── MainActivity.kt 底部导航 + 入口
```

## 第五轮：Standards 轴结构收敛（2026-12-09）

`fc4691b` 做过一轮；`e56aa68` 的缺陷修复又在上面加了代码，这轮把残留的四项收掉，行为全部不变。

| 项 | 改动 |
|---|---|
| `stats` 是独立状态，`refresh()` 里 `store.todos()` 和 `store.stats()` 各读一遍磁盘（后者内部再解析一次全表） | 改成从 `todos` 推导的 `val stats: Stats get()`；删 `Store.stats()`。少一次磁盘读、少一份可能对不上的状态 |
| 「可选分类」两处定义：UI 里 `categories.filter { it != Todo.ALL }`（2 处）+ `Store.SELECTABLE_CATEGORIES`（1 处） | 两处 UI 统一用 `Store.SELECTABLE_CATEGORIES` |
| `Store.setCategories()` 零调用者 | 删除 |
| `Store.writeStrings()` 只被 `setCategories` 用 | 删除 |
| `loadAnalysis` 注释写「含失败结果」，`e56aa68` 已改成失败不记指纹 | 注释改正 |

验证（模拟器 Pixel 6 / API 35，重编重装后）：
- `BUILD SUCCESSFUL`，0 编译告警 ✅
- 统计 6 待办 / 1 已完成 / 7 总计，与重构前一致 ✅
- 快捷分类 3 个（工作/生活/学习，不含「全部」），筛选栏 4 个（含「全部」）✅
- 新增待办后统计实时变 7/1/8，推导状态能触发重组 ✅
- 0 崩溃 ✅

## 第六轮：待办 App × Agent 接入（2026-12-10）

目标：让 agent 能读到 App 里的待办。原计划是 Worker + D1 + App 同步 + MCP + Skill 五段，全部落地。

### 落地内容

| 目录 | 内容 |
|---|---|
| `cloud/` | Cloudflare Worker + D1。`/todos` 可写（设备 token），`/agent/todos` 只读（只读 token） |
| `mcp/` | Python MCP server，3 个只读工具；`TodoStore` 抽象把后端藏在子类里 |
| `android/` | `SyncApi.kt` + 数据模型加 `updatedAt` / `deletedAt`，删除改软删 |

### 相对原计划的调整

| 原计划 | 实际 | 原因 |
|---|---|---|
| D1 表有 `note` / `priority` / `due_at TEXT` | 去掉 `note`/`priority`，`due_at` 改 `INTEGER`（epoch 毫秒） | App 里没有 note/priority，不造没人用的列；`dueDate` 是 `Long`，用整数免去转换 |
| 表里没有 `is_pinned` / `pinned_at` / `category` | **补上了** | 原 schema 会把置顶和分类丢掉 —— 同步一次这些字段全没 |
| 上传队列 | 改成每次全量 push | 按 id upsert 天然幂等，省掉队列和它的失序问题。待办上千条时再改增量 |
| `mcp` 装在本机 | 建独立 venv | 系统 PATH 上的 `python` 是 Hermes 内部 venv，更新重建会让 MCP 静默失效 |
| — | Worker 只读端点加 `id` / `due_before` | 「今天有什么」需要 `due_before`；`get_todo` 走主键而不是扫列表 |

### 踩过的坑

1. **git-bash 的 `curl -d` 按 GBK 发中文**，写进 D1 是乱码（`��ţ��`）。用 Python 以 UTF-8 重灌才对 —— 数据本身没问题，是测试工具的问题
2. **Cloudflare 拒 `Python-urllib` 默认 UA**（403，错误码 1010），MCP 必须自带 UA
3. **uv 自带的 python 构建（3.13.17）走 clash 代理时所有 HTTPS 都 `UNEXPECTED_EOF`**；系统 python.org 的 3.13 和 Hermes 的 3.14 都正常。venv 改用系统解释器重建
4. **`PYTHONPATH` 污染**：Hermes 的 pydantic 被跨环境加载，报 `ArgsKwargs`。MCP 配置里显式 `PYTHONPATH: ""`
5. **`hermes mcp add --env` 会被 `--args` 吞掉**，env 变成脚本的 argv。手工把 `env:` 段写进 config.yaml 才对
6. **mcp 2.x API 全改**：`FastMCP` → `MCPServer`，`structuredContent` → `structured_content`，`inputSchema` → `input_schema`

### 验证（都是跑出来的）

| 项 | 结果 |
|---|---|
| 无 token / 错 token 访问只读端点 | 401 / 401 ✅ |
| 中文、布尔、置顶、分类往返 | 全部正确（D1 里逐条核对）✅ |
| MCP 冒烟测试 | 3 工具、列表 / 搜索 / 单条 / 空结果 / 错误路径全过 ✅ |
| 飞行模式加 2 条 → 恢复网络 → 重启 | 云端 12 条含新增 ✅ |
| 云端改标题/分类/置顶 → 重启 App | 本地同步到「云端改过的标题 / 生活 / 置顶」✅ |
| 端上删除 → 同步 | 本地留墓碑可见 11 条，云端 agent 查询也不返回 ✅ |
| agent 问「我今天有什么」 | 真调工具、如实回答、主动说明 `due_before` 局限 ✅ |
| agent 搜不存在的「火星殖民计划」 | 明确说没有、给依据、标出没查的范围 ✅ |
| 后端不可达 | 返回 `{error}`，不假装成功、不崩 ✅ |

## 待办
- [ ] release 版 APK（需签名密钥）
- [ ] 真机验证（当前只有模拟器）
- [ ] 写入工具（create/complete）—— 计划里明确说等查询用顺了再加

