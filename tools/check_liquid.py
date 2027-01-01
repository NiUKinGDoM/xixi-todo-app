"""Liquid 硬要求静态检查 —— 对照知识库逐条验，编译通过不等于玻璃对。

跑法：python tools/check_liquid.py
"""

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "app/src/main/java/com/xixi/todo/nativeapp"
UI = SRC / "ui"
LIQ = UI / "liquid"

results = []


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))


def read(p):
    return p.read_text(encoding="utf-8") if p.exists() else ""


def func_body(text, signature):
    """取一个 top-level 函数的函数体（靠大括号配对，不用正则猜）。"""
    i = text.find(signature)
    if i < 0:
        return ""
    start = text.find("{", i)
    if start < 0:
        return ""
    depth = 0
    for j in range(start, len(text)):
        if text[j] == "{":
            depth += 1
        elif text[j] == "}":
            depth -= 1
            if depth == 0:
                return text[start:j + 1]
    return ""


liquid = "".join(read(x) for x in [
    LIQ / "LiquidGlass.kt", LIQ / "LiquidBars.kt",
    LIQ / "LiquidStatic.kt", LIQ / "LiquidChip.kt"])
app = read(UI / "TodoApp.kt")
screens = read(UI / "TodoScreens.kt") + read(UI / "TodoChrome.kt")
dialogs = read(UI / "TodoDialogs.kt")
aurora = read(UI / "Aurora.kt")

# 1. AGSL / RuntimeShader 折射链必须还在（不许偷工减料换成纯色）
check("AGSL lens 折射调用", "lens(" in liquid and "chromaticAberration = true" in liquid)
check("RuntimeShader 降级守卫", "lensBroken" in liquid and "gpuEffectsUsable" in liquid)
check("blur 效果链", "blur(radius" in liquid)
check("效果顺序 lens 先于 blur", liquid.find("lens(") < liquid.find("blur(radius"))
check("highlight 边缘光", "Highlight(" in liquid and "intensity" in liquid)
check("graphicsLayer 常驻", "graphicsLayer" in liquid)
# 底栏/胶囊去白边：innerRim 开关必须存在，且三处调用都传 false（2026-12-07 用户要求）
check("innerRim 去白边开关", "innerRim: Boolean = true" in liquid and "if (innerRim)" in liquid)
chrome = read(UI / "TodoChrome.kt")
check("底栏/透镜/添加钮三处关白边", chrome.count("innerRim = false") == 3)
# 胶囊放大必须走 layerBlock（库内部绘制层），放外层 graphicsLayer 会导致采样内容不跟着缩放、字被裁一半
check("layerBlock 缩放透传", "layerBlock: (GraphicsLayerScope.() -> Unit)? = null" in liquid
      and "layerBlock = layerBlock" in liquid)
check("指示器长按透镜走 layerBlock", "layerBlock = indicatorScale" in chrome and "pillScale(vel, lens.value)" in chrome)
check("长按鼓起 1.39 倍玻璃透镜（超出底栏框）",
      "0.39f * lens" in chrome and "detectDragGesturesAfterLongPress" in chrome)
check("长按拖动从手指所在格起步（不是旧选中格）",
      "onDragStart = { startOffset ->" in chrome and "(startOffset.x / tabW)" in chrome)
check("拖动 1:1 跟手且仅过格心轻微吸附",
      "dragPos = (dragPos + amount.x / tabW)" in chrome
      and "kotlin.math.abs(dragPos - nearest) < 0.12f" in chrome
      and "if (kotlin.math.abs(smoothedVel) < 1.2f)" not in chrome)
_tabs = chrome[chrome.find("private fun RowScope.TabsItems("):chrome.find("fun BottomBar(")]
check("底栏手势不被子级 clickable 抢先消费",
      "detectTapGestures" in chrome and "interactive" not in _tabs
      and "子级在 Main pass 先消费" in _tabs)
check("透镜采样 alpha(0) 镜像图标层（边缘折射旁边按钮且无双影）",
      "rememberCombinedBackdrop(pageBd, barBd, tabsBd)" in chrome
      and ".alpha(0f)" in chrome and ".layerBackdrop(tabsBd)" in chrome)
check("底栏拖动由同步 State 驱动（不靠协程 snap）",
      "if (dragging) dragPos else indicator.value" in chrome)
check("底栏/透镜/添加钮有顶部高光但无硬白框",
      chrome.count("topHighlight = true") >= 3
      and "Stroke(width = 1.dp.toPx())" not in chrome
      and "edgeWidth = 1.0f" not in chrome)
