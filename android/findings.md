# 发现与决策

## 原项目事实
- 29 个文件，5 个 JS 模块，2 个页面（`pages/todos`、`pages/ai-write`）
- 存储全在 `wx.setStorageSync`，无后端
- AI：`https://apihub.agnes-ai.cn/v1`，模型 `agnes-2.5-flash`，OpenAI 兼容
- 设计语言：「纸质手账」——米白纸 `#F2EDE2` + 靛蓝墨水 `#3E68A8`，衬线标题，胶带贴纸装饰

## 原项目里的问题（未照搬）
1. **存储键不一致**：`app.js` 用 `'darkMode'` / `'userInfo'`，`utils/storage.js` 却定义 `dark_mode` / `user_info`。两边永不互通，深色模式实际从未持久化生效。新的 `Store.kt` 统一成 `dark_mode`。
2. **API key 明文硬编码**（`utils/ai-api.js:7`），且已随源码提交。用户决定继续保持硬编码。
3. **`category: '全部'` 双重语义**：既是一个分类值，又是「不过滤」哨兵。为保持数据结构兼容，原样保留。

## 环境事实
- 本机 **无 Android SDK**，靠 `C:\app\AndroidSdk` 新建安装
- 本机只有 **JDK 25**，AGP 8.7 只支持到 21 → 额外下 JDK 21
- `C:\app` 根目录**不可写**，需 UAC 提权建子目录并 `icacls` 授权
- **`dl.google.com` 的 HTTPS 被阻断**（直连和默认代理都 000），HTTP 可达
  → sdkmanager 用 `SDKMANAGER_OPTS` 走 clash 7890；Gradle 用 `systemProp.https.proxyHost`
- `cmdline-tools` 从腾讯镜像下载（`mirrors.cloud.tencent.com`，200）

## 技术选择
- HTTP 用 `HttpURLConnection`（stdlib），不引入 OkHttp / Retrofit —— 一个接口不值得加依赖
- JSON 用 `org.json`（Android 内置），不引入 Gson / Moshi
- 图标用 Unicode 字形（`✦ ✎ ★ ☆ ✕ ↺ ☰ ✓`），不引入 material-icons-extended（几 MB）
- 状态用单一 `AndroidViewModel` + Compose `mutableStateOf`
