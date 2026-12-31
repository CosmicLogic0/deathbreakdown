# Death Breakdown banners: header (mod + plugin) and donation banner. Theme: death/combat, dark red + black,
# bold pixel font, a "damage log" of hit bars in the background. Same layout as every CosmicLogic mod.
# Font: Press Start 2P (OFL), from npm @fontsource/press-start-2p. Run from the art/ folder:
#   python source/banners.py /path/to/press-start-2p-latin-400-normal.woff
import random, sys
from PIL import Image, ImageDraw, ImageFont
FONT = sys.argv[1] if len(sys.argv) > 1 else '/tmp/fnt/package/files/press-start-2p-latin-400-normal.woff'
F = lambda s: ImageFont.truetype(FONT, s)
P = 8
BG, GRID = (20, 9, 11), (34, 14, 17)
BARS = [(150, 30, 38), (110, 24, 30), (60, 95, 160), (190, 140, 40)]   # damage, damage, armor, final blow
FRAME1, FRAME2 = ((220, 52, 60), (120, 20, 28)), ((150, 34, 42), (70, 12, 18))
TITLE, SUB, LINE, SMALL, SH = (255, 214, 214), (255, 200, 90), (235, 120, 120), (190, 80, 86), (6, 2, 3)

def base(w, h, seed, avoid=()):
    im = Image.new("RGB", (w, h), BG); d = ImageDraw.Draw(im); random.seed(seed)
    for y in range(0, h, P * 4):
        d.rectangle([0, y, w, y + 1], fill=GRID)
    # faint "damage log": rows of hit bars, like the recap screen
    for y in range(P * 3, h - P * 3, P * 3):
        x = P * 3 + random.randrange(0, 8) * P
        while x < w - P * 6:
            L = random.randrange(3, 14) * P
            if not any(a <= x + L and x <= b and c <= y + P and y <= e for a, c, b, e in avoid):
                col = random.choices(BARS, weights=[5, 5, 2, 1])[0]
                col = tuple(int(v * 0.55) for v in col)
                d.rectangle([x, y, x + L - 1, y + P - 1], fill=col)
            x += L + random.randrange(2, 9) * P
    for t, (c1, c2) in enumerate([FRAME1, FRAME2]):   # pixel frame
        o = t * P
        d.rectangle([o, o, w - 1 - o, o + P - 1], fill=c1); d.rectangle([o, o, o + P - 1, h - 1 - o], fill=c1)
        d.rectangle([o, h - P - o, w - 1 - o, h - 1 - o], fill=c2); d.rectangle([w - P - o, o, w - 1 - o, h - 1 - o], fill=c2)
    return im, d

def shadow_text(d, xy, s, f, col):
    d.text((xy[0] + 4, xy[1] + 4), s, font=f, fill=SH); d.text(xy, s, font=f, fill=col)

icon = Image.open("icon.png").convert("RGBA")

LOADERS = "Bedrock Edition \u00b7 Minecraft 26.10 and newer"

def header(name, sub, line, out, seed):
    w, h = 1200, 400
    im, d = base(w, h, seed, [(30, 30, 370, 370), (380, 70, 1170, 350)])
    ic = icon.resize((304, 304), Image.NEAREST); im.paste(ic, (48, 48), ic)
    shadow_text(d, (400, 80), name, F(46 if len(name) < 16 else 34), TITLE)
    shadow_text(d, (402, 170), sub, F(19), SUB)
    shadow_text(d, (402, 215), line, F(16), LINE)
    shadow_text(d, (402, 262), LOADERS, F(15), TITLE)
    d.text((402, 315), "by CosmicLogic", font=F(14), fill=SMALL)
    im.save(out)

header("Death Breakdown", "See exactly what killed you.", "Every hit. What you lost. What helps.", "../docs/images/header-bedrock.png", 34)