check("底栏 prism_ui 模糊15.6+增艳+顶部高光+双层阴影",
      "frost = 15.6f" in chrome and "vibrancy = true" in chrome
      and chrome.count(".dropShadow(") >= 2 and "topHighlight = true" in chrome)

# 2. 不许在 liquidGlassSurface 里用 Modifier.clip（知识库铁律 3）
#    只查玻璃本体函数体；自绘平面件 glassBar/glassStatic 的 clip 是允许的
surface = func_body(liquid, "fun Modifier.liquidGlassSurface(")
surface_code = "\n".join(
    line.split("//")[0] for line in surface.split("\n")
)  # 去掉注释：知识库里「不要套 clip」这句注释不算真代码
check("liquidGlassSurface 内无 Modifier.clip(shape)", ".clip(shape)" not in surface_code,
      "函数体 %d 字符" % len(surface))
check("liquidGlassSurface 内无 clip( 修饰链", not re.search(r"\n\s*\.clip\(", surface_code))
check("用 clipPath 绘制阶段裁剪", "clipPath" in liquid)

# 3. 三层 backdrop
check("bgBackdrop 用 CanvasBackdrop", "rememberCanvasBackdrop" in app)
check("contentBackdrop 用 LayerBackdrop", "rememberLayerBackdrop" in app)
_overlay_src = read(UI / "GlassOverlay.kt") + read(UI / "GlassOverlayBody.kt")
check("三层 backdrop 结构",
      all(k in app for k in ("rememberCanvasBackdrop", "rememberLayerBackdrop"))
      and "pageBackdrop" in _overlay_src
      and "LocalContentBackdrop" in _overlay_src,
      "bg + content + dialog 三层都在")
check("背景基准形态与 Aurora 同源", "drawTodoBackground" in app and "AuroraLayer" in app)
check("内容层宿主 LiquidBackdropHost", "LiquidBackdropHost" in app)
# 浮层（顶栏/底栏）在 Host 闭合之后才出现 —— 兄弟节点
host_start = app.find("LiquidBackdropHost(")
float_start = app.find("TopBar(")
# Host 自身在 170 行开始，浮层调用必须在它之后；且两者都在同一个 Box 内（缩进层级相同为兄弟）
check("浮层是 Host 的兄弟节点", host_start > 0 and float_start > host_start,
      "host=%d float=%d" % (host_start, float_start))
check("浮层在 Host 闭合之后", float_start > app.find("// ★浮层"))
check("弹窗自带 backdrop",
      "GlassOverlay" in dialogs
      and "dialogBackdrop" in read(UI / "GlassOverlay.kt")
      and "LocalContentBackdrop" in read(UI / "GlassOverlayBody.kt"))

# 4. 光斑：只动 graphicsLayer，不重绘
check("Aurora 用 graphicsLayer 平移缩放", "graphicsLayer" in aurora)
check("Aurora 三颗光斑", aurora.count("Spot(") >= 3)
check("周期互质 4.4/4.8/3.6", "4.4" in aurora and "4.8" in aurora and "3.6" in aurora)

# 5. 平面按钮 + 设计档位
check("按钮走 GlassButton", "GlassButton(" in dialogs)
check("卡片走 glassStatic", "glassStatic(" in screens)
check("设计档位 Radii", "Radii." in screens or "Radii." in dialogs)
check("顶栏有高度 + 羽化", "height(54.dp)" in screens and ("height(18.dp)" in screens or "solidPart + 18.dp" in screens), "54dp 顶栏 + 18dp 羽化(渐变蒙版)")
# ★2026-12-04 重构：胶囊改成「画在图标下层 + 直接采样页面」（徒步小记结构），
#   不再有镜像层 / combinedBackdrop。玻璃本身必须还是真折射（liquidGlassSurface + depth）。
chrome = read(UI / "TodoChrome.kt")
_bar = chrome[chrome.find("fun BottomBar("):] if "fun BottomBar(" in chrome else ""
check("底栏真折射玻璃",
      "liquidGlassSurface(" in _bar and _bar.count("depth = true") >= 2
      and "tabsBackdrop" not in _bar,
      "底栏/胶囊各自 depth 真折射，且没有镜像层")
check("安全点击", "safeClickable" in screens)

# 6. 四段式版本号
gradle = read(ROOT / "app/build.gradle.kts")
check("四段式版本号(vc直接映射)", 'versionName = "1.${(vc / 121) % 11}' in gradle and "val vc =" in gradle, "vc=N 对应版本名末位N")
check("只改 versionCode 一处", gradle.count("val vc =") == 1)

