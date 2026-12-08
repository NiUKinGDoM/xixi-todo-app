# XiXiの待办清单 · 手机版（Android）

Kotlin + Compose **原生** Android 应用，不是网页套壳。独立仓库，与电脑版分别发版。

- 电脑版仓库：[NiUKinGDoM/xixi-todo-desktop](https://github.com/NiUKinGDoM/xixi-todo-desktop)
- 当前版本：**v1.0.4.6**（versionCode 50）
- 四段式版本号：末位由 `app/build.gradle.kts` 的 `vc % 11` 推导（vc=50 → `1.0.4.6`）

## 下载与安装

从 [Releases](https://github.com/NiUKinGDoM/xixi-todo-app/releases/latest) 下载 `xixi-todo-android.apk`：

- 需 Android 8.0（API 26）+，包名 `com.xixi.todo.nativeapp`
- 首次安装系统会问「安装未知应用」权限，允许后才能装
- 升级直接覆盖安装，待办数据不丢；覆盖前 App 会自己备份一份
- **不要**先卸载旧版再装新版——签名不一致会装不上（新版有签名指纹校验保护）

## 功能

| 功能 | 说明 |
|---|---|
| 待办管理 | 添加 / 编辑 / 完成 / 删除，置顶，长按多选批量操作 |
| 优先级 | 高 / 中 / 低，列表按优先级排序 |
| 截止日期 | 今天 / 明天 / 逾期自动换算显示 |
| 重复任务 | 每天 / 工作日 / 每周 / 每月 / 每年，完成后自动滚到下一次 |
| 提醒 | 到点弹系统通知；逾期每天一次；超过 6 小时的陈旧提醒不补发 |
| 通知点击 | 点通知直接打开 App 并回到待办页 |
| 筛选切页 | 底栏四段：全部 / 未完成 / 已逾期 / 完成；左右滑动也能切 |
| Liquid 玻璃 | 底栏灵动胶囊、真折射（AGSL RuntimeShader）、手绘图标、深浅色模式 |
| 震动反馈 | 点击 / 切页 / 完成待办都有轻震；设置里可关 |
| 数据备份 | 导出 JSON 到文件 / 从文件恢复，覆盖前自动备份 |
| WebDAV 云同步 | 坚果云等标准 WebDAV，手动上传/下载 + 自动同步（谁新用谁） |
| 应用内更新 | 启动自动检查、多节点串行、断点续传、签名校验、自动拉起安装器 |
| 更新日志 | 内置从第一版起的完整说明，折叠展示，不依赖网络 |

## 数据互通（与电脑版）

两端填**同一份** WebDAV 配置即可互通，不用另一个账号：

| 设置项 | 电脑版 | 手机版 |
|---|---|---|
| 服务器地址 | 设置 → 云同步 → 服务器地址 | 设置 → 云同步 → 服务器地址 |
| 账号 / 应用密码 | 同上（密码不是登录密码） | 同上 |
| 云端文件 | `xixi-todo/todos.json` + `todos.meta.json` | 同一份 |

- 一边改动自动上传（防抖 2 秒），另一边拉取即可看到
- **从云端下载＝用云端覆盖本地**、**上传到云端＝用本地覆盖云端**、自动同步＝谁新用谁
- 覆盖前自动备份；本地时间戳丢失时保护本地数据不被空云端冲掉
- 坚果云地址：`https://dav.jianguoyun.com/dav`，账号填邮箱、密码填「应用密码」

本地数据：`/data/data/com.xixi.todo.nativeapp/files/todos.json`（无需 root，设置里可导出）。

## 更新机制

1. **检查**：每次启动延迟 1.5 秒自动查；设置 →「检测更新」也能手动查。离线不查、不报错。
2. **节点**：jsDelivr 三节点串行读 `version-android.json`；某个节点返回旧版本（缓存脏）会跳过，
   不拿它判断「已是最新」；全脏才回退 GitHub API 发布列表。
3. **下载**：gh-proxy → gh.xmly → 官方直链串行；断点续传（`.part` + Range），
   关弹窗/切页面/锁屏都在后台继续下。
4. **校验**：包名 + 签名证书 SHA-256 双校验，对不上直接丢弃（防止被换成别的包）。
5. **安装**：校验通过自动拉起系统安装器；失败时提供「改用浏览器下载」兜底。

版本清单：[`version-android.json`](version-android.json)（`tag / version / apk / url / notes / published`）。

## 从源码构建

需要 **Android SDK 37.2**（`compileSdk=37` + `compileSdkMinor=2`）+ **JDK 21** +
**Gradle 9.6.0** + **AGP 9.5.3**（AGP 9 起 Kotlin 内置，不再单独 apply `kotlin-android`）：
Gradle 发行版与 JDK 放在 `C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/`，
构建前先 `export JAVA_HOME=<jdk-21.0.12 目录>`，否则 Gradle 找不到 java。

```bash
gradle assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

Debug 包用固定 debug 签名，签名指纹锚在
`app/src/main/java/com/xixi/todo/nativeapp/data/IntegrityPin.kt`。
**换签名密钥必须同步改这个文件**，否则应用内更新会拒绝安装（故意的）。

## 测试

```bash
python tools/check_liquid.py   # Liquid 玻璃静态检查（42 项）
python tools/audit_bugs.py     # 历史 bug 回归巡检（37 项）
```

真机/模拟器验证脚本在 `tools/`（截图统一输出到 `.tmp-shots/`，不写桌面）。

## 项目结构

```
app/src/main/java/com/xixi/todo/nativeapp/
├── MainActivity.kt              # 入口、主题、通知权限
├── data/
│   ├── TodoStore.kt             # 待办持久化（与桌面版同格式）
│   ├── TodoSync.kt              # WebDAV 同步
│   ├── ReminderScheduler.kt     # 提醒排程 + 通知
│   ├── UpdateChecker.kt         # 版本检查（多节点串行）
│   ├── ApkDownloader.kt         # 下载状态机 + 校验 + 安装
│   ├── IntegrityPin.kt          # 签名指纹锚点
│   └── Net.kt                   # 网络可用性
└── ui/
    ├── TodoApp.kt                # 主界面、更新流程
    ├── TodoScreens.kt            # 列表（轻量绘制，滚动优化）
    ├── TodoChrome.kt             # 顶栏 / Liquid 底栏胶囊
    ├── TodoDialogs.kt            # 设置 / 更新 / 更新日志弹窗
    ├── Changelog.kt              # 内置完整更新日志
    └── liquid/                   # Liquid Glass 实现
```

## 更新日志

### v1.0.4.6
- **优化**：底栏按钮加上徒步小记同款按压回弹 —— 按下选中胶囊鼓起、图标文字跟着放大，松手弹回并轻微过冲；连点两下回顶时每下都有反馈
- **优化**：太阳图标改成参数化对称绘制，8 条光芒严格对称，修掉其中一条射线看着歪的问题

### v1.0.4.5
- **优化**：去掉底栏玻璃的磨砂模糊，背后画面清晰可见，只剩真折射和色彩增艳，玻璃质感不变

### v1.0.4.4
- **优化**：去掉底栏、选中胶囊、添加钮那圈白色描边，玻璃边缘更干净，不再像套了个白框
- **优化**：长按底栏胶囊恢复官方放大手感，玻璃连同里面的图标文字一起放大，字不再被裁掉一半、上下溢出对称

### v1.0.4.3
- **新增**：软件内更新日志补上 v1.0.4.1 / v1.0.4.2 两条
- **优化**：README 版本号、构建说明与更新日志同步到当前版本
- **优化**：底栏玻璃开启色彩增艳（vibrancy），背后画面颜色更鲜活

### v1.0.4.2
- **优化**：安装包从 18.4 MB 瘦到 1.5 MB —— 开启 R8 代码压缩与资源缩减，并删掉两个从 11 月起就没被引用的宋体字体（各 3.4 MB）
- **优化**：压缩后逐项真机验证，列表、底栏玻璃折射、添加待办、设置页、云同步配置全部正常

### v1.0.4.1
- **修复**：旧版编译缓存在依赖升级后可能损坏导致构建失败，已清理并验证全新构建通过
- **优化**：液态玻璃底层库升级到 2.0.2，高光 API 同步适配，底栏观感与折射效果保持不变
- **优化**：编译工具链升级到 AGP 9.5.3 / Gradle 9.6.0 / Compose BOM 2026.11.01，编译 SDK 提到 37.2

### v1.0.4.0
- **修复**：选中胶囊像在底栏上挖洞、直接透到页面 —— 采样源补上底栏玻璃本体
- **修复**：卡片滚到底栏下面时胶囊那一格折射断层 —— 胶囊内外改为同一张画面
- **优化**：底栏玻璃导出合成结果给胶囊采样，拖拽切换时不错位

更早版本见 [Releases](https://github.com/NiUKinGDoM/xixi-todo-app/releases)；
App 内「设置 → 更新日志」有从第一版起的完整折叠版历史。
