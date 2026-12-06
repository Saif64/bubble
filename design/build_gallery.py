"""Build design/screens.html, the approved Bubble screens, from screens.src.html and the Lucide sprite.

Usage: python3 design/build_gallery.py

In screens.src.html, write an icon as {{name size}}, e.g. {{search 18}}. `name` must be a symbol
"lu-<name>" in icons/lucide.svg. To add an icon, paste the Lucide SVG's inner elements into a new
<symbol id="lu-<name>" viewBox="0 0 24 24"><g ...same stroke attributes as the others...>…</g></symbol>.
"""
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
SPRITE = HERE / "icons" / "lucide.svg"
SRC = HERE / "screens.src.html"
OUT = HERE / "screens.html"
TOKEN = re.compile(r"\{\{(\w+) (\d+)\}\}")

sprite = SPRITE.read_text()
available = set(re.findall(r'<symbol id="lu-([\w-]+)"', sprite))
src = SRC.read_text()
used = {name for name, _ in TOKEN.findall(src)}
missing = sorted(used - available)
if missing:
    raise SystemExit(f"icons missing from {SPRITE.name}: {missing}")

body = TOKEN.sub(lambda m: f'<svg class="ico" width="{m[2]}" height="{m[2]}"><use href="#lu-{m[1]}"/></svg>', src)
body = body.replace("<!--ICON-DEFS-->", sprite)
page = (
    '<!DOCTYPE html>\n<html lang="en"><head><meta charset="utf-8">'
    '<meta name="viewport" content="width=device-width, initial-scale=1"><title>Bubble · approved screens</title>'
    "<style>body{margin:0;padding:24px 32px;background:#1d1d1f;color:#f5f5f7;font-family:-apple-system,system-ui,sans-serif}"
    ".subtitle{color:#a1a1a6}.mockup{background:#2d2d2f;border-radius:12px}</style></head><body>\n"
    + body
    + "\n</body></html>\n"
)
OUT.write_text(page)
print(f"wrote {OUT.relative_to(HERE.parent)} · {len(used)} icons · {len(page) // 1024} KB")
