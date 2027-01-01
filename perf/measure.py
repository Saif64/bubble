"""Runs each APK on the emulator over the same store and prints CPU time per action (main thread and whole app), the
message provider's CPU time, frame times and start times. CPU time comes from /proc, so it holds up on a slow machine."""
import json
import os
import re
import statistics as st
import subprocess
import sys
import time

APKS, OUT = sys.argv[1], sys.argv[2]
HERE = os.path.dirname(os.path.abspath(__file__))
PKG = "io.github.saif64.bubble"
ACT = f"{PKG}/.MainActivity"
PART = os.environ.get("PART", "all")
results = {}
wrong = []


class Lost(Exception):
    """The step didn't do what it was for, so its numbers say nothing."""


def adb(*args, check=False, timeout=120, text=True):
    r = subprocess.run(["adb", *args], capture_output=True, text=text, timeout=timeout)
    if check and r.returncode:
        print("adb", args, r.stdout, r.stderr)
    return r.stdout if not text else r.stdout.strip()


def sh(cmd, timeout=120):
    return adb("shell", cmd, timeout=timeout)


def root():
    print(adb("root"))
    time.sleep(3)
    adb("wait-for-device")


def shot(name):
    data = adb("exec-out", "screencap -p", text=False)
    path = f"{OUT}/{name}.png"
    with open(path, "wb") as f:
        f.write(data)
    subprocess.run(["convert", path, "-resize", "50%", path], check=False)


def seed():
    path = sh("ls -d /data/user/0/com.android.providers.telephony/databases/mmssms.db /data/user_de/0/com.android.providers.telephony/databases/mmssms.db")
    print("store at", path)
    db = path.split("\n")[0].strip()
    # Lets the provider make its tables first.
    sh("content query --uri content://sms --projection _id")
    path = sh("ls /data/user/0/com.android.providers.telephony/databases/")
    print(path)
    if "mmssms.db" in path:
        db = "/data/user/0/com.android.providers.telephony/databases/mmssms.db"
    owner = sh(f"stat -c %U:%G {db}")
    label = sh(f"ls -Z {db}").split()[0]
    sh("stop")
    time.sleep(4)
    for ext in ("", "-wal", "-shm"):
        adb("pull", db + ext, f"/tmp/mmssms.db{ext}")
    out = subprocess.run([sys.executable, f"{HERE}/seed.py", "/tmp/mmssms.db"], capture_output=True, text=True)
    print(out.stdout[-6000:], out.stderr[-3000:])
    if out.returncode:
        raise SystemExit("seeding failed")
    sh(f"rm -f {db} {db}-wal {db}-shm {db}-journal")
    print(adb("push", "/tmp/mmssms.db", db))
    sh(f"chown {owner} {db}; chmod 660 {db}; chcon {label} {db}")
    sh("start")
    time.sleep(10)
    for _ in range(100):
        if sh("getprop sys.boot_completed") == "1" and "package:" in sh("pm path android"):
            break
        time.sleep(3)
    time.sleep(20)
    print("sms rows", sh("content query --uri content://sms --projection _id | wc -l"))


