"""Turns the drawn pictures in art/new/ into the game's pictures in assets/gfx/.

python tools/art.py [--sheet preview.jpg] [--stand-in]
Things are drawn on flat magenta: that is taken away, with its tint in the soft edges. A sheet holds six things in 3 columns and 2 rows; each is cut to itself.
--stand-in: plain shapes take the place of drawings that do not exist yet, to try the game out (never for a release: bundleRelease stops at the mark it leaves, assets/gfx/stand-in.txt).
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy.ndimage import binary_dilation, label
ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art/new"; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); made = []; missing = []

def clear(name):
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32); ground = np.median(rgb[:6].reshape(-1, 3), axis=0)
    # How magenta a place is: red and blue both well over green.
    pink = np.clip((np.minimum(rgb[..., 0], rgb[..., 2]) - rgb[..., 1]) / max(1.0, min(ground[0], ground[2]) - ground[1]), 0, 1); a = 1 - np.clip((pink - .3) / .5, 0, 1)
    out = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .08), 0, 255)
    edge = binary_dilation(a < .98, iterations=2); spill = np.maximum(0, np.minimum(out[..., 0], out[..., 2]) - out[..., 1]) * edge; out[..., 0] -= spill * .8; out[..., 2] -= spill
    a[a < .05] = 0; return np.dstack([out, a * 255]).astype(np.uint8)
def save(im, name): im.save(OUT / f"{name}.png", optimize=True); made.append((name, im.size, (OUT / f"{name}.png").stat().st_size // 1024))
def cells(sheet):
    px = clear(sheet); h, w = px.shape[:2]; solid = px[..., 3] > 40; marks, n = label(solid); sizes = np.bincount(marks.ravel()); ys, xs = np.indices(solid.shape); cut = []
    middle = {k: (xs[marks == k].mean(), ys[marks == k].mean()) for k in range(1, n + 1) if sizes[k] > 60}
    for k in range(6):
        mine = [m for m, (x, y) in middle.items() if int(x * 3 / w) == k % 3 and int(y * 2 / h) == k // 3]; keep = np.isin(marks, mine); q = px.copy(); q[~keep] = 0; yy, xx = np.where(keep)
        cut.append(Image.fromarray(q, "RGBA").crop((int(xx.min()) - 1, int(yy.min()) - 1, int(xx.max()) + 2, int(yy.max()) + 2)))
    return cut
def six(sheet, names, longest, same=False):
    """The six things of a sheet: all made smaller by one measure (`same`: poses of one figure), or each to its longest side."""
    cut = cells(sheet); one = longest / max(c.height if same else max(c.size) for c in cut)
    for c, name in zip(cut, names): f = one if same else longest / max(c.size); save(c.resize((max(1, round(c.width * f)), max(1, round(c.height * f))), Image.LANCZOS), name)

INK = [(200, 64, 47), (240, 169, 58), (63, 140, 134), (81, 104, 140), (111, 127, 63), (239, 226, 198)]
def plain(name, w, h, k, word="", face=False):
    """A stand-in: a rounded shape with a word or a face on it."""
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); d = ImageDraw.Draw(im); d.rounded_rectangle((3, 3, w - 4, h - 4), min(w, h) * (.44 if face else .2), fill=INK[k % 6]); dark = (58, 36, 48)
    if face: d.ellipse((w * .28, h * .34, w * .42, h * .48), fill=dark); d.ellipse((w * .58, h * .30, w * .76, h * .48), fill=dark); d.arc((w * .36, h * .56, w * .64, h * .76), 200, 340, fill=dark, width=max(3, w // 40))
    elif word: d.text((w / 2, h / 2), word, (251, 243, 223) if k % 6 != 5 else dark, ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), max(14, w // 4)), anchor="mm")
    save(im, name)
def have(n): e = (ART / f"{n}.png").exists(); (None if e else missing.append(n)); return e
def golden(name, to):
    """The same toy in gold thread: its light and dark kept, its colours not."""
    im = np.asarray(Image.open(OUT / f"{name}.png").convert("RGBA")).astype(np.float32); g = (im[..., :3] @ np.array([.3, .59, .11])) / 255; g = np.clip((g - .5) * 1.25 + .56, 0, 1); a = np.array([70, 36, 14]); b = np.array([226, 150, 34]); c = np.array([255, 240, 176])
    px = np.where(g[..., None] < .55, a + (b - a) * (g[..., None] / .55), b + (c - b) * ((g[..., None] - .55) / .45)); Image.fromarray(np.dstack([px * .86 + im[..., :3] * .14, im[..., 3]]).clip(0, 255).astype(np.uint8), "RGBA").save(OUT / f"{to}.png", optimize=True); made.append((to, im.shape[:2], 0))

TOY = [f"toy{k}" for k in range(16)]; PART = [f"part{k}" for k in range(20)] + [f"gear{k}" for k in range(5)] + [f"trick{k}" for k in range(1, 6)]
SHEETS = [("toys1", TOY[:6], 300, False), ("toys2", TOY[6:12], 320, False), ("toys3", TOY[12:] + ["ticket", "token"], 420, False), ("claw", ["hub", "arm", "finger", "trolley", "push", "lamp"], 340, False), ("owner", [f"owner{k}" for k in range(6)], 640, True)] + [(f"parts{n + 1}", PART[n * 6:n * 6 + 6], 260, False) for n in range(5)]
for sheet, names, size, same in SHEETS:
    if have(sheet): six(sheet, names, size, same)
if have("key-a"): save(Image.open(ART / "key-a.png").convert("RGB"), "title")
for n in ("back", "room"):
    if have(n): save(Image.open(ART / f"{n}.png").convert("RGB").resize((768, 1152), Image.LANCZOS), n)
if have("front"): save(Image.open(ART / "front.png").convert("RGB"), "front")
if have("marquee"): c = Image.fromarray(clear("marquee"), "RGBA"); save(c.crop(c.getbbox()), "marquee")
mark = OUT / "stand-in.txt"; mark.unlink(missing_ok=True)
if missing: print("not drawn yet:", ", ".join(missing))
if missing and "--stand-in" in sys.argv:
    def flat(name, w, h, a, b): g = np.linspace(0, 1, h)[:, None, None]; Image.fromarray(np.broadcast_to(np.array(a) * (1 - g) + np.array(b) * g, (h, w, 3)).astype(np.uint8), "RGB").save(OUT / f"{name}.png")
    if "key-a" in missing: flat("title", 1024, 1536, (58, 36, 48), (90, 52, 44))
    if "back" in missing: flat("back", 768, 1152, (72, 140, 134), (40, 78, 80))
    if "room" in missing: flat("room", 768, 1152, (52, 34, 46), (34, 23, 31))
    if "front" in missing:
        flat("front", 1536, 1024, (178, 58, 42), (110, 36, 28)); im = Image.open(OUT / "front.png"); d = ImageDraw.Draw(im); d.rectangle((0, 0, 1535, 26), fill=(240, 169, 58)); d.rounded_rectangle((70, 110, 400, 620), 30, fill=(185, 138, 62)); d.rounded_rectangle((96, 136, 374, 594), 20, fill=(34, 23, 31)); im.save(OUT / "front.png")
    if "marquee" in missing:
        im = Image.new("RGBA", (1536, 440), (0, 0, 0, 0)); d = ImageDraw.Draw(im); d.rounded_rectangle((0, 20, 1535, 439), 60, fill=(200, 64, 47)); d.rounded_rectangle((40, 60, 1495, 400), 40, fill=(240, 169, 58)); d.rounded_rectangle((60, 80, 1475, 380), 30, fill=(58, 36, 48)); im.save(OUT / "marquee.png")
    for sheet, names, size, same in SHEETS:
        if sheet in missing:
            for k, n in enumerate(names): plain(n, *{"arm": (60, 340), "finger": (110, 340), "trolley": (340, 200), "ticket": (420, 260), "hub": (340, 260)}.get(n, (int(size * .8), size) if same else (size, int(size * .92))), k + len(sheet), "" if sheet == "claw" else n[-2:].strip("rt"), sheet.startswith("toys") and k < (4 if sheet == "toys3" else 6) or same)
    mark.write_text("Some pictures are stand-ins: " + ", ".join(missing) + "\n")
for t in TOY:
    if (OUT / f"{t}.png").exists(): golden(t, t.replace("toy", "gold"))
print("\n".join(f"{n} {s} {k} KB" for n, s, k in made if "--stand-in" not in sys.argv))
if "--sheet" in sys.argv:
    W = 1600; board = Image.new("RGB", (W, 2400), (120, 120, 110)); x = y = row = 0
    for n in dict.fromkeys(m[0] for m in made):
        im = Image.open(OUT / f"{n}.png").convert("RGBA"); im.thumbnail((190, 190))
        if x + im.width > W: x = 0; y += row; row = 0
        board.paste(im, (x, y), im); x += im.width + 8; row = max(row, im.height + 8)
    board.crop((0, 0, W, y + row)).save(sys.argv[sys.argv.index("--sheet") + 1], quality=88)
