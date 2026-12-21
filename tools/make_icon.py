"""Lipi Keyboard icon from the user's supplied artwork (2026-12-20):
bright green, white অ, white/red keys, yellow space bar.

The supplied image is a rounded square on white. We crop it, cut the
white corners away with a rounded-rect alpha mask, then:
- legacy launcher icons: the artwork itself (transparent corners)
- adaptive foreground: artwork scaled to 76% centred, so circle and
  squircle masks never cut the অ or the keys (safe-zone padding)
- adaptive background: green gradient sampled from the artwork
"""
from PIL import Image, ImageDraw
import os

SRC = os.path.expanduser("icon-source.png")
ROOT = os.path.join(os.path.dirname(__file__), "..")
SIZES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}

def artwork():
    im = Image.open(SRC).convert("RGB")
    # Tight square crop around the green rounded square.
    box = (42, 42, 1212, 1212)
    im = im.crop(box)
    s = im.size[0]
    # Alpha mask matching the artwork's rounded corners.
    mask = Image.new("L", (s * 2, s * 2), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle([0, 0, s * 2 - 1, s * 2 - 1],
                        radius=int(s * 2 * 0.16), fill=255)
    mask = mask.resize((s, s), Image.LANCZOS)
    out = im.convert("RGBA")
    out.putalpha(mask)
    return out

def main():
    art = artwork()
    for name, size in SIZES.items():
        folder = os.path.join(ROOT, "res", f"mipmap-{name}")
        os.makedirs(folder, exist_ok=True)
        art.resize((size, size), Image.LANCZOS).save(
            os.path.join(folder, "ic_launcher.png"))
        print("wrote", folder, size)
    # Adaptive foreground 432x432, artwork at 76% (safe zone).
    canvas = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
    inner = int(432 * 0.76)
    offset = (432 - inner) // 2
    canvas.alpha_composite(art.resize((inner, inner), Image.LANCZOS),
                           (offset, offset))
    folder = os.path.join(ROOT, "res", "mipmap-xxxhdpi")
    canvas.save(os.path.join(folder, "ic_launcher_foreground.png"))
    print("wrote adaptive foreground 432 (76% safe zone)")

if __name__ == "__main__":
    main()
