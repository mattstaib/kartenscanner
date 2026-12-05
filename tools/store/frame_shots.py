"""Frames raw phone screenshots (1080x2400) for the Play listing: 1080x1920, blue background like the feature graphic,
caption on top, status bar and gesture bar cropped away.

usage: python frame_shots.py <raw_dir> <out_dir> <lang>
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

CAPTIONS = {
    "en": [("scan", "Scan a card", "and see its value instantly"),
           ("c", "Your collection", "and what it is worth"),
           ("set151", "Every set at a glance", "see which cards are missing"),
           ("trade", "Is the trade fair?", "check before you swap"),
           ("compare", "Compare collections", "find doubles to trade")],
    "de": [("scan", "Karte scannen", "und sofort den Wert sehen"),
           ("c", "Deine Sammlung", "und was sie wert ist"),
           ("set151", "Jedes Set im Blick", "sieh, welche Karten fehlen"),
           ("trade", "Ist der Tausch fair?", "prüfen vor dem Tauschen"),
           ("compare", "Sammlungen vergleichen", "doppelte Karten zum Tauschen")],
}
W, H = 1080, 1920
TOP_CROP, BOTTOM_KEEP = 125, 2335  # status bar / gesture bar of a 1080x2400 Pixel 7a shot
FONT_B = "C:/Windows/Fonts/segoeuib.ttf"
FONT_SB = "C:/Windows/Fonts/seguisb.ttf" if os.path.exists("C:/Windows/Fonts/seguisb.ttf") else FONT_B


def background():
    bg = Image.new("RGB", (W, H))
    a, b = (0x3E, 0x63, 0xDD), (0x2C, 0x4B, 0xB8)
    px = bg.load()
    for y in range(H):
        for x in range(W):
            t = (x / W + y / H) / 2
            px[x, y] = tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))
    return bg


def frame(raw, title, sub, bg):
    img = bg.copy()
    d = ImageDraw.Draw(img)
    f1, f2 = ImageFont.truetype(FONT_B, 84), ImageFont.truetype(FONT_SB, 46)
    d.text((W / 2, 120), title, font=f1, fill="white", anchor="mm")
    d.text((W / 2, 215), sub, font=f2, fill=(0xFF, 0xE0, 0x8A), anchor="mm")
    shot = Image.open(raw).convert("RGB").crop((0, TOP_CROP, 1080, BOTTOM_KEEP))
    top, avail = 290, H - 290 - 60
    s = avail / shot.height
    shot = shot.resize((round(shot.width * s), avail), Image.LANCZOS)
    x = (W - shot.width) // 2
    r = 36
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, shot.width - 1, shot.height - 1), r, fill=255)
    shadow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).rounded_rectangle((x - 6, top - 6, x + shot.width + 6, top + shot.height + 6), r + 6,
                                             fill=(255, 255, 255, 60))
    img = Image.alpha_composite(img.convert("RGBA"), shadow).convert("RGB")
    img.paste(shot, (x, top), mask)
    return img


def main():
    raw_dir, out_dir, lang = sys.argv[1:4]
    os.makedirs(out_dir, exist_ok=True)
    bg = background()
    for i, (name, title, sub) in enumerate(CAPTIONS[lang], 1):
        raw = os.path.join(raw_dir, f"{name}-{lang}.png")
        out = os.path.join(out_dir, f"{i}-{name}-{lang}.png")
        frame(raw, title, sub, bg).save(out)
        print(out)


if __name__ == "__main__":
    main()
