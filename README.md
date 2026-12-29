# XiXiの待办清单 · 手机版（Android）

Kotlin + Compose **原生** Android 应用，不是网页套壳。独立仓库，与电脑版分别发版。

- 电脑版仓库：[NiUKinGDoM/xixi-todo-desktop](https://github.com/NiUKinGDoM/xixi-todo-desktop)
- 当前版本：**v1.0.6.2**（versionCode 68）
- 四段式版本号：`1.{(vc / 121) % 11}.{(vc / 11) % 11}.{vc % 11}`，由 `app/build.gradle.kts` 的 `vc` 推导（vc=68 → `1.0.6.2`）

## 下载与安装

从 [Releases](https://github.com/NiUKinGDoM/xixi-todo-app/releases/latest) 下载 `xixi-todo-android.apk`：

- 需 Android 7.0（API 24）+，包名 `com.xixi.todo.nativeapp`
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
| 云端文件 | `xixi-todo/todos.json` + `todos.meta.json`；分类定义 `xixi-todo/categories.json` + `categories.meta.json` | 同一份（各自独立时间戳） |

- 一边改动自动上传（防抖 2 秒），另一边拉取即可看到
- **从云端下载＝用云端覆盖本地**、**上传到云端＝用本地覆盖云端**、自动同步＝谁新用谁
- 覆盖前自动备份；本地时间戳丢失时保护本地数据不被空云端冲掉
- 坚果云地址：`https://dav.jianguoyun.com/dav`，账号填邮箱、密码填「应用密码」

本地数据：`/data/data/com.xixi.todo.nativeapp/files/todos.json`（无需 root，设置里可导出）。

## 更新机制

1. **检查**：每次启动延迟 1.5 秒自动查；设置 →「检测更新」也能手动查。离线不查、不报错。
2. **节点**：按 ghfast.top → gh-proxy.com → raw.githubusercontent.com → jsDelivr 三节点串行读
   `version-android.json`（带小时级时间戳绕缓存）；返回旧版本（缓存脏）会跳过，
   不拿它判断「已是最新」；全失败才回退 GitHub API 发布列表。
3. **下载**：gh-proxy → gh.xmly → 官方直链串行；断点续传（`.part` + Range），
   关弹窗/切页面/锁屏都在后台继续下。
4. **校验**：包名 + 签名证书 SHA-256 双校验，对不上直接丢弃（防止被换成别的包）。
5. **安装**：校验通过自动拉起系统安装器；失败时提供「改用浏览器下载」兜底。

版本清单：[`version-android.json`](version-android.json)（`tag / version / apk / url / notes / published`）。

## 从源码构建

需要 **Android SDK 37.2**（`compileSdk=37` + `compileSdkMinor=2`）+ **JDK 21** +
**Gradle 9.6.0** + **AGP 9.5.3**（AGP 9 起 Kotlin 内置，不再单独 apply `kotlin-android`）：
本机（2026-12-18 换机后）工具链放在 `D:/AndroidDev/`：

- JDK 21.0.12：`D:/AndroidDev/jdk-21.0.12+8`
- Gradle 9.6.0：`D:/AndroidDev/gradle-9.6.0`
- Android SDK：`D:/AndroidDev/sdk`（`local.properties` 已指向这里，含 platform 37.2 + build-tools 37.0.0）

构建前先 `export JAVA_HOME='D:\AndroidDev\jdk-21.0.12+8'`，否则 Gradle 找不到 java。

```bash
"/d/AndroidDev/gradle-9.6.0/bin/gradle.bat" assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

Debug 包用固定 debug 签名，签名指纹锚在
`app/src/main/java/com/xixi/todo/nativeapp/data/IntegrityPin.kt`。
**换签名密钥必须同步改这个文件**，否则应用内更新会拒绝安装（故意的）。

## 测试

```bash
python tools/check_liquid.py   # Liquid 玻璃静态检查（79 项）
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

### v1.0.6.2
- **修复**：添加待办弹窗「＋ 添加分项」逻辑：总任务输完点它先建总任务，再切到该总任务的「添加分项」模式（清空内容框、预选归属）
- **修复**：分项支持连续添加多条，保存后弹窗保持打开、自动清空内容，按钮改为「继续添加」，点「完成」才关闭；大项行内「+分项」按钮直接弹添加分项弹窗
- **优化**：手机版所有点击与滑动统一震动反馈（补上悬浮添加钮、弹窗空白关闭、撤销按钮），受「震动反馈」开关控制
- **新增**：撤销弹窗重做为与底栏同源的真胶囊液态玻璃，进度条只在左侧文案下方、不经过撤销按钮，贴近添加按钮并齐平；分项行只显示任务标题

### v1.0.6.1
- **新增**：添加待办弹窗底部新增「＋ 添加分项」按钮，与「保存」同高；可直接在弹窗里选归属大项建立分项
- **修复**：左滑删除误开详情（手势改 Initial pass 提前消费）与多处圆角残留回退

### v1.0.6.0
- **新增**：桌面长按 App 快捷「新建待办」小图标；快速语法 `#分类`；月历公历与农历节日
- **修复**：自动更新源补 ghfast / gh-proxy 反代，解决检测不到新版本

### v1.0.5.10
- **新增**：子任务（分项）`parentId` 与电脑端互通，详情添加分项、列表缩进与进度、大项完成/删除联动；卡片视图长按拖拽排序；双击底栏回默认栏
- **修复**：左右滑动画重写去抽搐；周视图「今天」整片深色块；恢复方框风格

### v1.0.5.9
- **修复**：自动更新检测不到新版本（补反代源）；更新日志补全；卡片/设置页方框风格统一

### v1.0.5.8
- **修复**：卡片视图底栏手势绑定与滑动震动；撤销条改液态玻璃宽幅浮层

### v1.0.5.7
- **修复**：卡片视图底栏失效（`pointerInput(this)` + `rememberUpdatedState` + 切换视图同步胶囊位置）；底栏滑动震动失效（`SafeTap.appContext` 注入 + 底栏传 `LocalView`，长按生效与过格均触发轻触觉反馈，受「震动反馈」开关控制）；拖动高亮与震动点滞后一格（改用手指实时目标格）
- **说明**：底栏视觉定型为 v1.0.5.5 认可的液态玻璃样式，卡片视图与普通视图共用同一底栏

### v1.0.5.6
- **修复**：卡片视图底栏失效（`pointerInput(Unit)` 导致切换 4 格→3 格后手势仍绑在旧实例，改 `pointerInput(this)` + `rememberUpdatedState`）；底栏模糊一半、背后文字压在图标上（`lens` 与 `blur` 同链冲突，拆开）；长按图标被折射拉歪与双影（背景与图标分层，图标只画一份）；按压先方后椭圆（改用明确胶囊圆角 31dp/27dp + 统一外层缩放）；透镜黑字重影、焦点滞后一格
- **优化**：底栏与开关按 iOS 26 Liquid Glass 7 条规格逐项对齐（悬浮胶囊、14dp 实时模糊、1.25 轻微增艳、顶部细高光、双层柔和阴影、平时浅色半透明指示器、长按 1.39 倍玻璃透镜边缘折射旁边按钮、速度液态形变、过格轻吸附与触觉反馈、松手与点按弹簧吸附）；卡片视图同步生效

### v1.0.5.5
- **修复**：长按底栏「拖这里动那里、很难拖动」（长按瞬间吸到手指所在格 + 去掉慢速吸附阻尼，1:1 跟手）；长按玻璃透镜鼓起 1.39 倍（56dp→78dp，上下各超出底栏约 7dp，填充变透明、折射与亮边高光）；长按出现两份名称与图标（移除镜像图标采样层）；开关「点一下不滑动」（graphicsLayer 的 translationX 在设置浮层里不生效，改用 Modifier.offset { IntOffset } 位移 + 点击显式跑弹簧动画 + 删掉滑块残留的第二层 clickable）
- **优化**：底栏与长按玻璃透镜保留顶部高光/亮边高光，改用 0.3~0.4dp 细高光描边去掉 1dp 硬白框；长按鼓起 1.39 倍超出底栏框，过格心增加轻微吸附感；速度拉伸与弹簧吸附均可正常触发；修复静态巡检假阳性

### v1.0.5.4
- **新增**：底栏改 iOS 26 Liquid Glass 悬浮胶囊（实时模糊 + 增艳 + 顶部高光描边 + 柔和阴影，低版本降级半透明纯色）；长按指示器放大 1.15 倍变玻璃透镜，拖动随速度拉伸、过 tab 吸附与触觉反馈，松手弹簧吸附
- **优化**：点按 tab 指示器弹簧滑动不跳变；设置开关滑块玻璃质感、拖动拉伸、松手弹簧吸附
- **修复**：设置开关点击只有开关效果、圆钮不滑动

### v1.0.5.3
- **新增**：分类定义纳入 WebDAV 云端同步（`categories.json` + `categories.meta.json`），与待办各自独立时间戳判新旧，双端分类增删改自动互通
- **优化**：分类改动 2 秒防抖同步、切后台前补推；手动上传/下载一键同步待办与分类；分类格式统一去重与非法色过滤
- **修复**：分类改名后该分类下待办同步迁移；云端分类更新后卡片分组缓存同步失效；跨零点「今天」基准实时更新；手动下载后阻止分类防抖反推；云端删除待办清理多选幽灵 id；全选判定修正

### v1.0.5.2
- **新增**：设置 → 视图 → 分类管理，支持新增/重命名/改色/删除分类，删除后待办归入第一项
- **优化**：年视图按高度贪心分列消除大片空白；月份胶囊头对齐真机截图
- **修复**：分类删除后清除残留筛选态

### v1.0.5.1
- **优化**：卡片日期胶囊补「明天」显示，与原列表口径一致
- **修复**：月视图翻月选中日按「日」clamp，修复 31 日翻短月错位；卡片视图多选全选按当前页范围；「今天」高亮统一日期基准；日期胶囊补「明天」

### v1.0.5.0
- **新增**：设置新增「卡片视图」开关，开启后切换卡片式首页（星标 / 计划 / 已完成），底栏同步换成三段菜单，顶栏/底栏/极光背景/平面玻璃与原界面完全一致
- **新增**：设置新增「分类功能」开关，待办可归入 8 类，新增 category 字段与桌面端双向同步，WebDAV 互通不丢字段
- **新增**：计划页支持周 / 月 / 年 / 全部四种卡片视图；星标页两列分类瀑布流按估算高度贪心分列，空分类压成矮卡
- **新增**：卡片视图完整交互（勾选/星标/详情/编辑/删除/长按多选/批量操作/左右滑切页/二次返回退出）；设置页重设计为分组卡片 + 拨动开关 + 状态徽章
- **优化**：卡片视图三页全部改用 LazyColumn 按需组合（与原界面同机制），切页/滚动不再全量组合；分类分组与排序缓存
- **优化**：分类瀑布流每卡限量预览 + 点卡头下钻；周视图一张周卡 7 行、月视图分类色小圆点、年视图 12 月紧凑卡可直达月历
- **优化**：极光在滚动/弹窗时冻结，顶栏模糊与底栏折射带宽收窄，底栏切页胶囊直接到位；分类新建/编辑弹窗瘦身（单行横滑胶囊）
- **修复**：年视图只显示一列、设置开关无响应/无滑动、星标与工作等分类图标透明描边不可见、分类卡正常截止日期不显示、周视图「还有 N 项」不可点、月历缺跨月格、预填日期无法清空、底栏彩虹花屏条纹、多选与返回键冲突/跨页残留、二次返回状态未重置

### v1.0.4.10
- **新增**：设置页自启动/电池优化白名单入口（国产 ROM 不再冻结闹钟）；时间/日期加减键和月份箭头支持长按连调
- **优化**：分钟 1 分钟进制（原 5 分钟）；闹钟改用 setAlarmClock（更难被 ROM 拦截）；手机端 15 秒周期静默同步（电脑改了手机不用重启）
- **修复**：手动下载后退出反推旧数据；双击底栏刷新与保存并发时可能读到旧文件

### v1.0.4.9
- **新增**：设置页「外观」分区 —— 主题三选一（跟随系统/浅色/深色）、震动反馈开关
- **新增**：设置页「提醒」分区 —— 通知权限状态 + 开启通知入口，拒绝过权限也能一键跳系统设置
- **优化**：到点提醒改成顶部悬浮横幅（heads-up），补齐声音/震动/提醒分类；旧版低重要性渠道自动升级；国产 ROM 横幅权限引导

### v1.0.4.8
- **修复**：两端同步最终对齐（保存配置后本地新会反推上云）；上传期间改数据不再用旧时间戳覆盖

### v1.0.4.7
- **修复**：离线打开 App 时首帧空列表取消所有提醒闹钟，导致闹钟丢失
- **修复**：逾期任务提醒时间每次重排都被推到未来 1 分钟，频繁编辑就永远不响
- **修复**：改完待办立刻退出时 2 秒防抖未推云端就被杀，补上退出前强制推送
- **优化**：两端同步对齐（时间戳相等不再白传、保存配置后按「谁新用谁」自动拉取）、设置页新增常驻同步状态栏、导入备份后立即推云端
- **优化**：顶栏去掉「未完成 N」数量框，标题右边直接放主题和设置钮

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

## 底栏液态玻璃实现与移植经验（v1.0.5.7 定型）

供移植到其他 Compose 项目复用。以下参数与源码**完全一致**，是本版用户确认定型的视觉与交互。

### 文件与依赖
- 依赖 `top.yukonga.miuix.kmp:miuix-blur` / `miuix-material` 0.9.5-rc06；`minSdk 24` 配 `tools:overrideLibrary="top.yukonga.miuix.kmp.blur"`（API<33 自动降级半透明纯色）。
- 源码集中 `app/src/main/java/com/xixi/todo/nativeapp/ui/liquid/miuix/`：`MiuixGlassBottomBar.kt`、`DampedDragAnimation.kt`、`Lens.kt`、`CombinedBackdrop.kt`、`InnerShadow.kt`、`Vibrancy.kt`、`InteractiveHighlight.kt`、`MiuixBackdropHost.kt`；配合 `ui/SafeTap.kt` 与 `MainActivity.kt` 的 Context 注入。
- FlSpeak `prism_ui` 是 Flutter/Dart 库，`shaders/liquid_glass.frag` 依赖 `liquid_glass_capture.dart` 的预模糊 atlas 与 `uCurves` 超椭圆映射，不能单独塞进 Compose AGSL（强接会出条纹/扇形错位）；Compose 侧用 Miuix + compose-miuix-ui 同源管线，参数对齐 `prism_ui`。

### 定型参数（与源码一致）
| 项 | 值 |
|---|---|
| 条高 / 内距 / 边距 | 62dp / 4dp / 左右 30dp、底 10dp；`pillShape = CircleShape` |
| 底栏本体 | `vibrancy()` + `blur(4.dp.toPx(), 4.dp.toPx())` + `lens(20dp, 20dp)`；薄白膜 `containerColor` = `0xFFF4F4F4` α0.36(亮) / `0xFF302B2D` α0.34(暗) |
| 阴影 / 高光 | 24dp@(0,8) α.08(暗.24) + 3dp@(0,1) α.04(暗.12)；`pillSpecular` α0.35、`drawEdgeStroke(alpha = pressProgress)` |
| 镜像层 | `alpha(0)` + `layerBackdrop(tabsBackdrop)` + `drawBackdrop(backdrop, vibrancy(), blur(4dp), containerColor)`，放大 1.16 倍、accent 色 |
| 透镜采样 | `combinedBackdrop(backdrop, tabsBackdrop)`；平时浅色半透明填充 `0.26`(亮)/`0.12`(暗) 随 `1-progress` 淡出 |
| 长按透镜 | `pressedScale = 78f/56f`（1.39 倍）；`lens(11.2×progress, 14×progress, depthEffect=true, chromaticAberration=0.5×progress)`；`endShade=0.045` + `innerShadow(8dp)` |
| 速度形变 | `scaleX /= 1 - clamp(velocity*0.75, -0.2, 0.2)`，`scaleY *= 1 - clamp(velocity*0.25, -0.2, 0.2)` |

### 手势与震动（本版修复点）
- `DampedDragAnimation.modifier` 用 `pointerInput(this)` 而非 `pointerInput(Unit)`；回调读 `tabWidthPx/totalWidthPx/currentIndex/keys` 走 `rememberUpdatedState`，`LaunchedEffect(idx, keys)` 同步胶囊位置。否则 4 格切 3 格时手势仍绑旧实例（旧 `valueRange`/格宽）⇒ 卡片视图底栏失效。
- `SafeTap.appContext` 必须在 `MainActivity.onCreate` 注入，否则 `SafeTap.tap(null)` 静默不震、异常兜底提示也弹不出；底栏传 `LocalView.current`，长按生效与每跨过一格各震一次（受 `Prefs.KEY_HAPTIC` 控制），高亮与震动点用手指实时目标格而非滞后 `targetValue`。
- 设置浮层里 `graphicsLayer { translationX }` 不触发重绘（轨道变色但圆钮不动），圆钮位移用 `Modifier.offset { IntOffset }`；拖动手势置于 `safeClickable` 内层。

### 验证
用 Android 模拟器硬件 GPU（`-gpu host`，swiftshader 会崩）+ `input motionevent` 模拟长按拖动，抓平时/长按/拖动/松手四态原尺寸放大帧，分别验证普通视图与卡片视图。
