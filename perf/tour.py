"""Goes through every screen of both versions over the same texts, and puts the pictures side by side."""
import os
import re
import subprocess
import time

import look
import measure as m

OUT = m.OUT


def nodes():
    for x in re.finditer(r"<node [^>]*?>", m.tree()):
        s = x.group(0)
        t, d = re.search(r' text="([^"]*)"', s).group(1), re.search(r'content-desc="([^"]*)"', s).group(1)
        b = list(map(int, re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', s).groups()))
        if b[2] > b[0] and b[3] > b[1]:
            yield t, d, ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)


def find(*names):
    """Said or written exactly so, then starting so, then with it somewhere."""
    for _ in range(3):
        all_ = list(nodes())
        for name in names:
            for fits in (lambda s: s == name, lambda s: s.startswith(name), lambda s: name in s):
                for t, d, at in all_:
                    if fits(t) or fits(d):
                        return at
        time.sleep(1)
    return None


class Tour:
    def __init__(self, apk, w, h):
        self.apk, self.w, self.h = apk, w, h

    def keep(self, name):
        m.shot(f"{self.apk}-{name}")
        with open(f"{OUT}/{self.apk}-{name}.txt", "w") as f:
            f.write("\n".join(look.words(m.tree())) + "\n")
        look.crash(self.apk, name)

    def tap(self, *names, wait=1.5, hold=False):
        at = find(*names)
        if not at:
            raise LookupError(names)
        m.sh(f"input swipe {at[0]} {at[1]} {at[0]} {at[1]} 900" if hold else f"input tap {at[0]} {at[1]}")
        time.sleep(wait)

    def back(self, n=1):
        for _ in range(n):
            m.sh("input keyevent BACK")
            time.sleep(1.2)

    def left(self):
        low = int(self.h * 0.62)
        m.sh(f"input swipe {int(self.w * .85)} {low} {int(self.w * .15)} {low} 180")
        time.sleep(1.5)

    def up(self, by=0.45):
        m.sh(f"input swipe {self.w // 2} {int(self.h * .78)} {self.w // 2} {int(self.h * (.78 - by))} 250")
        time.sleep(1.2)

    def step(self, name, go):
        try:
            go()
        except Exception as e:
            print("  !!", self.apk, name, repr(e), flush=True)
            m.shot(f"{self.apk}-{name}-stuck")
            look.crash(self.apk, name)

    def all(self, night):
        n = "-night" if night else ""

        def people():
            look.start()
            self.left()
            self.keep("01-people" + n)

        def again():
            """Left for another app and come back to: Android has thrown the drawings away meanwhile."""
            m.sh("input keyevent HOME")
            time.sleep(8)
            m.sh(f"am start -W -n {m.ACT} -a android.intent.action.MAIN -c android.intent.category.LAUNCHER")
            time.sleep(3)
            self.keep("01b-again" + n)

        def chat():
            self.tap("Friend 1", wait=2.5)
            self.keep("02-chat" + n)

        def held():
            m.sh(f"input swipe {int(self.w * .3)} {int(self.h * .7)} {int(self.w * .3)} {int(self.h * .7)} 900")
            time.sleep(1.5)
            self.keep("03-held" + n)
            self.back()

        def attach():
            self.tap("Attach")
            self.keep("04-attach" + n)
            self.back()

        def typing():
            self.tap("Text message", "Message", "Kal dekha")
            m.sh("input text 'Kal%sdekha%shobe'")
            time.sleep(2)
            self.keep("05-typing" + n)
            self.back()

        def profile():
            at = (self.w // 2, int(self.h * .085))
            m.sh(f"input tap {at[0]} {at[1]}")
            time.sleep(2)
            self.keep("06-profile" + n)
            self.up()
            self.keep("07-profile-down" + n)

        def media():
            self.tap("Photos &amp; links")
            self.keep("08-media" + n)

        def search():
            look.start()
            self.tap("Search messages", wait=2)
            m.sh("input text 'taka'")
            time.sleep(3)
            self.keep("09-search" + n)

        def new():
            look.start()
            self.tap("New message", "New", wait=2)
            self.keep("10-new" + n)

        def bangla():
            m.sh(f"am force-stop {m.PKG}; am start -W -a android.intent.action.SENDTO -d 'smsto:01711000000' --es sms_body 'আগামীকাল সকাল ১০টায় দেখা হবে, ইনশাআল্লাহ 🙂' {m.PKG}")
            time.sleep(4)
            self.keep("11-bangla" + n)

        def filters():
            for i, (name, page) in enumerate((("Codes", "codes"), ("Banking", "money"), ("Scheduled", "scheduled"), ("Hidden", "hidden"))):
                look.start()
                self.tap("Filter")
                self.tap(name, wait=2)
                self.keep(f"{12 + i}-{page}" + n)
                if page == "money":
                    self.up()

        def money():
            look.start()
            self.left()
            self.left()
            self.up(.5)
            self.up(.5)
            self.up(.5)
            for i, (name, page) in enumerate((("Fees this year", "fees"), ("Paid services", "paid"), ("Save as a file", "file"))):
                self.tap(name, wait=2)
                self.keep(f"{16 + i}-{page}" + n)
                self.back()

        def settings():
            look.start()
            self.tap("Settings", wait=2)
            self.keep("20-settings" + n)
            pages = ("Appearance", "Notifications", "Swipe actions", "Reactions", "Send from", "Smart inbox")
            for i, name in enumerate(pages):
                self.tap(name, wait=1.5)
                self.keep(f"{21 + i}-{name.split()[0].lower()}" + n)
                self.back()
            self.tap("Appearance")
            self.tap("Chat wallpaper")
            self.keep("27-wallpaper" + n)
            self.back()
            self.tap("App icon")
            self.keep("28-icon" + n)
            self.back(3)

        for go in (people, again, chat, held, attach, typing, profile, media, search, new, bangla, filters, money, settings):
            self.step(go.__name__ + n, go)


def main():
    m.root()
    m.sh("settings put system screen_off_timeout 1800000; svc power stayon true; wm dismiss-keyguard")
    m.seed()
    m.root()
    m.sh("svc power stayon true; wm dismiss-keyguard; input keyevent WAKEUP; input keyevent MENU")
    m.contacts()
    w, h = map(int, re.search(r"(\d+)x(\d+)", m.sh("wm size")).groups())
    for apk in ("a", "b"):
        m.install(apk, "speed-profile")
        m.sh("logcat -b crash -c")
        m.sh(f"am start -W -n {m.ACT}")
        time.sleep(40)
        look.crash(apk, "first start")
        t = Tour(apk, w, h)
        t.all(False)
        m.sh("cmd uimode night yes")
        time.sleep(3)
        t.all(True)
        m.sh("cmd uimode night no")
        time.sleep(2)
    for name in sorted(n[2:] for n in os.listdir(OUT) if n.startswith("a-") and n.endswith(".png")):
        if os.path.exists(f"{OUT}/b-{name}"):
            subprocess.run(["convert", f"{OUT}/a-{name}", f"{OUT}/b-{name}", "+append", "-quality", "82", f"{OUT}/{name[:-4]}.webp"], check=False)
            os.remove(f"{OUT}/a-{name}")
            os.remove(f"{OUT}/b-{name}")


if __name__ == "__main__":
    main()
