"""单进程内 wait-for-device + install + launch，避开 adb daemon 反复重启。"""
import subprocess
import sys
import time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
APK = r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/app/build/outputs/apk/debug/app-debug.apk"
PKG = "com.xixi.todo.nativeapp"
def pick():
    r = subprocess.run([ADB, "devices"], capture_output=True, text=True)
    for line in (r.stdout or "").splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device" and parts[0].startswith("emulator-"):
            return parts[0]
    return "emulator-5554"

S = pick()


def run(args):
    return subprocess.run([ADB, "-s", S] + args, capture_output=True, text=True)


def wait():
    for _ in range(30):
        r = run(["get-state"])
        if "device" in r.stdout and "offline" not in r.stdout:
            return True
        time.sleep(1)
    return False


def main():
    if not wait():
        print("device not ready"); sys.exit(1)
    r = run(["install", "-r", APK])
    print("install:", (r.stdout + r.stderr).strip()[-200:])
    if "Failure" in (r.stdout + r.stderr):
        sys.exit(1)
    run(["shell", "am", "force-stop", PKG])
    run(["shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1"])
    print("launched, waiting boot...")
    time.sleep(6)
    # 确认进程活着
    r = run(["shell", "pidof", PKG])
    print("pid:", r.stdout.strip() or "DEAD")


if __name__ == "__main__":
    main()
