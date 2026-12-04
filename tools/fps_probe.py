# -*- coding: utf-8 -*-
"""测帧率基线：重置 gfxinfo → 滚动列表 → 读 Janky 帧统计。截图不落桌面。"""
import subprocess, sys, time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
PKG = "com.xixi.todo.nativeapp"


def run(*args):
    return subprocess.run([ADB] + list(args), capture_output=True, text=True)


def serial():
    r = run("devices")
    for line in (r.stdout or "").splitlines():
        p = line.split()
        if len(p) >= 2 and p[1] == "device" and p[0].startswith("emulator-"):
            return p[0]
    return None


def main():
    s = serial()
    if not s:
        print("no device"); return 1
    tag = sys.argv[1] if len(sys.argv) > 1 else "probe"

    run("-s", s, "shell", "dumpsys", "gfxinfo", PKG, "reset")
    time.sleep(0.5)

    # 在列表区来回滚动 8 次（避开底栏和顶栏）
    for i in range(8):
        up = 750 if i % 2 == 0 else 350
        down = 350 if i % 2 == 0 else 750
        run("-s", s, "shell", "input", "swipe", "540", str(up), "540", str(down), "300")
        time.sleep(0.15)
    time.sleep(1)

    r = run("-s", s, "shell", "dumpsys", "gfxinfo", PKG)
    lines = r.stdout.splitlines()
    for line in lines:
        if any(k in line for k in (
            "Janky frames", "50th percentile", "90th percentile", "95th percentile",
            "Number of Frame Rate", "Number of Missed", "Total frames",
        )):
            print(f"[{tag}] {line.strip()}")

    # 保存原始数据供对比
    out = f"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/gfx_{tag}.txt"
    open(out, "w", encoding="utf-8").write(r.stdout)
    print(f"[{tag}] raw -> {out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
