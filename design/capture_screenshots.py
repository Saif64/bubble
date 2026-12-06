"""Render selected phones from design/screens.html to transparent PNGs in design/screenshots/.

Usage: python3 design/capture_screenshots.py      (needs Google Chrome; set CHROME=/path/to/chrome elsewhere)

Each shot is picked by its exact <h3> title in the gallery, so reordering screens doesn't break it.
"""
import json
import os
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
GALLERY = HERE / "screens.html"
OUT = HERE / "screenshots"
CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
PHONE_W, PHONE_H = 316, 656  # 300x640 screen + 8px frame on each side
SHOTS = {
    "inbox": "Inbox",
    "chat": "Chat",
    "long-press": "2 · Long-press a message",
    "codes": "7 · Codes",
    "money": "8 · Money",
    "notifications": "13 · Notifications",
    "settings": "Settings",
    "appearance": "Appearance",
}

ISOLATE = """<script>
const m = [...document.querySelectorAll('.mockup')].find(x => x.querySelector('h3')?.textContent.trim() === TITLE);
if (!m) throw new Error('no screen titled ' + TITLE);
const phone = m.querySelector('.ph').cloneNode(true);
phone.style.margin = '0';
for (const el of [...document.body.children]) if (!['STYLE', 'svg'].includes(el.tagName)) el.remove();
document.body.style.cssText = 'margin:0;padding:0;background:transparent';
document.body.appendChild(phone);
</script>"""

OUT.mkdir(exist_ok=True)
html = GALLERY.read_text()
with tempfile.TemporaryDirectory() as tmp:
    for name, title in SHOTS.items():
        page = Path(tmp) / f"{name}.html"
        # <base> makes url(fonts/…) resolve to design/fonts/ although the page is rendered from a temp copy.
        page.write_text(
            html.replace("<head>", f'<head><base href="{HERE.as_uri()}/">', 1)
            .replace("</body>", ISOLATE.replace("TITLE", json.dumps(title)) + "</body>")
        )
        target = OUT / f"{name}.png"
        subprocess.run(
            [CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--force-device-scale-factor=2",
             f"--window-size={PHONE_W},{PHONE_H}", "--default-background-color=00000000",
             f"--screenshot={target}", page.as_uri()],
            check=True, capture_output=True,
        )
        print(f"wrote {target.relative_to(HERE.parent)}")
