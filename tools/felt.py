"""Makes the felt that buttons and panels are cut from (assets/gfx/bar.png, slab.png: nearly white, coloured in the game), and the name of the game sewn from felt letters (logo.png)."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
from scipy.ndimage import distance_transform_edt, gaussian_filter
ROOT = Path(__file__).resolve().parent.parent; OUT = ROOT / "assets/gfx"; OUT.mkdir(parents=True, exist_ok=True); rng = np.random.default_rng(4)
def grain(h, w, s): a = gaussian_filter(rng.standard_normal((h, w)), s, mode="wrap"); return (a - a.mean()) / a.std()
def wool(h, w):
    """Felted fibres: short hairs in every direction, denser here and there."""
    n = int(h * w / 90); im = Image.new("L", (w, h), 128); d = ImageDraw.Draw(im)
    for _ in range(n): x, y = rng.random() * w, rng.random() * h; a = rng.random() * 6.3; l = 3 + rng.random() * 9; c = int(128 + rng.standard_normal() * 46); d.line((x, y, x + np.cos(a) * l, y + np.sin(a) * l), fill=max(0, min(255, c)))
    return (np.asarray(im.filter(ImageFilter.GaussianBlur(.6))).astype(float) - 128) / 60 * .5 + grain(h, w, 9) * .35
def stitches(edge, inset, long, gap, wide):
    """Which places lie on a line of stitches that runs along an edge, so far inside it. (`edge`: how far from the edge every place is.)"""
    h, w = edge.shape; ys, xs = np.indices(edge.shape); cy, cx = h / 2, w / 2; top = np.minimum(ys, h - ys) * 1.0; side = np.minimum(xs, w - xs) * 1.0; along = np.where(top < side, xs, ys); return (np.abs(edge - inset) < wide) & (along % (long + gap) < long)
def tone(px, a, name): Image.fromarray((np.dstack([px, px, px, a]) * 255).clip(0, 255).astype(np.uint8), "RGBA").save(OUT / f"{name}.png", optimize=True)

def patch(name, w, h, round_, inset):
    S = 3; m = Image.new("L", (w * S, h * S), 0); ImageDraw.Draw(m).rounded_rectangle((4 * S, 4 * S, (w - 4) * S, (h - 4) * S), round_ * S, fill=255); a = np.asarray(m.resize((w, h), Image.LANCZOS)).astype(float) / 255
    # The rim is a little frayed, and the cloth swells inside the seam.
    a = np.clip((gaussian_filter(a, 1.2) - .5 + grain(h, w, 1.1) * .10) * 2.6 + .5, 0, 1); d = distance_transform_edt(a > .5); t = .90 + wool(h, w) * .055 + np.clip((d - inset) / 10, 0, 1) * .05 - np.exp(-((d - inset) / 3.2) ** 2) * .10 - np.clip(1 - d / 3, 0, 1) * .12
    s = stitches(d, inset, 13, 8, 1.7); lit = gaussian_filter(s.astype(float), .7); shade = np.roll(lit, 2, 0); t = t - shade * .22 + lit * .34; tone(np.clip(t, 0, 1), a, name)
patch("bar", 640, 150, 30, 12); patch("slab", 640, 800, 40, 15)

# The name: fat letters of felt, each sewn on askew with its own thread, over a dark cloth that shows all around.
W, H, S = 1300, 640, 2; loose, dense = (ImageFont.truetype(str(ROOT / "assets/fonts/title.ttf"), n * S) for n in (292, 356)); im = Image.new("RGBA", (W * S, H * S), (0, 0, 0, 0)); dark = Image.new("L", im.size, 0); parts = []
def glyph(ch, x, y, turn, col, thread, full=False):
    """`full`: a letter of many strokes. It is cut larger and leaner, so that the gaps between its strokes stay open and it can be read."""
    font, fat, soft, cut = (dense, 0, 9, 192) if full else (loose, 9, 7, 118); b = font.getbbox(ch); t = Image.new("L", (b[2] - b[0] + 90, b[3] - b[1] + 90), 0); ImageDraw.Draw(t).text((45 - b[0], 45 - b[1]), ch, 255, font, stroke_width=fat, stroke_fill=255); t = t.filter(ImageFilter.GaussianBlur(soft)).point(lambda v: 255 if v > cut else 0).filter(ImageFilter.GaussianBlur(1.4)).rotate(turn, Image.BICUBIC, expand=True); parts.append((t, int(x * S - t.width / 2), int(y * S - t.height / 2), col, thread))
CREAM, MUST, RUST, TEAL = (251, 243, 223), (240, 169, 58), (214, 76, 56), (96, 176, 168)
for ch, x, y, turn, col, th in (("인", 300, 170, 6, CREAM, RUST), ("형", 600, 180, -4, MUST, (120, 60, 30)), ("뽑", 720, 470, 5, RUST, CREAM), ("기", 1025, 462, -6, TEAL, CREAM)): glyph(ch, x, y, turn, col, th, ch in "형뽑")
for t, x, y, *_ in parts: dark.paste(255, (x, y), t)
far = np.asarray(dark) > 100; far |= np.roll(far, 10 * S, 0); rim = np.clip((15 * S - distance_transform_edt(~far)) / 3 + grain(*far.shape, 3) * .5, 0, 1); cloth = (np.array([44, 28, 38]) * (1 + wool(*far.shape)[..., None] * .22)).clip(0, 255); im = Image.fromarray(np.dstack([cloth, rim * 255]).astype(np.uint8), "RGBA")
for t, x, y, col, th in parts:
    a = np.asarray(t).astype(float) / 255; a = np.clip((a - .5 + grain(*a.shape, 1.6) * .10) * 2.4 + .5, 0, 1); d = distance_transform_edt(a > .5); g = .93 + wool(*a.shape) * .10 + np.clip((d - 9) / 26, 0, 1) * .09 - np.exp(-((d - 15) / 5) ** 2) * .12 - np.clip(1 - d / 6, 0, 1) * .22; ys, xs = np.indices(a.shape); s = (np.abs(d - 15) < 2.6) & (((xs + ys) % 40) < 25); px = np.array(col)[None, None] * g[..., None]; sh = gaussian_filter(s.astype(float), 1.2)[..., None]; px = px * (1 - np.roll(sh, 4, 0) * .4) * (1 - sh) + np.array(th)[None, None] * sh
    im.alpha_composite(Image.fromarray(np.dstack([px, a * 255]).clip(0, 255).astype(np.uint8), "RGBA"), (x, y))
im = im.resize((W, H), Image.LANCZOS); im = im.crop(im.getbbox()); im.save(OUT / "logo.png", optimize=True); print({p.name: (Image.open(p).size, p.stat().st_size // 1024) for p in OUT.glob("*.png") if p.stem in ("bar", "slab", "logo")})
