"""截图工具：adb screencap，避免 Git Bash 路径转换坑。用法: python tools/shot.py <out.png>"""
import subprocess
import sys

ADB = r"C:/Users/NIU-XC/Desktop/buddy/2026-08-07-13-58-04/android-sdk/platform-tools/adb.exe"
out = sys.argv[1] if len(sys.argv) > 1 else r"C:/Users/NIU-XC/Desktop/buddy/2026-10-27-09-18-18/todo-android/.tmp-shots/todo_shot.png"
with open(out, "wb") as f:
    subprocess.run([ADB, "-s", "emulator-5554", "exec-out", "screencap", "-p"], stdout=f, check=True)
print("saved", out)