# 7. WebDAV 入口
sync = read(SRC / "data/TodoSync.kt")
secret = read(SRC / "data/SecretBox.kt")
check("WebDAV BasicAuth", "Credentials.basic" in sync)
check("MKCOL 建目录", "MKCOL" in sync)
check("设置页地址输入", "服务器地址" in dialogs)
check("设置页账号输入", "账号（邮箱）" in dialogs)
check("设置页密码输入", "应用密码（不是登录密码）" in dialogs)
check("Keystore 加密密码", "SecretBox" in sync and "KeyGenParameterSpec" in secret)
check("云端文件名与桌面版同名", '"todos.json"' in sync)
check("分类定义云端文件与桌面版同名", '"categories.json"' in sync and "categories.meta.json" in sync)
check("分类定义独立时间戳同步", "syncCategoriesOnce" in sync and "Categories.readMeta" in sync)
check("分类退出前补推", "flushCategoriesOnExit" in sync and "flushOnExit" in sync)
check("分类改名迁移待办", "val rename" in app and "persistCategories()" in app)
check("分类缓存随定义变化失效", "remember(todos, cats)" in read(UI / "CardView.kt"))

# 8. 数据字段对齐桌面版
store = read(SRC / "data/TodoStore.kt")
for field in ("pinned", "order", "doneCount", "lastDoneAt", "createdAt", "repeat", "priority"):
    check(f"字段对齐 {field}", f'"{field}"' in store)

_sw = dialogs[dialogs.find("fun SettingSwitch("):dialogs.find("fun SettingAction(")]
check("开关检查切片非空（防假阳性）", len(_sw) > 500, "SettingSwitch 定位失败 ⇒ 后面几条开关断言全在检查空串")
check("设置开关圆钮走 Modifier.offset 位移（浮层里 translationX 不生效）",
      "Animatable(" in _sw and ".offset {" in _sw
      and "travel * (if (dragging) dragProgress else thumb.value)" in _sw
      and "translationX =" not in _sw)
check("设置开关支持手指拖动",
      "detectHorizontalDragGestures" in _sw and "thumb.snapTo" in _sw)
check("设置开关弹簧吸附与拉伸形变",
      "switchSpring" in _sw and "scaleX = 1f + st" in _sw and "stretch.snapTo" in _sw)
check("点击开关显式跑动画（不靠 LaunchedEffect 时机）",
      "fun handleToggle()" in _sw and "switchScope.launch { thumb.animateTo(" in _sw)
check("开关拖动由同步 State 驱动（无残留双层 clickable）",
      "if (dragging) dragProgress else progress" in _sw
      and _sw.count(".safeClickable(") == 1)


# 2026-12-28 Miuix + prism_ui（FlSpeak）底座规则：实际生效的是 MiuixGlassBottomBar.kt
_mb = read(UI / "liquid/miuix/MiuixGlassBottomBar.kt")
check("Miuix 底座底栏已接入 TodoApp",
      "MiuixGlassBottomBar(" in read(UI / "TodoApp.kt") and len(_mb) > 1000)
check("FlSpeak pill 参数（62/4/30 收窄、blur 4、tint .36/.34）",
      "val barHeight = 62.dp" in _mb and "padding(horizontal = 30.dp" in _mb
      and "blur(4.dp.toPx(), 4.dp.toPx())" in _mb
      and "Color(0xFFF4F4F4).copy(alpha = 0.36f)" in _mb)
check("FlSpeak lensContent 折射（11.2 / 14 / depth / chromatic）",
      "refractionHeight = 11.2.dp.toPx() * progress" in _mb
      and "refractionAmount = 14.dp.toPx() * progress" in _mb
      and "depthEffect = true" in _mb and "chromaticAberration" in _mb)
check("FlSpeak 双层阴影 + 1.39 倍鼓起 + 镜像采样",
      "radius = 24.dp" in _mb and "radius = 3.dp" in _mb
      and "pressedScale = 78f / 56f" in _mb
      and "layerBackdrop(tabsBackdrop)" in _mb
      and "rememberCombinedBackdrop(backdrop, tabsBackdrop)" in _mb)

# 2026-12-29 删除撤销玻璃操作条 + 左右滑判定 + 长按拖拽排序
_app = read(UI / "TodoApp.kt")
_screens = read(UI / "TodoScreens.kt")
_card = read(UI / "CardView.kt")
check("撤销浮层与底栏同源 Miuix 液态玻璃（真胶囊 + vibrancy + blur + lens + innerShadow）",
      "fun UndoGlassBanner(" in _mb and "RoundedCornerShape(26.dp)" in _mb
      and "vibrancy(if (dark) 2.0f else 2.15f)" in _mb
      and "refractionHeight = 22.dp.toPx()" in _mb
      and "drawEdgeStroke(shape = shape, stroke = pillSpecular, alpha = 1f)" in _mb
      and ".innerShadow(shape = shape)" in _mb
      and "drawRoundRect(color = accent.copy(alpha = 0.90f)" in _mb
      and "Modifier.height(38.dp).clip(CircleShape)" in _mb)
