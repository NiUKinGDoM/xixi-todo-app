# -*- coding: utf-8 -*-
"""回归 bug 静态巡检 —— 把踩过的坑变成可自动检测的规则。

用法：python tools/audit_bugs.py
退出码 0 = 全过；1 = 有 FAIL。

每条规则都对应一次真实事故，注释里写了原因。别删规则，除非那个坑真的不存在了。
"""
import pathlib, re, sys, subprocess, json

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/java/com/xixi/todo/nativeapp"
CHROME = SRC / "ui/TodoChrome.kt"
DIALOGS = SRC / "ui/TodoDialogs.kt"
UPDATER = SRC / "data/UpdateChecker.kt"
DOWNLOADER = SRC / "data/ApkDownloader.kt"
PIN = SRC / "data/IntegrityPin.kt"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
FILEPATHS = ROOT / "app/src/main/res/xml/file_paths.xml"
BUILD = ROOT / "app/build.gradle.kts"
VERSION_JSON = ROOT / "version-android.json"

results = []


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))


def read(p):
    return p.read_text(encoding="utf-8") if p.exists() else ""


chrome = read(CHROME)
updater = read(UPDATER)
downloader = read(DOWNLOADER)
pin = read(PIN)
filepaths = read(FILEPATHS)
manifest = read(MANIFEST)
build = read(BUILD)

# ══ 底栏结构（2026-12-28 iOS 26 Liquid Glass：指示器在图标之下，长按变玻璃透镜）══
# 历史坑：曾经用镜像层采样图标，长按透镜里出现「清晰图标 + 折射图标」双影；
# 现在图标始终只画可见层一份，透镜只采样 page + bar，绝无双影。
# 手势坑：clickable 在 Main pass 先消费 down，拖动检测必须放内层；
# 拖动期位置与形变由同步 State 驱动，不走协程 snapTo。
bar_body = ""
i = chrome.find("fun BottomBar(")
if i > 0:
    j = chrome.find("\n}\n", i)
    bar_body = chrome[i:j if j > 0 else len(chrome)]

check("可见图标 + alpha(0) 镜像层（prism_ui 结构，长按只显示透镜里一份）",
      ".alpha(0f)" in bar_body and ".layerBackdrop(tabsBd)" in bar_body
      and "rememberLayerBackdrop()" in bar_body,
      "缺镜像层 ⇒ 透镜边缘无法折射旁边按钮")

check("透镜采样 combined（页面 + 底栏玻璃）",
      "rememberCombinedBackdrop(" in bar_body and "backdrop = pillBd" in bar_body,
      "透镜还在采样纯页面 ⇒ 边缘折射与底栏接不上")

# ══ 胶囊必须采样「底栏玻璃本体」（2026-12-04 用户报的坑）══════════
# 症状：「胶囊透过按钮透过了底栏，直接就透明过去了，按钮下的底栏 liquid 效果没了」
# 根因：胶囊只采样裸页面 ⇒ 它盖住的那一格等于在玻璃上凿了个洞，
#       洞里的画面没弯折、没膜、没边光，跟旁边那条玻璃完全接不上。
# 正确姿势：底栏玻璃 export 一份 barBd，胶囊用 combined(page, bar, tabs) 三层。
check("底栏玻璃导出 barBd 供胶囊采样（exported = barBd）",
      "exported = barBd" in bar_body,
      "没导出 ⇒ 胶囊采不到玻璃，选中格会像挖了个洞")

check("透镜采样三层 combined（page + bar + tabs）",
      bool(re.search(r"rememberCombinedBackdrop\(\s*pageBd\s*,\s*barBd\s*,\s*tabsBd\s*\)", bar_body)),
      "缺 barBd/tabsBd ⇒ 透镜内部没有底栏玻璃或折射不到旁边按钮")

# ★血泪：layerBackdrop 套在 drawBackdrop 外面录到的是空图层（drawBackdrop 自带离屏），
#   表现就是"改了跟没改一样"。必须走库自己的 exported 通道。
check("不许用 layerBackdrop(barBd) 套玻璃本体",
      not any(".layerBackdrop(barBd)" in ln for ln in bar_body.splitlines()
              if not ln.lstrip().startswith("//")),
      "drawBackdrop 外层套 layerBackdrop 录不到内容 ⇒ 白改")

