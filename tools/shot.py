"""截图工具：adb screencap，避免 Git Bash 路径转换坑。用法: python tools/shot.py <out.png>"""
import subprocess
import sys

ADB = r"D:/AndroidDev/sdk/platform-tools/adb.exe"
out = sys.argv[1] if len(sys.argv) > 1 else r"D:/Desktop/buddy/todo-android/.tmp-shots/todo_shot.png"
with open(out, "wb") as f:
    subprocess.run([ADB, "-s", "emulator-5554", "exec-out", "screencap", "-p"], stdout=f, check=True)
print("saved", out)