check("撤销浮层随添加钮左右镜像并浮在底栏上方（不与 + 碰撞）",
      "UndoGlassBanner(" in _app and "bottom = 84.dp" in _app
      and "if (addOnLeft) Alignment.BottomStart else Alignment.BottomEnd" in _app
      and "UndoSnackbar" not in _app)
check("普通视图与卡片视图共用 SwipeActionBox 判定",
      "fun SwipeActionBox(" in _screens
      and _screens.count("SwipeActionBox(") >= 2
      and "SwipeActionBox(" in _card
      and "kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.6f" in _screens)
check("左右滑抬手补记最终位置 + 速度甩动 + 点击抑制",
      "if (!ch.pressed)" in _screens and "finalDx = dx" in _screens
      and "isFling" in _screens and "swipeConsumedClick = true" in _screens)
check("长按不弹额外 UI，直接按住拖拽排序并写回 order",
      "onLongClick = if (multiSelect) null else" not in _screens
      and "280L - (android.os.SystemClock.uptimeMillis() - pressStart)" in _screens
      and "fun reorderTodos(visibleIds: List<String>)" in _app
      and "onReorder = { ids -> reorderTodos(ids) }" in _app)

# 2026-12-29 快捷方式 / 语法分类 / 月历节日 / 更新源 / 圆形勾选
_qi = read(SRC / "data/QuickInput.kt")
_fest = read(SRC / "data/Festivals.kt")
_uc = read(SRC / "data/UpdateChecker.kt")
_manifest = read(ROOT / "app/src/main/AndroidManifest.xml")
_shortcuts = ROOT / "app/src/main/res/xml/shortcuts.xml"
check("快速语法分类 #分类 双端同规则（只认已知分类、弹窗优先取解析值）",
      "categories: List<String> = emptyList()" in _qi
      and "category = name" in _qi
      and "categories.map { it.name }" in read(UI / "TodoDialogs.kt"))
check("桌面长按新建待办快捷方式（shortcuts.xml + action 路由）",
      "android.app.shortcuts" in _manifest and "action.NEW_TODO" in read(SRC / "MainActivity.kt")
      and "ShortcutRoute.newTodoRequests" in _app
      and _shortcuts.exists())
check("月历节日标注公历与农历节日",
      "object Festivals" in _fest and "春节" in _fest and "国庆节" in _fest
      and "Festivals.of(d)" in _card and "Festivals.of(selectedDay)" in _card)
check("自动更新补齐国内反代源（ghfast / gh-proxy）",
      "ghfast.top" in _uc and "gh-proxy.com" in _uc)
check("保持方框风格（2026-12-30 用户要求不统一圆角，恢复方框勾选与小圆角按钮）",
      "fun RoundCheckBox(" in _screens and "fun RoundSelectBox(" in _screens
      and "CornerRadius(5.dp.toPx()" in _screens
      and "const val BUTTON = 12" in read(UI / "theme/Design.kt"))
check("添加钮与底栏并排同排、压缩让位且换边动画零重组",
      "BoxWithConstraints(" in _mb and "(maxWidth - addSize - addGap)" in _mb
      and "sideProgress.value * barShiftPx" in _mb
      and "spring(dampingRatio = 0.72f, stiffness = 320f)" in _mb
      and "observeHandBias" in _app
      and "KEY_ADD_AUTO_SIDE" in read(SRC / "data" / "Prefs.kt")
      and "KEY_ADD_LOCK_LEFT" in read(SRC / "data" / "Prefs.kt")
      and _mb.count(".width(barWidth)") >= 2
      and "hideAddButton = false" in _app)

check("删除/完成粒子消散覆盖两视图全页面并可由设置开关控制",
      "class VanishCoordinator" in read(UI / "VanishCoordinator.kt")
      and "fadeOutTinted" in read(UI / "TodoScreens.kt")
      and "fadeOutTinted" in read(UI / "CardView.kt")
      and "animateItem()" in read(UI / "TodoScreens.kt")
      and "animateItem()" in read(UI / "CardView.kt")
      and "KEY_VANISH" in read(SRC / "data" / "Prefs.kt")
      and "粒子消散动画" in read(UI / "TodoDialogs.kt"))

