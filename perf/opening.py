"""Opening only: from nothing, after Android cleared it from memory, and still in memory. Six, three and four times, two rounds."""
import json
import os
import re
import time

import measure as m
import trace as t


def ready():
    """When the chats had been read, in ms after the process began."""
    out = m.sh("logcat -d -v brief -s bubbleperf | grep 'load ends' | head -1")
    x = re.search(r"@(\d+)", out)
    return int(x.group(1)) if x else None


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    names = [n[:-4] for n in sorted(os.listdir(m.APKS)) if n.endswith(".apk")]
    for r in range(2):
        for apk in names:
            m.install(apk, "speed-profile")
            m.sh(f"am start -W -n {m.ACT}")
            time.sleep(45)
            for kind, n in (("cold", 6), ("killed", 3), ("warm", 4)):
                for _ in range(n):
                    row = m.start_once(kind, apk)
                    row["chats_read"] = ready() if kind != "warm" else None
                    m.results.setdefault(f"open: {kind}", {}).setdefault(apk, []).append(row)
                    print(apk, kind, row, flush=True)
            t.film(f"{apk}-{r}")
            with open(f"{m.OUT}/results.json", "w") as f:
                json.dump(m.results, f)


if __name__ == "__main__":
    main()
