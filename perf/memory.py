"""How much memory each APK holds after filing the same store, and after every page has been opened."""
import json
import re
import time

import measure as m


def held(apk, when):
    out = m.sh(f"dumpsys meminfo {m.PKG}")
    grab = lambda k: int(re.search(k + r":?\s+(\d+)", out).group(1))
    row = dict(native=grab(r"\n\s+Native Heap"), java=grab(r"\n\s+Dalvik Heap"), total=grab("TOTAL PSS"))
    m.results.setdefault(when, {}).setdefault(apk, []).append(row)
    print(apk, when, row, flush=True)


def settle():
    last = None
    for _ in range(80):
        time.sleep(3)
        now = m.cpu(m.pid())[1]
        if last is not None and now - last < 60:
            return
        last = now


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    w, h = map(int, re.search(r"(\d+)x(\d+)", m.sh("wm size")).groups())
    top = int(h * 0.62)
    for apk in "abc":
        m.install(apk, "speed-profile")
        m.sh("logcat -c")
        t = time.time()
        m.sh(f"am start -W -n {m.ACT}")
        settle()
        held(apk, "after filing the store")
        m.shot(f"{apk}-filed")
        for r in range(2):
            m.sh(f"am force-stop {m.PKG}; am start -W -n {m.ACT}")
            settle()
            held(apk, "opened")
            for i in range(4):
                m.sh(f"input swipe {int(w * .85)} {top} {int(w * .15)} {top} 180")
                time.sleep(3)
                if r == 0:
                    m.shot(f"{apk}-page{i}")
            for _ in range(4):
                m.sh(f"input swipe {int(w * .15)} {top} {int(w * .85)} {top} 180")
                time.sleep(1)
            m.tap(m.find("Friend 1"))
            time.sleep(5)
            m.sh("input keyevent BACK")
            settle()
            held(apk, "every page seen")
        print(apk, "crashes:", m.sh("logcat -d | grep -E 'FATAL|UnsatisfiedLink|libbubble' | head -5"), flush=True)
        json.dump(m.results, open(f"{m.OUT}/results.json", "w"), indent=1)


if __name__ == "__main__":
    main()
