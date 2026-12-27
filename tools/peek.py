"""Draws build/peek.txt (written by the test Peek) as one sheet: how the claw and the toys move, before there are pictures."""
from PIL import Image, ImageDraw
F = []; 
for l in open("build/peek.txt"):
    p = l.split()
    if p[0] == "F": F.append((p[1:], [], []))
    elif p[0] == "T": F[-1][1].append([float(v) for v in p[1:]])
    else: F[-1][2].append([float(v) for v in p[1:]])
S = 22; W, H = 10 * S, 14 * S; cols = 10; s = Image.new("RGB", (cols * (W + 6), (len(F[:60]) + cols - 1) // cols * (H + 6)), (0, 0, 0)); C = [(240, 120, 90), (250, 200, 80), (120, 190, 120), (150, 130, 210)]
for i, (h, T, R) in enumerate(F[:60]):
    im = Image.new("RGB", (W, H), (30, 34, 44)); d = ImageDraw.Draw(im); y = lambda v: H - v * S
    d.line((2.55 * S, y(0), 2.55 * S, y(5.3)), fill=(200, 200, 200), width=5)
    for k, x, yy, r, held in T: d.ellipse(((x - r) * S, y(yy + r), (x + r) * S, y(yy - r)), fill=C[int(k) % 4], outline=(255, 255, 255) if held else (20, 20, 20))
    for a, b, c, e in R: d.line((a * S, y(b), c * S, y(e)), fill=(255, 80, 80), width=5)
    d.line(((R[4][0] + R[4][2]) / 2 * S, y(R[4][1]), (R[4][0] + R[4][2]) / 2 * S, 0), fill=(120, 120, 120)); d.text((3, 3), f"{h[0]} o{float(h[1]):.2f} w{float(h[2]):.1f}/{float(h[3]):.1f} {h[5]}", fill=(255, 255, 255)); s.paste(im, (i % cols * (W + 6), i // cols * (H + 6)))
s.save("build/peek.png")
