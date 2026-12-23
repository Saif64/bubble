"""Render the README's posters and mockups (v2.4) from design/readme/ to PNGs in docs/.

Usage: python3 design/readme/render.py    (needs Google Chrome; set CHROME=/path/to/chrome elsewhere)

The mockups in mockups/ are the approved v2.4 board's screens, 390 px wide. Fonts come from the app's own res/font, so
nothing is fetched. Each poster puts one mockup in a phone under a headline, at 1080 x 1350.
"""
import os
import re
import subprocess
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent.parent
FONTS = ROOT / "app/src/main/res/font"
MOCKUPS = HERE / "mockups"
OUT_MOCKUPS = ROOT / "docs/mockups"
OUT_POSTERS = ROOT / "docs/screenshots"
CHROME = os.environ.get("CHROME", "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")

FACES = [
    ("Inter", 400, "inter_regular.ttf"),
    ("Inter", 500, "inter_medium.ttf"),
    ("Inter", 600, "inter_semibold.ttf"),
    ("Inter", 700, "inter_bold.ttf"),
    ("Bricolage Grotesque", 500, "bricolage_semibold.ttf"),
    ("Bricolage Grotesque", 700, "bricolage_bold.ttf"),
    ("Bricolage Grotesque", 800, "bricolage_extrabold.ttf"),
]
FONT_CSS = "".join(
    f"@font-face{{font-family:'{family}';font-weight:{weight};src:url('{(FONTS / file).as_uri()}')}}"
    for family, weight, file in FACES
)

# (file, headline, two lines of copy, page colour, text colour, mockup)
POSTERS = [
    ("home", "The SMS app that can't go online.",
     ["It never asks Android for internet access, so it can't upload your texts.",
      "Pinned chats, the fresh code and everything unread, on one page."],
     "#d4f54a", "#111113", "tab-foryou-dark"),
    ("tabs", "Six tabs. Every text in its place.",
     ["People, Money, Deliveries, Unknown and Other, sorted on the phone as texts arrive.",
      "Swipe between them, like bubblePhone."],
     "#060912", "#ffffff", "tab-people-light"),
    ("money", "Banks, wallets and codes, together.",
     ["bKash, Nagad and bank texts, with this month's money in and out.",
      "Every code is one tap to copy."],
     "#1d3cff", "#ffffff", "tab-money-dark"),
    ("deliveries", "Every parcel, with the rider's code.",
     ["Each parcel shows its courier's latest texts, newest first.",
      "The code the rider asks for sits on top, ready to copy."],
     "#eef1f5", "#111113", "tab-deliveries-light"),
    ("move", "Wrong tab? Move the sender once.",
     ["Hold a chat and pick a tab.",
      "That sender's texts go there from now on, old ones too."],
     "#111113", "#ffffff", "move-sender-dark"),
]


def screen(name: str) -> tuple[str, int]:
    """A mockup's own markup (styles and its 390 px root), with local fonts and nothing fetched; and its height."""
    html = (MOCKUPS / f"{name}.html").read_text()
    height = int(re.search(r'"height":(\d+)', html).group(1))
    inner = html.split("<x-dc>", 1)[1].split("</x-dc>", 1)[0]
    inner = re.sub(r'<link href="https://fonts\.googleapis\.com[^>]*>', "", inner)
    inner = inner.replace("<helmet>", "").replace("</helmet>", "")
    return inner, height


def page(body: str, background: str = "transparent") -> str:
    return (
        "<!doctype html><html lang='en'><head><meta charset='utf-8'>"
        f"<style>{FONT_CSS}body{{margin:0;background:{background}}}</style></head><body>{body}</body></html>"
    )


def shoot(html: str, target: Path, width: int, height: int, scale: int, tmp: Path) -> None:
    source = tmp / (target.stem + ".html")
    source.write_text(html)
    target.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        [CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", f"--force-device-scale-factor={scale}",
         f"--window-size={width},{height}", "--default-background-color=00000000",
         "--virtual-time-budget=3000", f"--screenshot={target}", source.as_uri()],
        check=True, capture_output=True,
    )
    print(f"wrote {target.relative_to(ROOT)}")


def poster(headline: str, copy: list[str], bg: str, fg: str, mockup: str) -> str:
    inner, _ = screen(mockup)
    soft = "rgba(255,255,255,.78)" if fg == "#ffffff" else "rgba(17,17,19,.78)"
    lines = "".join(f"<p style='margin:0 0 24px'>{line}</p>" for line in copy)
    return (
        f"<div style=\"width:1080px;height:1350px;position:relative;overflow:hidden;background:{bg};color:{fg};"
        "font-family:Inter,Arial,sans-serif\">"
        "<div style=\"position:absolute;left:64px;top:56px;font:800 34px 'Bricolage Grotesque';letter-spacing:-.5px\">Bubble</div>"
        "<div style=\"position:absolute;left:62px;top:132px;width:940px;font:800 104px/0.98 'Bricolage Grotesque';"
        f"letter-spacing:-4px\">{headline}</div>"
        f"<div style=\"position:absolute;left:64px;top:600px;width:370px;font:400 30px/1.4 Inter;color:{soft}\">{lines}</div>"
        "<div style=\"position:absolute;left:64px;bottom:60px;font:600 28px Inter\">github.com/Saif64/bubble</div>"
        # The phone: a 12 px bezel round the screen, cut by the poster's bottom edge as in the v2 posters.
        "<div style=\"position:absolute;left:478px;top:560px;width:494px;height:900px;border-radius:66px;background:#000;"
        "padding:12px;box-sizing:border-box;box-shadow:0 30px 80px rgba(0,0,0,.28)\">"
        "<div style=\"width:470px;height:876px;border-radius:54px;overflow:hidden;position:relative\">"
        f"<div style=\"transform:scale(1.2051);transform-origin:0 0;width:390px\">{inner}</div>"
        "</div></div></div>"
    )


def main() -> None:
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        for file in sorted(MOCKUPS.glob("*.html")):
            inner, height = screen(file.stem)
            shoot(page(inner), OUT_MOCKUPS / f"{file.stem}.png", 390, height, 2, work)
        for name, headline, copy, bg, fg, mockup in POSTERS:
            shoot(page(poster(headline, copy, bg, fg, mockup), bg), OUT_POSTERS / f"{name}.png", 1080, 1350, 1, work)


if __name__ == "__main__":
    main()
