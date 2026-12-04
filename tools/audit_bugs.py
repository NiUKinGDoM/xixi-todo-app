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

# ── 1. 胶囊 blur ───────────────────────────────────────────
# 事故 2026-12-04：给胶囊加 blur(6dp) 后，真机截图显示图标文字被糊成紫色色块。
# 原因：胶囊画在图标上层，blur 直接糊掉了图标。玻璃感靠高光+veil，不靠 blur。
pill_block = ""
m = re.search(r"// ② 选中胶囊.*?(?=\n        \}\n    \}\n\})", chrome, re.S)
if m:
    pill_block = m.group(0)
check("胶囊无 blur（否则糊住图标文字）",
      "blur(" not in pill_block,
      "pill block 里出现 blur()" if "blur(" in pill_block else "")

# ── 2. 镜像层坐标系 ────────────────────────────────────────
# 事故 2026-12-04：抄官方 height(barHeight-pad)+padding(pad)，
# 官方底栏64dp/pad4 成立，本项目62dp/pad6 → 镜像图标上移3dp右移6dp → 折射"歪"。
mirror_m = re.search(r"val mirrorEffects.*?if \(gpuEffectsUsable.*?\n\s*Row\((.*?)\.drawBackdrop\(", chrome, re.S)
mirror_mod = mirror_m.group(1) if mirror_m else ""
# 用全文匹配（mirror_mod 正则会被 graphicsLayer 内的括号截断）
mirror_area = chrome[chrome.find("val mirrorEffects"):chrome.find("// ③ 图标")]
check("镜像层用官方尺寸（fillMaxWidth + height + padding）",
      "fillMaxWidth()" in mirror_area and "height(barHeight - pad * 2)" in mirror_area
      and "padding(horizontal = pad)" in mirror_area,
      "镜像层尺寸不符官方配方")
# 官方要求镜像层 padding(horizontal=pad)，已由 3.5 节的规则覆盖

# ── 3. 镜像层 lens 必须按 pressProgress ────────────────────
# 事故 2026-12-04：恒定 lens(10dp,10dp) 静止时也在扭曲图标。
# 镜像层的 lens 在 mirrorEffects 块里（第 468 行附近），用宽松匹配抓 "* p"
mirror_lens_ok = bool(re.search(r"lens\(\d+f\.dp\.toPx\(\) \* p,", chrome))
check("镜像层 lens 乘 pressProgress",
      mirror_lens_ok,
      "lens 未乘 progress（静止也会扭曲图标）" if not mirror_lens_ok else "")

# ── 3.5 lens 必须照官方配方 ───────────────────────────────
# 官方 LiquidBottomTabs：镜像层 lens(24p,24p)，胶囊 lens(10p,14p,chromaticAberration=true)。
# 两层比例本就不同（1.0 vs 0.71），这是官方设计。别"统一"它们。
check("镜像层 lens 官方 24/24", "lens(24f.dp.toPx() * p, 24f.dp.toPx() * p)" in chrome)
check("胶囊 lens 官方 10/14 + 色差",
      "lens(10f.dp.toPx() * p, 14f.dp.toPx() * p" in chrome and "chromaticAberration = true" in chrome)
check("胶囊宽度占满一格（不额外减 pad）",
      "val pillWDp = tabWDp" in chrome,
      "pillWDp 减了 pad*2 ⇒ 胶囊中心偏左")
check("镜像层 y 与胶囊对齐（无横线）",
      "padPx.roundToInt()" in chrome and ".offset { IntOffset(0, padPx.roundToInt()) }" in chrome,
      "镜像层 y=0 与胶囊 y=padPx 错位 ⇒ 底部露横线")

check("底栏官方 64dp/pad4",
      "val barHeight = 64.dp" in chrome and "val pad = 4.dp" in chrome)
check("胶囊 shape 为真正胶囊（圆角50dp）",
      "RoundedCornerShape(50.dp)" in chrome,
      "固定圆角 26dp 在高胶囊上会变长方形")
check("镜像层 blur 官方 8dp（常驻）",
      "blur(8f.dp.toPx())" in chrome,
      "blur 太小 ⇒ 折射只覆盖上半部分")
check("镜像层与图标层同 padding",
      chrome.count(".padding(horizontal = pad)") >= 2,
      "镜像层/图标层缺 padding(horizontal=pad)")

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
