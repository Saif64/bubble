"""Prints every failed test with the top of its trace, and copies the pictures that differ, half size."""
import glob
import os
import subprocess
import sys
import xml.etree.ElementTree as E

app, out = sys.argv[1] + "/app", sys.argv[2]
ran = bad = 0
for f in sorted(glob.glob(f"{app}/build/test-results/testDebugUnitTest/*.xml")):
    for case in E.parse(f).getroot().iter("testcase"):
        ran += 1
        for x in list(case.findall("failure")) + list(case.findall("error")):
            bad += 1
            text = (x.text or "").split("\n")
            ours = [l for l in text if "io.github.saif64" in l or "Caused by" in l][:6]
            print(f"FAILED {case.get('classname').split('.')[-1]}.{case.get('name')}\n   " + "\n   ".join(text[:3] + ours))
print(f"{ran} tests, {bad} failed")
for f in glob.glob(f"{app}/build/reports/lint-results-debug.txt"):
    print(open(f).read()[:6000])
for f in sorted(glob.glob(f"{app}/build/outputs/roborazzi/*_compare.png")):
    subprocess.run(["convert", f, "-resize", "60%", "-quality", "80", f"{out}/{os.path.basename(f)[:-4]}.webp"], check=False)
# The pictures as this run draws them, where they differ from the approved ones.
changed = subprocess.run(["git", "-C", sys.argv[1], "status", "--porcelain", "-uall", "app/src/test/screenshots"], capture_output=True, text=True).stdout
os.makedirs(f"{out}/goldens", exist_ok=True)
for line in changed.splitlines():
    print(line)
    f = f"{sys.argv[1]}/{line[3:].strip(chr(34))}"
    if os.path.exists(f):
        subprocess.run(["cp", f, f"{out}/goldens/"], check=False)