# ★指示器与可见图标层几何同源：同一 tabW / padPx 对齐
same_geometry = "indicator.value) * tabW + padPx" in bar_body and "Modifier.fillMaxSize().padding(pad)" in bar_body
check("指示器与可见图标层几何同源",
      same_geometry,
      "指示器与图标坐标基准不一致 ⇒ 胶囊会偏位")

# ★拖动期必须由同步 State 驱动，不能每次 drag 都 cancel+launch 协程 snapTo
check("长按拖动由同步 State 驱动（不靠协程 snap）",
      "if (dragging) dragPos else indicator.value" in bar_body
      and "if (dragging) smoothedVel else shapeVel.value" in bar_body,
      "拖动期走协程 snapTo 会被后续事件取消 ⇒ 胶囊挪不动")

# ★长按透镜淡入、浅色半透明填充淡出
check("长按透镜淡入、浅色填充淡出",
      "alpha = 1f - lens.value" in bar_body and "alpha = lens.value" in bar_body,
      "两层没有交叉淡入淡出 ⇒ 长按看不到透镜")

check("TabsItems 共用定义（可见层 + alpha(0) 镜像层各一份）",
      chrome.count("private fun RowScope.TabsItems(") == 1 and bar_body.count("TabsItems(") == 2,
      "可见层与镜像层必须共用同一份 TabsItems，几何才不会错位")

check("底栏点击与长按拖动分层共存、子级不抢手势",
      "detectTapGestures" in bar_body and "detectDragGesturesAfterLongPress" in bar_body
      and "interactive" not in bar_body,
      "子级 clickable 会先消费 down ⇒ 长按拖不动")

check("长按时可见图标轻微放大（iconScale 随 lens）",
      "1.18f + 0.22f * lens" in chrome,
      "长按透镜下图标没有放大")

indicator_pos = bar_body.find("// ③④ 选中项下方")
icon_pos = bar_body.find("// ⑤ 图标文字")
lens_area = bar_body[bar_body.find("// ④ 长按"):] if "// ④ 长按" in bar_body else ""
check("指示器画在图标之下，长按透镜用真折射",
      indicator_pos > 0 and icon_pos > indicator_pos
      and "liquidGlassSurface(" in lens_area and "glassPill(" not in bar_body,
      "indicator=%d icon=%d" % (indicator_pos, icon_pos))

pill_area = lens_area

# 胶囊里装的是图标文字：任何模糊都在糊字，必须 frost=0（LiquidGlass 里 frost<=0 直接跳过 blur）
check("胶囊 frost = 0（否则镜像图标文字被糊）",
      bool(re.search(r"frost = 0f", pill_area))
      or "frost = 0f" in chrome,
      "胶囊还在开 blur ⇒ 图标文字化成色块")

# 折射位移 ≤ 11dp：再大就会把底栏下沿那条高光拽进胶囊（底部一条亮带 + 彩虹碎点）
m = re.search(r"refractAmount = ([\d.]+)f", chrome)
val = float(m.group(1)) if m else -1.0
check("胶囊折射位移对齐 prism_ui（refraction=14dp）",
      0 < val <= 14.0,
      "位移 %s dp 太大或缺失" % val)

check("胶囊关闭色散（11sp 的字会被彩边糊掉）",
      "chromatic = false" in chrome,
      "胶囊还在开色散 ⇒ 文字镶彩边")

check("胶囊宽度占满一格（不额外减 pad）",
      "val pillWDp = tabWDp" in chrome,
      "pillWDp 减了 pad*2 ⇒ 胶囊中心偏左")

check("底栏 prism_ui 62dp/pad4",
      "val barHeight = 62.dp" in chrome and "val pad = 4.dp" in chrome)
check("胶囊是真胶囊（corner 27 = 54dp 高的一半）",
      "corner = 27" in chrome,
      "圆角不等于高度一半 ⇒ 看着像长方形")
check("胶囊高度 = 条高 - 上下 pad",
      "val pillHDp = (barHeight - pad * 2)" in chrome)
