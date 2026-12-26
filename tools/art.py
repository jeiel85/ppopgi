"""Turns the pictures in art/ into the game's resources.

python tools/art.py [--preview sheet.png]
Each toy was drawn as a ball on one plain colour: that colour is taken away (see-through), and the picture is cut square about the ball's middle,
so that the game can lay the ball where its rules have it. How big the ball is in its picture (its radius as a part of half the picture's side) is printed:
those numbers are the BALL table in ui/Draw.kt.
"""
import sys
from pathlib import Path
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent; ART = ROOT / "art"; RES = ROOT / "app/src/main/res/drawable-nodpi"
RES.mkdir(parents=True, exist_ok=True)
TOYS = ["bear", "rabbit", "chick", "pig", "frog", "panda", "penguin", "fox", "whale", "octopus", "cat", "lion"]

def clear(name):
    """A picture without the plain colour around it: see-through where the colour is the ground's, with the ground's tint taken out of the soft edge."""
    rgb = np.asarray(Image.open(ART / f"{name}.png").convert("RGB")).astype(np.float32)
    edge = np.concatenate([rgb[:12].reshape(-1, 3), rgb[-12:].reshape(-1, 3), rgb[:, :12].reshape(-1, 3), rgb[:, -12:].reshape(-1, 3)]); ground = np.median(edge, axis=0)
    far = np.sqrt(((rgb - ground) ** 2).sum(axis=2)); a = np.clip((far - 18) / 30, 0, 1); a = a * a * (3 - 2 * a)
    out = np.clip((rgb - (1 - a[..., None]) * ground) / np.maximum(a[..., None], .05), 0, 255)
    return Image.fromarray(np.dstack([out, a * 255]).astype(np.uint8), "RGBA"), ground

def ball(im):
    """The largest circle that lies wholly in the toy: its middle and radius (the place farthest from the toy's edge, and how far that is)."""
    from scipy.ndimage import distance_transform_edt
    k = im.width / 384; far = distance_transform_edt(np.asarray(im.getchannel("A").resize((384, 384), Image.LANCZOS)) > 128)
    y, x = np.unravel_index(far.argmax(), far.shape)
    return (x + .5) * k, (y + .5) * k, far.max() * k

made = []; parts = []
for name in TOYS:
    im, ground = clear(name); cx, cy, r = ball(im); x0, y0, x1, y1 = im.getchannel("A").point(lambda v: 255 if v > 10 else 0).getbbox()
    # Square about the ball's middle, wide enough for whatever sticks out of the ball (ears, a spout).
    half = max(cx - x0, x1 - cx, cy - y0, y1 - cy) + 4; box = Image.new("RGBA", (int(2 * half), int(2 * half)), (0, 0, 0, 0)); box.paste(im, (int(half - cx), int(half - cy)))
    box = box.resize((256, 256), Image.LANCZOS); out = RES / f"{name}.webp"; box.save(out, "WEBP", quality=90, method=6); made.append(box); parts.append(r / half)
    print(f"{name}: ground #{int(ground[0]):02X}{int(ground[1]):02X}{int(ground[2]):02X}, ball {r / half:.3f} of half the picture, {out.stat().st_size // 1024} KB")
print("val BALL = floatArrayOf(" + ", ".join(f"{p:.3f}f" for p in parts) + ")")

# The title: the machine as it was drawn, and its claw taken out of it, so that it can go to and fro. Where the claw hung, the back of the glass box is drawn over from what is to its left and right.
room = np.asarray(Image.open(ART / "title.png").convert("RGB")).astype(np.float32); y0, y1, x0, x1 = 362, 576, 388, 634
left, right = room[y0:y1, x0 - 6:x0].mean(axis=1), room[y0:y1, x1:x1 + 6].mean(axis=1); part = np.linspace(0, 1, x1 - x0)[None, :, None]; bare = left[:, None] * (1 - part) + right[:, None] * part
claw = room[y0:y1, x0:x1].copy(); a = np.clip((np.sqrt(((claw - bare) ** 2).sum(axis=2)) - 14) / 40, 0, 1); room[y0:y1, x0:x1] = bare
thing = np.clip((claw - (1 - a[..., None]) * bare) / np.maximum(a[..., None], .05), 0, 255)
out = RES / "claw.webp"; Image.fromarray(np.dstack([thing, a * 255]).astype(np.uint8), "RGBA").save(out, "WEBP", quality=90, method=6); print("claw:", (x1 - x0, y1 - y0), out.stat().st_size // 1024, "KB")
out = RES / "title.webp"; Image.fromarray(room.clip(0, 255).astype(np.uint8)).save(out, "WEBP", quality=84, method=6); print("title:", out.stat().st_size // 1024, "KB; panel", room[1200, 500].round(), "room", room[60, 4].round(), room[1500, 2].round())
if "--preview" in sys.argv:
    # Laid on a light and on a dark ground, with the ball's circle drawn in, to see the cut edges and the middles.
    from PIL import ImageDraw
    sheet = Image.new("RGB", (6 * 262 + 6, 2 * 262 + 6), "#F3EEFF"); d = ImageDraw.Draw(sheet)
    for i, (im, p) in enumerate(zip(made, parts)):
        x, y = 6 + (i % 6) * 262, 6 + (i // 6) * 262
        if i >= 6: d.rectangle((x, y, x + 256, y + 256), fill="#2A2440")
        sheet.paste(im, (x, y), im); d.ellipse((x + 128 - 128 * p, y + 128 - 128 * p, x + 128 + 128 * p, y + 128 + 128 * p), outline="#00E0FF", width=2)
    sheet.save(sys.argv[sys.argv.index("--preview") + 1])
