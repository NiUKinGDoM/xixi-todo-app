"""真机验证快速语法：点添加钮 → 点内容框 → 输入 ASCII 语法 → 截图 → 点保存 → 截图"""
import subprocess
import sys
import time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
S = "emulator-5554"
SCALE = 1080 / 504.0


def run(*args):
    return subprocess.run([ADB, "-s", S] + list(args), capture_output=True, text=True)


def wait():
    for _ in range(30):
        if "device" in run("get-state").stdout and "offline" not in run("get-state").stdout:
            return True
        time.sleep(1)
    return False


def tap_disp(x, y):
    run("shell", "input", "tap", str(int(x * SCALE)), str(int(y * SCALE)))
    time.sleep(0.6)


def shot(path):
    r = subprocess.run([ADB, "-s", S, "exec-out", "screencap", "-p"], capture_output=True)
    with open(path, "wb") as f:
        f.write(r.stdout)
    print("saved", path)


def main():
    text = sys.argv[1] if len(sys.argv) > 1 else "Task !h 9:00"
    if not wait():
        print("not ready"); sys.exit(1)
    tap_disp(449, 913)      # 添加钮
    tap_disp(250, 270)      # 内容输入框
    # input text 不支持空格（要用 %s），这里替换
    safe = text.replace(" ", "%s")
    run("shell", "input", "text", safe)
    time.sleep(0.5)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/quick_typed.png")
    print("typed:", text)


if __name__ == "__main__":
    main()
