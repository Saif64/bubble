"""Opens every screen of both versions over the same texts and puts the pictures side by side; prints crashes and what a
screen reader is told."""
import os
import re
import subprocess
import sys
import time

import measure as m

APKS, OUT = sys.argv[1], sys.argv[2]


def crash(apk, name):
    out = m.sh("logcat -d -b crash -v brief | head -60")
    if out.strip():
        print(f"!! CRASH {apk} {name}\n{out}", flush=True)
        m.sh("logcat -b crash -c")


def words(tree):
    """What is said, in order."""
    said = []
    for s in re.findall(r"<node [^>]*?>", tree):
        t, d = re.search(r' text="([^"]*)"', s).group(1), re.search(r'content-desc="([^"]*)"', s).group(1)
        kind = re.search(r'class="([^"]*)"', s).group(1).split(".")[-1]
        flags = "".join(c for c, k in (("c", "clickable"), ("l", "long-clickable"), ("s", "selected"), ("k", "checked"), ("h", "heading"), ("r", "scrollable")) if f'{k}="true"' in s)
        if t or d or flags:
            said.append(f"{kind}[{flags}] {d or t}"[:110])
    return said


def start(extra=""):
    m.sh(f"am force-stop {m.PKG}")
    m.sh(f"am start -W -n {m.ACT} {extra}")
    time.sleep(5)


def screens(apk, w, h):
    mid, low = w // 2, int(h * 0.62)

    def left():
        m.sh(f"input swipe {int(w * .85)} {low} {int(w * .15)} {low} 180")
        time.sleep(1.5)

    def keep(name):
        m.shot(f"{apk}-{name}")
        with open(f"{OUT}/{apk}-{name}.txt", "w") as f:
            f.write("\n".join(words(m.tree())) + "\n")
        crash(apk, name)

    start()
    keep("1-foryou")
    for n, tab in enumerate(("people", "money", "deliveries", "unknown", "other")):
        left()
        keep(f"{n + 2}-{tab}")
    start()
    left()
    for i in range(3):
        m.sh(f"input swipe {mid} {int(h * .75)} {mid} {int(h * .3)} 120")
        time.sleep(0.8)
    keep("7-people-down")
    start()
    f = m.find("Filter") or m.find("Filter", exact=False)
    m.tap(f)
    time.sleep(1.5)
    keep("8-filter")
    m.sh("input keyevent BACK")
    time.sleep(1)
    left()
    row = m.find("Friend 1")
    if row:
        m.sh(f"input swipe {row[0]} {row[1]} {row[0]} {row[1]} 900")
        time.sleep(1.5)
        keep("9-menu")
        m.sh("input keyevent BACK")
    m.sh("cmd uimode night yes")
    time.sleep(3)
    keep("10-people-night")
    m.sh("settings put system font_scale 1.3")
    time.sleep(3)
    start()
    keep("11-big-text-night")
    left()
    keep("12-big-text-people")
    m.sh("settings put system font_scale 1.0")
    m.sh("cmd uimode night no")
    time.sleep(3)


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    w, h = map(int, re.search(r"(\d+)x(\d+)", m.sh("wm size")).groups())
    names = [n[:-4] for n in sorted(os.listdir(APKS)) if n.endswith(".apk")]
    for apk in names:
        m.install(apk, "speed-profile")
        m.sh("logcat -b crash -c")
        m.sh(f"am start -W -n {m.ACT}")
        time.sleep(40)
        crash(apk, "first start")
        try:
            screens(apk, w, h)
        except Exception as e:
            print("!! failed", apk, repr(e), flush=True)
            m.shot(f"{apk}-failed")
            crash(apk, "failed")
        m.film(apk, 0)
        for kind, n in (("cold", 5), ("warm", 3)):
            for _ in range(n):
                print(apk, kind, m.start_once(kind, apk), flush=True)
        print(apk, m.sh(f"dumpsys meminfo {m.PKG} | grep -E 'TOTAL PSS|Java Heap|Native Heap|Graphics|Code:'"))
    for name in sorted(n[2:] for n in os.listdir(OUT) if n.startswith("a-") and n.endswith(".png")):
        if os.path.exists(f"{OUT}/b-{name}"):
            subprocess.run(["convert", f"{OUT}/a-{name}", f"{OUT}/b-{name}", "+append", "-quality", "82", f"{OUT}/{name[:-4]}.webp"], check=False)
            os.remove(f"{OUT}/a-{name}")
            os.remove(f"{OUT}/b-{name}")


if __name__ == "__main__":
    main()