check("沿用 FadeOutParticle 原运动，删除红/完成绿半透明着色，勾选框全为方形",
      "VanishKind.DELETE" in read(UI / "VanishCoordinator.kt")
      and "VanishKind.COMPLETE" in read(UI / "VanishCoordinator.kt")
      and "0xFFFF5A5F" in read(UI / "VanishCoordinator.kt")
      and "0xFF35C08A" in read(UI / "VanishCoordinator.kt")
      and "generateParticles" in read(UI / "TintedFadeOutParticle.kt")
      and "VanishKind.COMPLETE" in read(UI / "TintedFadeOutParticle.kt")
      and "leftToRight" in read(UI / "TintedFadeOutParticle.kt")
      and "Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))" in read(UI / "CardView.kt"))

check("桌面小部件两套样式（默认经典清单）与弹窗选择",
      "class TodoWidgetProvider" in read(UI / "TodoWidget.kt")
      and 'Prefs.KEY_WIDGET_STYLE, "classic"' in read(UI / "TodoWidget.kt")
      and (ROOT / "app/src/main/res/layout/widget_classic.xml").exists()
      and (ROOT / "app/src/main/res/layout/widget_card.xml").exists()
      and not (ROOT / "app/src/main/res/layout/widget_minimal.xml").exists()
      and (ROOT / "app/src/main/res/xml/todo_widget_info.xml").exists()
      and "showWidgetStylePicker" in dialogs
      and "WidgetUpdater.refreshAll" in dialogs)

check("小部件可选分类、背景透明度、截止时间/重要度/进度",
      "KEY_WIDGET_CATEGORY" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_ALPHA" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_SHOW_DUE" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_SHOW_PRIORITY" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_SHOW_PROGRESS" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_DONE_LINES" in read(UI / "TodoWidget.kt")
      and "KEY_WIDGET_PENDING_LINES" in read(UI / "TodoWidget.kt")
      and "showWidgetDoneLinesPicker" in dialogs
      and "showWidgetPendingLinesPicker" in dialogs
      and len(list((ROOT / "app/src/main/res/drawable").glob("widget_*_100.xml"))) >= 6)

check("小部件点方框横线划过再消失，且 WebDAV 联动、数据变化即时刷新",
      "strikeThenComplete" in read(UI / "TodoWidget.kt")
      and "STRIKE_FLAGS" in read(UI / "TodoWidget.kt")
      and "ACTION_TOGGLE" in read(UI / "TodoWidget.kt")
      and "advanceRepeat" in read(UI / "TodoWidget.kt")
      and "TodoSync.pollMeta" in read(UI / "TodoWidget.kt")
      and "WidgetUpdater.refreshAll" in app
      and "android.appwidget.action.APPWIDGET_UPDATE" in read(
          ROOT / "app/src/main/AndroidManifest.xml"))

check("小部件显示分项（↳ 缩进、可勾选）与设置分区可折叠",
      "isSub" in read(UI / "TodoWidget.kt")
      and "↳ ${" in read(UI / "TodoWidget.kt")
      and "onToggle: (() -> Unit)? = null" in dialogs
      and all(e in dialogs for e in ("expAppearance", "expWidget", "expView", "expRemind", "expData", "expAbout")))

check("小部件未完成在上、完成进度下方已完成区可滑动（ListView + RemoteViewsService）",
      "class TodoWidgetService" in read(UI / "TodoWidgetService.kt")
      and "setRemoteAdapter(R.id.done_list" in read(UI / "TodoWidget.kt")
      and "setPendingIntentTemplate(R.id.done_list" in read(UI / "TodoWidget.kt")
      and 'android:id="@+id/done_list"' in read(ROOT / "app/src/main/res/layout/widget_classic.xml")
      and 'android:id="@+id/done_list"' in read(ROOT / "app/src/main/res/layout/widget_card.xml")
      and "android.permission.BIND_REMOTEVIEWS" in read(
          ROOT / "app/src/main/AndroidManifest.xml"))

widget_src = read(UI / "TodoWidget.kt")
check("六项优化：PendingIntent 区分 id、分类失效回退、详情同步、折叠统一、深色进度条、分项限额",
      "id?.hashCode() ?: 701" in widget_src
      and "Categories.load(ctx).map" in widget_src
      and "kids.take(2)" in widget_src
      and "widget_progress_dark" in widget_src
      and "detailTodo?.let" in app
      and "expanded = syncExpanded" in dialogs)

bad = [r for r in results if not r[1]]
for name, ok, detail in results:
    print(("PASS " if ok else "FAIL ") + name + ((" :: " + detail) if detail else ""))
print()
print(f"{len(results) - len(bad)}/{len(results)} 通过")
sys.exit(1 if bad else 0)
