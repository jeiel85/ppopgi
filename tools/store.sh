#!/bin/bash
# Makes the pictures of the store page in store/: tools/store.sh   (after ./gradlew :desktop:path)
# The screens are taken from the game itself, played by its own hand at 1080x1920, each under a line of words; the wide picture and the icon are the drawn ones.
cd "$(dirname "$0")/../assets" || exit 1
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"; cp="$(cat ../desktop/build/classpath.txt)"; raw=../build/store; rm -rf ../build/store; mkdir -p $raw/pages; export SIZE=1080x1920
mkdir -p $raw/play; "$java" -Xmx900m -cp "$cp" com.jeiel85.ppopgi.DesktopKt film $raw/play 7 2 8 0.25 || exit 1
mkdir -p $raw/late; "$java" -Xmx900m -cp "$cp" com.jeiel85.ppopgi.DesktopKt film $raw/late 9 2 20 0.25 4 || exit 1
"$java" -Xmx900m -cp "$cp" com.jeiel85.ppopgi.DesktopKt pages $raw/pages || exit 1
python - <<'PY'
from pathlib import Path
import glob
from PIL import Image, ImageDraw, ImageFilter, ImageFont
raw = Path("../build/store"); to = Path("../store"); font = "fonts/title.ttf"; wide = Image.open("../art/new/wide.png").convert("RGB")
behind = wide.crop((20, 200, 380, 640)); behind = behind.resize((1080, round(behind.height * 1080 / behind.width)), Image.LANCZOS).filter(ImageFilter.GaussianBlur(2)); behind = behind.resize((1080, 1920), Image.LANCZOS)
def page(shot, s):
    """The words on calm drawn ground, and below them the screen as a print, its lower edge running off the page."""
    im = behind.copy(); f = ImageFont.truetype(font, 92); box = f.getbbox(s); assert f.getlength(s) < 980, s; ImageDraw.Draw(im).text(((1080 - f.getlength(s)) / 2, 150 - (box[1] + box[3]) / 2), s, (239, 226, 198), f)
    w, h = 940, 1671; m = Image.new("L", (w, h), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, h - 1), 46, fill=255)
    shade = Image.new("L", im.size, 0); shade.paste(m.point(lambda v: v * 90 // 255), (82, 302)); im.paste((20, 16, 14), (0, 0), shade.filter(ImageFilter.GaussianBlur(14))); im.paste(shot.resize((w, h), Image.LANCZOS), (70, 285), m); return im
shots = [("play", 5, "겨누고, 내리고, 잡아요"), ("late", 12, "무거우면 가다가 놓쳐요"), ("late", 66, "겹쳐 뽑을수록 크게"), ("pages", "shop", "부품을 달아 배로 불리고"), ("pages", "book", "인형 열여섯을 모아요")]
(to / "screenshots/ko").mkdir(parents=True, exist_ok=True)
for n, (film, k, s) in enumerate(shots, 1):
    p = glob.glob(str(raw / f"pages/*-{k}.png"))[0] if film == "pages" else str(raw / f"{film}/{k:03d}.png"); im = Image.open(p).convert("RGB"); assert im.size == (1080, 1920); page(im, s).save(to / f"screenshots/ko/{n}.png", optimize=True)
h = round(wide.height * 1024 / wide.width); wide = wide.resize((1024, h), Image.LANCZOS).crop((0, 110, 1024, 110 + 500)); logo = Image.open("gfx/logo.png").convert("RGBA"); logo.thumbnail((370, 260)); wide.paste(logo, (30, 120), logo); wide.save(to / "feature-ko.png", optimize=True)
icon = Image.open("../art/new/icon.png").convert("RGB"); icon.resize((512, 512), Image.LANCZOS).save(to / "icon-512.png", optimize=True)
# The launcher shows the middle two thirds of its icon: the picture is made a little smaller on a ground of its own colour.
ground = icon.getpixel((20, 460)); im = Image.new("RGB", (432, 432), ground); k = round(432 * 0.82); im.paste(icon.resize((k, k), Image.LANCZOS), ((432 - k) // 2,) * 2); res = Path("../app/src/main/res"); im.save(res / "drawable-nodpi/ic_art.webp", quality=92); (res / "values/colors.xml").write_text('<resources><color name="icon_bg">#%02X%02X%02X</color></resources>\n' % ground, encoding="utf-8", newline="\n")
s = Image.new("RGB", (5 * 364 + 4, 644 + 250), (30, 30, 30))
for n in range(1, 6): s.paste(Image.open(to / f"screenshots/ko/{n}.png").resize((360, 640), Image.LANCZOS), (4 + (n - 1) * 364, 0))
s.paste(wide.resize((512, 250)), (4, 644)); s.paste(Image.open(to / "icon-512.png").resize((240, 240)), (560, 648)); s.save(raw / "sheet.jpg", quality=88)
PY
