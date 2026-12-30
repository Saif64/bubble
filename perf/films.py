"""Films of an opening from nothing, as single pictures large enough to look at."""
import os
import subprocess
import time

import measure as m


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    for apk in ("a", "b"):
        m.install(apk, "speed-profile")
        m.sh(f"am start -W -n {m.ACT}")
        time.sleep(45)
        m.sh(f"am force-stop {m.PKG}")
        m.sh(f"cmd package compile -m speed-profile -f {m.PKG}", timeout=300)
        for r in range(4):
            m.sh(f"am force-stop {m.PKG}")
            m.sh("input keyevent HOME")
            time.sleep(3)
            rec = subprocess.Popen(["adb", "shell", "screenrecord --size 540x1200 --bit-rate 8000000 --time-limit 9 /sdcard/start.mp4"])
            time.sleep(1.5)
            out = m.sh(f"am start -W -n {m.ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
            rec.wait(timeout=30)
            time.sleep(1)
            print(apk, r, out.replace("\n", " "), "fully", m.drawn(), flush=True)
            m.adb("pull", "/sdcard/start.mp4", f"{m.OUT}/{apk}{r}.mp4")


if __name__ == "__main__":
    main()
