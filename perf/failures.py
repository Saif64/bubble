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
