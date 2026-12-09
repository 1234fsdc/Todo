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

## 未做
- release 版 APK（需签名密钥）
- 真机验证（无实体设备连接，只在模拟器验证）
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

## 待办
- [ ] 下载 Gradle 8.13
- [ ] 下载 JDK 21
- [ ] `gradle wrapper` 生成 wrapper
- [ ] `assembleDebug`
- [ ] 验证 APK
