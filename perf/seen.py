"""When the tabs and the chats can really be seen after a tap on the icon: read from films of the screen, not from what
the app or Android says. Time counts from the first picture in which Bubble's opening screen shows."""
import json
import os
import re
import statistics as st
import subprocess
import time

import measure as m

W, H = 54, 120


def pictures(path):
    """Each picture of the film that is unlike the one before: (ms, pixels)."""
    p = subprocess.run(["ffmpeg", "-loglevel", "info", "-i", path, "-vf", f"scale={W}:{H}:flags=area,showinfo", "-fps_mode", "passthrough", "-pix_fmt", "rgb24", "-f", "rawvideo", "-"],
                       capture_output=True)
    at = [float(x) * 1000 for x in re.findall(r"pts_time:([\d.]+)", p.stderr.decode(errors="replace"))]
    size = W * H * 3
    return [(t, p.stdout[i * size:(i + 1) * size]) for i, t in enumerate(at) if len(p.stdout) >= (i + 1) * size]


def share(pic, box, test):
    x0, y0, x1, y1 = (int(v) for v in (box[0] * W, box[1] * H, box[2] * W, box[3] * H))
    hits = n = 0
    for y in range(y0, y1):
        for x in range(x0, x1):
            i = (y * W + x) * 3
            n += 1
            hits += test(*pic[i:i + 3])
    return hits / max(n, 1)


def read(path):
    """Light theme: the icon's green in the middle, the black New pill, the blue card."""
    splash = tabs = chats = landed = None
    last = None
    for t, pic in pictures(path):
        if splash is None and share(pic, (.35, .40, .65, .60), lambda r, g, b: g > 120 and g > r + 50 and g > b + 40) > .25 and share(pic, (0, .1, .1, .3), lambda r, g, b: min(r, g, b) > 200) > .9:
            splash = t
        if splash is None:
            continue
        if tabs is None and share(pic, (.72, .89, .95, .94), lambda r, g, b: max(r, g, b) < 70) > .25:
            tabs = t
        blue = share(pic, (.05, .50, .95, .72), lambda r, g, b: b > 200 and b > r + 90 and b > g + 70)
        if chats is None and blue > .12:
            chats = t
        if chats is not None and last is not None and sum(abs(a - b) for a, b in zip(pic, last)) / len(pic) > .6:
            landed = t
        last = pic
    return {k: round(v - splash) if v is not None and splash is not None else None for k, v in (("tabs", tabs), ("chats", chats), ("landed", landed or chats))}


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard; cmd uimode night no")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    all_ = {}
    for r in range(3):
        for apk in ("a", "b"):
            m.install(apk, "speed-profile")
            m.sh("logcat -b crash -c")
            m.sh(f"am start -W -n {m.ACT}")
            time.sleep(40 if r == 0 else 15)
            for i in range(6):
                m.sh(f"am force-stop {m.PKG}")
                m.sh("input keyevent HOME")
                time.sleep(2.5)
                rec = subprocess.Popen(["adb", "shell", "screenrecord --size 540x1200 --bit-rate 6000000 --time-limit 7 /sdcard/start.mp4"])
                time.sleep(1.2)
                m.sh(f"am start -n {m.ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
                rec.wait(timeout=30)
                time.sleep(.7)
                m.front(f"{apk} seen")
                film = f"/tmp/{apk}{r}{i}.mp4"
                m.adb("pull", "/sdcard/start.mp4", film)
                row = read(film)
                print(apk, r, row, flush=True)
                all_.setdefault(apk, []).append(row)
                if r == 0 and i == 0:
                    subprocess.run(["cp", film, f"{m.OUT}/{apk}.mp4"], check=False)
            json.dump(all_, open(f"{m.OUT}/seen.json", "w"))
    for apk, rows in all_.items():
        print(apk, {k: (round(st.median(v)), min(v), max(v), len(v)) for k in ("tabs", "chats", "landed") for v in [[x[k] for x in rows if x[k] is not None]] if v})


if __name__ == "__main__":
    main()