def contacts():
    # Every seventh person is saved.
    lines = []
    for n, i in enumerate(range(0, 300, 7)):
        number = f"+88017{10000000 + i * 7919}"
        lines.append(f"content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:")
        lines.append(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{n + 1} --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'Friend {n + 1}'")
        lines.append(f"content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:{n + 1} --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:{number} --bind data2:i:2")
    with open("/tmp/contacts.sh", "w") as f:
        f.write("\n".join(lines))
    adb("push", "/tmp/contacts.sh", "/data/local/tmp/contacts.sh")
    print(sh("sh /data/local/tmp/contacts.sh 2>&1 | tail -3", timeout=900))
    print("contacts", sh("content query --uri content://com.android.contacts/data/phones --projection data1 | wc -l"))


def pid(name=PKG):
    return sh(f"pidof {name}").split(" ")[0]


def cpu(p):
    """(main thread ms, all threads ms) since the process began."""
    if not p:
        return (0.0, 0.0)
    out = sh(f"cat /proc/{p}/task/{p}/schedstat; echo; cat /proc/{p}/task/*/schedstat")
    main, rest = out.split("\n\n", 1) if "\n\n" in out else (out.split("\n")[0], out)
    total = sum(int(l.split()[0]) for l in rest.split("\n") if l.strip())
    return (int(main.split()[0]) / 1e6, total / 1e6)


def frames():
    out = sh(f"dumpsys gfxinfo {PKG} framestats")
    rows = []
    for block in out.split("---PROFILEDATA---")[1::2]:
        lines = [l for l in block.strip().split("\n") if l]
        if not lines:
            continue
        head = lines[0].split(",")
        for l in lines[1:]:
            v = l.split(",")
            if len(v) >= len(head) - 1 and v[0] == "0":
                rows.append(dict(zip(head, v)))
    ui = []
    for r in rows:
        try:
            ui.append((int(r["SyncQueued"]) - int(r["HandleInputStart"])) / 1e6)
        except (KeyError, ValueError):
            pass
    return ui


class Action:
    """CPU and UI-thread frame times of one thing done [n] times."""

    def __init__(self, apk, name, n=1, settle=1.5):
        self.apk, self.name, self.n, self.settle = apk, name, n, settle

    def __enter__(self):
        time.sleep(self.settle)
        front(self.name + ", before")
        self.p, self.phone = pid(), pid("com.android.phone")
        sh(f"dumpsys gfxinfo {PKG} reset > /dev/null")
        self.a, self.pa = cpu(self.p), cpu(self.phone)
        return self

    def __exit__(self, *exc):
        if exc[0]:
            return
        time.sleep(self.settle)
        front(self.name)
        b, pb = cpu(pid()), cpu(self.phone)
        ui = sorted(frames())
        row = dict(
            main=round((b[0] - self.a[0]) / self.n, 1),
            app=round((b[1] - self.a[1]) / self.n, 1),
            provider=round((pb[1] - self.pa[1]) / self.n, 1),
            frames=len(ui),
            ui50=round(st.median(ui), 1) if ui else None,
            ui90=round(ui[int(len(ui) * 0.9)], 1) if ui else None,
            ui99=round(ui[min(len(ui) - 1, int(len(ui) * 0.99))], 1) if ui else None,
            over16=sum(1 for x in ui if x > 16.6),
        )
        results.setdefault(self.name, {}).setdefault(self.apk, []).append(row)
        print(f"  {self.apk} {self.name}: {row}", flush=True)


def crashed(where):
    """Whatever the crash buffer holds of Bubble's since the last look. It counts against the run."""
    out = sh("logcat -b crash -d")
    sh("logcat -b crash -c")
    if PKG in out:
        print(f"  !! CRASH at {where}\n{out[:5000]}", flush=True)
        wrong.append(f"crash at {where}")
        raise Lost(f"crash at {where}")


def front(where):
    """Bubble is what is on the screen, and hasn't crashed."""
    crashed(where)
    top = sh("dumpsys activity activities | grep -E 'topResumedActivity|mResumedActivity' | head -1")
    if PKG not in top:
        raise Lost(f"{where}: {top or 'nothing'} is in front")


def tree():
    for _ in range(5):
        said = sh("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml 2>&1")
        x = sh("cat /sdcard/ui.xml 2>/dev/null")
        if "<node" in x:
            return x
        print("  uiautomator:", said[-200:], flush=True)
        time.sleep(2)
    return ""


def find(text, exact=True):
    for m in re.finditer(r'<node [^>]*?>', tree()):
        s = m.group(0)
        t = re.search(r' text="([^"]*)"', s).group(1)
        d = re.search(r'content-desc="([^"]*)"', s).group(1)
        # The Rust screens say a row's words together, as TalkBack reads them: "Friend 1, 8:47, ...".
        if (t == text or d == text or t.startswith(text + ",")) if exact else (text in t or text in d):
            b = list(map(int, re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', s).groups()))
            if b[2] > b[0] and b[3] > b[1] and b[0] >= 0:
                return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
    return None


def tap(p):
    if p:
        sh(f"input tap {p[0]} {p[1]}")
    else:
        raise Lost("nothing to tap")


def drawn():
    """The system's own line for when the app said its first screen was on the display, in ms after the launch."""
    out = sh(f"logcat -d -s ActivityTaskManager:I | grep 'Fully drawn {PKG}' | tail -1")
    m = re.search(r"\+(?:(\d+)s)?(\d+)ms", out)
    return (int(m.group(1) or 0) * 1000 + int(m.group(2))) if m else None


def start_once(kind, apk=""):
    """cold: the app was stopped. killed: Android cleared it from memory behind another app. warm: it is still there."""
    if kind == "cold":
        sh(f"am force-stop {PKG}")
        time.sleep(1.5)
    else:
        sh("input keyevent HOME")
        time.sleep(8)
        if kind == "killed":
            sh(f"am kill {PKG}")
            time.sleep(1.5)
    sh("logcat -c")
    sh(f"dumpsys gfxinfo {PKG} reset > /dev/null")
    phone = pid("com.android.phone")
    acore = pid("android.process.acore")
    pa, ca = cpu(phone), cpu(acore)
    before = cpu(pid()) if kind == "warm" else (0.0, 0.0)
    out = sh(f"am start -W -n {ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
    m = re.search(r"TotalTime: (\d+)", out)
    time.sleep(6)
    front(f"{apk} open {kind}")
    main, app = cpu(pid())
    pb, cb = cpu(phone), cpu(acore)
    ui = frames()
    marks = sh("logcat -d -v brief -s bubbleperf | grep bubbleperf | cut -d: -f2-")
    with open(f"{OUT}/marks.txt", "a") as f:
        f.write(f"== {apk} {kind}\n{marks}\n")
    return dict(first_frame=int(m.group(1)) if m else None, chats_shown=drawn(), main6s=round(main - before[0], 1), app6s=round(app - before[1], 1),
                messages_provider=round(pb[1] - pa[1], 1), contacts_provider=round(cb[1] - ca[1], 1),
                frames=len(ui), longest=round(max(ui), 1) if ui else None, over50=sum(1 for x in ui if x > 50))


def film(apk, r):
    """A film of one start from nothing, cut into a strip of pictures."""
    sh(f"am force-stop {PKG}")
    sh("input keyevent HOME")
    time.sleep(2)
    rec = subprocess.Popen(["adb", "shell", "screenrecord --size 540x1200 --bit-rate 8000000 --time-limit 6 /sdcard/start.mp4"])
    time.sleep(1.2)
    sh(f"am start -n {ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
    rec.wait(timeout=30)
    time.sleep(1)
    adb("pull", "/sdcard/start.mp4", f"/tmp/{apk}{r}.mp4")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-ss", "0.8", "-i", f"/tmp/{apk}{r}.mp4", "-vf", "fps=8,scale=216:-1,tile=8x4", "-frames:v", "1",
                    f"{OUT}/{apk}-{r}-start-film.png"], check=False)


def install(apk, mode):
    print(adb("install", "-r", "-d", f"{APKS}/{apk}.apk", timeout=300))
    sh(f"cmd role add-role-holder android.app.role.SMS {PKG}")
    for p in ("READ_CONTACTS", "POST_NOTIFICATIONS", "READ_PHONE_STATE"):
        sh(f"pm grant {PKG} android.permission.{p}")
    print("compile", mode, sh(f"cmd package compile -m {mode} -f {PKG}", timeout=300))
    print("role", sh("cmd role get-role-holders android.app.role.SMS"), sh(f"dumpsys package {PKG} | grep versionName"))


def go_home():
    sh(f"am force-stop {PKG}")
    sh(f"am start -W -n {ACT}")
    time.sleep(6)


def once(apk, name, go):
    """Does a group of steps, again from the start if it got lost. What was lost isn't counted."""
    for attempt in range(3):
        kept = {k: {a: list(v) for a, v in per.items()} for k, per in results.items()}
        try:
            go()
            return
        except Lost as e:
            results.clear()
            results.update(kept)
            print(f"  !! {apk} {name}, try {attempt + 1}: {e}", flush=True)
            shot(f"{apk}-{name}-lost-{attempt}")
            sh("input keyevent HOME")
            time.sleep(3)
    wrong.append(f"{apk}: {name} never worked")


def openings(apk, round_no):
    def starts(name, kind, n):
        for x in [start_once(kind, apk) for _ in range(n)]:
            results.setdefault(name, {}).setdefault(apk, []).append(x)
            print("  ", name, x, flush=True)

    for kind, n in (("cold", 8), ("killed", 4), ("warm", 5)):
        once(apk, kind, lambda: starts(f"open: {kind}", kind, n))
    film(apk, round_no)
    # As after an update from a file: nothing compiled ahead yet.
    print("  not compiled:", sh(f"cmd package compile --reset {PKG}"), sh(f"cmd package compile -m verify -f {PKG}"))
    once(apk, "just-installed", lambda: starts("open: cold, just installed", "cold", 6))
    sh(f"cmd package compile -m speed-profile -f {PKG}")


def use(apk, round_no, w, h):
    mid, top = w // 2, int(h * 0.62)

    def people():
        go_home()
        sh(f"input swipe {int(w * .85)} {top} {int(w * .15)} {top} 180")
        time.sleep(1.5)

    def lists():
        go_home()
        shot(f"{apk}-{round_no}-foryou")
        with Action(apk, "change tab (swipe)", 10):
            for x in [1] * 5 + [-1] * 5:
                a, b = (int(w * 0.85), int(w * 0.15)) if x > 0 else (int(w * 0.15), int(w * 0.85))
                sh(f"input swipe {a} {top} {b} {top} 180")
                time.sleep(0.7)
        people()
        shot(f"{apk}-{round_no}-people")
        with Action(apk, "scroll a tab (fling)", 8):
            for x in [1] * 4 + [-1] * 4:
                a, b = (int(h * 0.75), int(h * 0.3)) if x > 0 else (int(h * 0.3), int(h * 0.75))
                sh(f"input swipe {mid} {a} {mid} {b} 120")
                time.sleep(0.8)

    def chat():
        people()
        row = find("Friend 1")
        with Action(apk, "open the 2,500-text chat and go back", 4):
            for i in range(4):
                tap(row)
                time.sleep(1.6)
                if i == 3:
                    shot(f"{apk}-{round_no}-chat")
                sh("input keyevent BACK")
                time.sleep(1.4)
        tap(row)
        time.sleep(2)
        if not find("Attach"):
            raise Lost("the chat isn't open")
        with Action(apk, "scroll up a long chat (fling)", 12):
            for _ in range(12):
                sh(f"input swipe {mid} {int(h * .3)} {mid} {int(h * .75)} 100")
                time.sleep(0.6)
        shot(f"{apk}-{round_no}-chat-older")

    def typing():
        people()
        tap(find("Friend 1"))
        time.sleep(2)
        plus = find("Attach")
        if not plus:
            raise Lost("the chat isn't open")
        tap((mid, plus[1]))
        time.sleep(2)
        with Action(apk, "the cursor blinks in a chat for 20 s", 1):
            time.sleep(20)
        with Action(apk, "type a letter in a chat", 40):
            for _ in range(8):
                sh("input text hello")
        shot(f"{apk}-{round_no}-typing")
        if not find("hellohello", exact=False):
            raise Lost("nothing was typed")
        for _ in range(40):
            sh("input keyevent DEL")

    def around():
        go_home()
        filt = find("Filter") or find("Filter messages", exact=False)
        with Action(apk, "open the filter menu and close it", 5):
            for _ in range(5):
                tap(filt)
                time.sleep(0.7)
                sh("input keyevent BACK")
                time.sleep(0.7)
        with Action(apk, "a text arrives, inbox open", 6, settle=3):
            for i in range(6):
                adb("emu", "sms", "send", f"0171000000{i}", f"Are you coming to the office tomorrow {round_no}{i}?")
                time.sleep(3)
        shot(f"{apk}-{round_no}-after-texts")
        with Action(apk, "nothing happens for 20 s, inbox open", 1):
            time.sleep(20)

    def search():
        go_home()
        tap(find("Search messages", exact=False))
        time.sleep(2)
        with Action(apk, "search a word (8 letters)", 1):
            for c in "tomorrow":
                sh(f"input text {c}")
                time.sleep(0.25)
            time.sleep(2)
        shot(f"{apk}-{round_no}-search")
        if not find("tomorrow"):
            raise Lost("nothing was typed in Search")

    def memory():
        # Each in the same state: opened from nothing, then a chat and back.
        people()
        tap(find("Friend 1"))
        time.sleep(3)
        sh("input keyevent BACK")
        time.sleep(4)
        front("memory")
        out = sh(f"dumpsys meminfo {PKG}")
        open(f"{OUT}/{apk}-{round_no}-memory.txt", "w").write(out)
        total = int(re.search(r"TOTAL PSS:\s+(\d+)", out).group(1))
        results.setdefault("memory after a chat, PSS in kB", {}).setdefault(apk, []).append(dict(pss=total))
        print("  memory", total, flush=True)

    for go in (lists, chat, typing, around, search, memory):
        once(apk, go.__name__, go)


def run(apk, round_no, w, h):
    print(f"== {apk} round {round_no}", flush=True)
    install(apk, "speed-profile")
    sh("logcat -b crash -c")
    sh(f"am start -W -n {ACT}")
    # The first run files every text once; later ones don't.
    last = None
    for _ in range(60):
        time.sleep(3)
        now = cpu(pid())[1]
        if last is not None and now - last < 60:
            break
        last = now
    if PART in ("all", "open"):
        openings(apk, round_no)
    if PART in ("all", "use"):
        use(apk, round_no, w, h)
    json.dump(results, open(f"{OUT}/results.json", "w"), indent=1)


def summary(names):
    lines = ["| Action | " + " | ".join(names) + " |", "|---|" + "---|" * len(names)]
    for action, per in results.items():
        cells = []
        for a in names:
            rows = per.get(a, [])
            if not rows:
                cells.append("")
                continue
            keys = [k for k in rows[0]]
            cells.append(", ".join(f"{k} {round(st.median([r[k] for r in rows if r[k] is not None]), 1) if any(r[k] is not None for r in rows) else '-'}" for k in keys))
        lines.append(f"| {action} | " + " | ".join(cells) + " |")
    text = "\n".join(lines)
    print(text)
    open(f"{OUT}/summary.md", "w").write(text + "\n")


def main():
    root()
    for k in ("window_animation_scale", "transition_animation_scale"):
        sh(f"settings put global {k} 1")
    sh("settings put system screen_off_timeout 1800000")
    sh("svc power stayon true; wm dismiss-keyguard")
    seed()
    root()
    sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    contacts()
    w, h = map(int, re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
    print("screen", w, h, sh("wm density"))
    names = [n[:-4] for n in sorted(os.listdir(APKS)) if n.endswith(".apk")]
    for r in range(2):
        for apk in names:
            try:
                run(apk, r, w, h)
            except Exception as e:
                print("!! failed", apk, r, repr(e), flush=True)
                shot(f"{apk}-{r}-failed")
                print(sh("logcat -d -t 80 '*:E'"))
    summary(names)
    print("went wrong:", wrong or "nothing")
    open(f"{OUT}/wrong.txt", "w").write("\n".join(wrong) + "\n")
    if wrong:
        sys.exit(1)


if __name__ == "__main__":
    main()
