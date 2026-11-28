"""Checks the Play store texts in fastlane/metadata/android/<locale>/ against Play's length limits."""
import os
import sys

root = sys.argv[1]
limits = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
ok = True
for loc in sorted(os.listdir(root)):
    parts = []
    for f, lim in limits.items():
        p = os.path.join(root, loc, f)
        n = len(open(p, encoding="utf-8").read().rstrip("\n"))
        flag = "" if n <= lim else " TOO LONG"
        ok &= n <= lim
        parts.append(f"{f.split('.')[0]}={n}/{lim}{flag}")
    print(loc, " ".join(parts))
print("OK" if ok else "FIX NEEDED")
