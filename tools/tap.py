"""点击工具（图片显示坐标→实际坐标自动换算×2.142）。用法: python tools/tap.py <imgX> <imgY>"""
import subprocess
import sys

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
SCALE = 1080 / 504.0  # 模拟器 1080x2340，看图工具缩放显示 504x1080
x = int(float(sys.argv[1]) * SCALE)
y = int(float(sys.argv[2]) * SCALE)
subprocess.run([ADB, "-s", "emulator-5554", "shell", "input", "tap", str(x), str(y)], check=True)
print("tapped", x, y)
