"""一次进程内完成 adb 点击/截图/属性读取，避免多次 spawn 触发 daemon 重启。
用法: python tools/probe.py <out.png> [tapX tapY]  (tapX/tapY 是504x1080显示坐标)
"""
import subprocess
import sys
import time

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
SCALE = 1080 / 504.0
def pick_serial():
    r = subprocess.run([ADB, "devices"], capture_output=True, text=True)
    for line in (r.stdout or "").splitlines():
        parts = line.split()
        if len(parts) >= 2 and parts[1] == "device" and parts[0].startswith("emulator-"):
            return parts[0]
    return "emulator-5554"

SERIAL = pick_serial()


def run(args, check=False):
    return subprocess.run([ADB, "-s", SERIAL] + args, capture_output=True, check=check)


def wait_ready():
    for _ in range(20):
        r = run(["get-state"])
        if b"device" in r.stdout and b"offline" not in r.stdout:
            return True
        time.sleep(1)
    return False


def main():
    out = sys.argv[1]
    taps = []
    if len(sys.argv) >= 4:
        taps = [(int(float(sys.argv[2]) * SCALE), int(float(sys.argv[3]) * SCALE))]
    if not wait_ready():
        print("device not ready")
        sys.exit(1)
    for x, y in taps:
        run(["shell", "input", "tap", str(x), str(y)])
        print("tapped", x, y)
        time.sleep(1)
    time.sleep(1)
    r = subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True)
    if r.returncode == 0 and r.stdout:
        with open(out, "wb") as f:
            f.write(r.stdout)
        print("saved", out)
    else:
        print("screenshot failed", r.returncode, r.stderr[:200])
        sys.exit(1)


if __name__ == "__main__":
    main()
