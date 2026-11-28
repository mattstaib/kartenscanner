"""Tiny adb UI driver for taking store screenshots.

python ui.py shot <name>            -> screenshot to scratchpad/shots/<name>.png
python ui.py find                   -> list visible texts / content-descs with centers
python ui.py tap <text>             -> tap the first node whose text or content-desc contains <text>
python ui.py xy <x> <y>             -> tap coordinates
python ui.py key <keycode>          -> e.g. BACK
"""
import os
import re
import subprocess
import sys

ADB = os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk", "platform-tools", "adb.exe")
HERE = os.path.dirname(os.path.abspath(__file__))


def adb(*args, binary=False):
    r = subprocess.run([ADB, *args], capture_output=True)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    out = []
    for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        t, d, x1, y1, x2, y2 = m.groups()
        if t or d:
            out.append((t, d, (int(x1) + int(x2)) // 2, (int(y1) + int(y2)) // 2))
    return out


cmd = sys.argv[1]
if cmd == "shot":
    os.makedirs(os.path.join(HERE, "shots"), exist_ok=True)
    p = os.path.join(HERE, "shots", sys.argv[2] + ".png")
    open(p, "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    print(p)
elif cmd == "find":
    for t, d, x, y in nodes():
        print(f"{x:5d},{y:5d}  {t!r} {d!r}")
elif cmd == "tap":
    want = sys.argv[2]
    for t, d, x, y in nodes():
        if want in t or want in d:
            adb("shell", "input", "tap", str(x), str(y))
            print("tapped", repr(t or d), x, y)
            break
    else:
        print("NOT FOUND", want)
elif cmd == "xy":
    adb("shell", "input", "tap", sys.argv[2], sys.argv[3])
elif cmd == "key":
    adb("shell", "input", "keyevent", "KEYCODE_" + sys.argv[2])
elif cmd == "swipe":
    adb("shell", "input", "swipe", *sys.argv[2:6], "400")