# 2026-12-28 iOS 26 规格：长按鼓起 1.39 倍（56dp→78dp，上下各超出底栏约 7dp）；
# 缩放走 layerBlock 让玻璃连采样内容一起缩放
check("长按鼓起 1.39 倍超出底栏框且走 layerBlock",
      "0.39f * lens" in chrome and "layerBlock = indicatorScale" in chrome,
      "放大必须走 layerBlock，否则透镜里的画面会被裁一半")

# ── 4. 更新源必须有 raw 直连 ───────────────────────────────
# 事故 2026-12-04：删掉 raw 只剩 jsDelivr 三节点，缓存污染后用户收不到更新。
check("更新源含 raw.githubusercontent 直连",
      "raw.githubusercontent.com" in updater,
      "缺 raw 源，CDN 全脏时会漏更新")

# ── 5. version.json 新字段 ─────────────────────────────────
# 迁移到徒步小记结构后，读取端用 tag/url；旧字段只有 version/apk 会漏。
check("UpdateChecker 读 tag 字段", 'optString("tag"' in updater)
check("UpdateChecker 读 url 字段（带 apk 兼容）",
      'optString("url"' in updater and 'optString("apk"' in updater)
if VERSION_JSON.exists():
    try:
        d = json.loads(read(VERSION_JSON))
        check("version-android.json 含 tag/url",
              "tag" in d and "url" in d, str(list(d.keys())))
    except Exception as e:
        check("version-android.json 可解析", False, str(e))

# ── 6. FileProvider cache-path ─────────────────────────────
# 事故 2026-12-04：下载器改用 cacheDir/downloads，FileProvider 只有 files-path → 安装崩溃。
check("FileProvider 含 cache-path（下载目录）",
      "cache-path" in filepaths and "downloads" in filepaths,
      "缺 cache-path，安装器拿不到 APK")

# ── 7. 签名校验 ────────────────────────────────────────────
check("IntegrityPin 有 64 位 SHA-256",
      bool(re.search(r"CERT_SHA256\s*=\s*\"[0-9a-f]{64}\"", pin)))
check("下载器调用签名校验",
      "verify(" in downloader and "IntegrityPin.CERT_SHA256" in downloader)

# ── 8. 断点续传 + 状态机 ───────────────────────────────────
check("下载器有 StateFlow 状态机", "MutableStateFlow" in downloader and "sealed class State" in downloader)
check("下载器有 Range 续传", '"Range"' in downloader and "bytes=" in downloader)
check("下载器有 .part 保留（失败不删）", ".part" in downloader)

# ── 9. 通知点击打开 App ────────────────────────────────────
reminder = read(SRC / "data/ReminderScheduler.kt")
check("通知有 setContentIntent（点击可打开 App）", "setContentIntent" in reminder)
check("通知发送前权限双检", "areNotificationsEnabled" in reminder)

# ── 10. 设置页震动开关 ─────────────────────────────────────
dialogs = read(DIALOGS)
# 用户 2026-12-04 要求：震动默认开，设置页不展示开关

# ── 11. 版本号与清单一致 ───────────────────────────────────
vc_m = re.search(r"val vc\s*=\s*(\d+)", build)
if vc_m and VERSION_JSON.exists():
    vc = int(vc_m.group(1))
    expected = f"1.{vc//121%11}.{vc//11%11}.{vc%11}"
    d = json.loads(read(VERSION_JSON))
    check("build.gradle vc 与 version.json 一致",
          d.get("version") == expected,
          f"vc={vc} → {expected}, 清单={d.get('version')}")

# ── 12. 老 API 残留 ────────────────────────────────────────
all_kt = "\n".join(read(p) for p in SRC.rglob("*.kt"))
for dead in ["pickFastest(", "markChecked(", "isSkipped(", "downloadMirrors("]:
    check(f"无残留旧 API {dead}", dead not in all_kt)

# ── 输出 ───────────────────────────────────────────────────
fails = [r for r in results if not r[1]]
for name, ok, detail in results:
    print(("PASS  " if ok else "FAIL  ") + name + ((" — " + detail) if detail and not ok else ""))
print(f"\n{len(results) - len(fails)}/{len(results)} 通过")
sys.exit(1 if fails else 0)
