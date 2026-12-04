"""完整一次进程内：打开添加→点内容框→输入语法→截图→保存→截图"""
import subprocess
import time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
S = "emulator-5554"
SC = 1080 / 504.0


def run(*a):
    return subprocess.run([ADB, "-s", S] + list(a), capture_output=True, text=True)


def wait():
    for _ in range(30):
        st = run("get-state").stdout
        if "device" in st and "offline" not in st:
            return True
        time.sleep(1)
    return False


def tap_disp(x, y, pause=0.8):
    run("shell", "input", "tap", str(int(x * SC)), str(int(y * SC)))
    time.sleep(pause)


def shot(path):
    r = subprocess.run([ADB, "-s", S, "exec-out", "screencap", "-p"], capture_output=True)
    open(path, "wb").write(r.stdout)
    print("saved", path)


def main():
    assert wait(), "device not ready"
    # 打开添加
    tap_disp(449, 913, 1.2)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qt_1_open.png")
    # 点内容框（图上 y≈280）
    tap_disp(250, 282, 1.0)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qt_2_focus.png")
    # 输入 ASCII 语法：Task !h 9:00
    run("shell", "input", "text", "Task%s!h%s9:00")
    time.sleep(1.0)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qt_3_typed.png")
    # 保存（图上 x≈353 y≈840）
    tap_disp(353, 840, 1.2)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qt_4_saved.png")


if __name__ == "__main__":
    main()
