"""完整验证快速语法：打开→输入 Task !h 9:00→收键盘→保存→看列表结果"""
import subprocess
import time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
S = "emulator-5554"
SC = 1080 / 504.0


def run(*a):
    return subprocess.run([ADB, "-s", S] + list(a), capture_output=True, text=True)


def shot(path):
    r = subprocess.run([ADB, "-s", S, "exec-out", "screencap", "-p"], capture_output=True)
    open(path, "wb").write(r.stdout)


def tap(x, y, pause=0.9):
    run("shell", "input", "tap", str(int(x * SC)), str(int(y * SC)))
    time.sleep(pause)


def main():
    for _ in range(30):
        st = run("get-state").stdout
        if "device" in st and "offline" not in st:
            break
        time.sleep(1)

    tap(449, 913, 1.5)       # 添加钮（深色模式位置）
    tap(250, 282, 1.0)       # 内容框
    run("shell", "input", "text", "Task%s!h%s9:00")
    time.sleep(0.6)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qv_1_typed.png")
    # 收键盘
    run("shell", "input", "keyevent", "4")
    time.sleep(1.0)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qv_2_nokb.png")
    # 保存按钮（收键盘后弹窗回到全屏中间，约 y=840）
    tap(353, 840, 1.5)
    shot(r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/qv_3_result.png")
    print("done")


if __name__ == "__main__":
    main()
