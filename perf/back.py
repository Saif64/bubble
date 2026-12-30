"""Into a long chat and back, each way by itself, from the People tab and from For you; then openings after Android cleared the app."""
import os
import re
import time

import measure as m


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    w, h = map(int, re.search(r"(\d+)x(\d+)", m.sh("wm size")).groups())
    names = [n[:-4] for n in sorted(os.listdir(m.APKS)) if n.endswith(".apk")]
    for r in range(2):
        for apk in names:
            m.install(apk, "speed-profile")
            m.sh(f"am start -W -n {m.ACT}")
            time.sleep(40)
            m.go_home()
            m.sh(f"input swipe {int(w * .85)} {int(h * .45)} {int(w * .15)} {int(h * .45)} 180")
            time.sleep(1.5)
            row = m.find("Friend 1")
            m.tap(row)
            time.sleep(2)
            m.sh("input keyevent BACK")
            time.sleep(1.5)
            for _ in range(7):
                with m.Action(apk, "into the chat", settle=0.9):
                    m.tap(row)
                    time.sleep(1)
                with m.Action(apk, "back from the chat", settle=0.9):
                    m.sh("input keyevent BACK")
                    time.sleep(1)
            m.shot(f"{apk}-{r}-back")
            for _ in range(4):
                x = m.start_once("killed", apk)
                m.results.setdefault("open: killed", {}).setdefault(apk, []).append(x)
                print(apk, "killed", x, flush=True)
    m.summary(names)


if __name__ == "__main__":
    main()
