"""Draws the Phantom launcher icon (a ghost in the launcher's accent blue on a dark tile) and writes
the three formats jpackage needs: phantom.png (Linux), phantom.ico (Windows), phantom.icns (macOS).

    python3 -m pip install pillow && python3 make_icons.py

Run from this directory; the files are committed, so this is only needed to change the artwork.
"""
from pathlib import Path

from PIL import Image, ImageDraw

SIZE = 1024
ACCENT = (0x7A, 0xA2, 0xF7)       # UiTheme.ACCENT
ACCENT_DARK = (0x4B, 0x6F, 0xBF)  # UiTheme.ACCENT_DARK
TILE_TOP = (0x24, 0x24, 0x2C)     # UiTheme.PANEL_ALT
TILE_BOTTOM = (0x13, 0x13, 0x18)  # UiTheme.BG


def gradient(size, top, bottom):
    """A square RGB image fading from `top` to `bottom` down its height."""
    column = Image.new("RGB", (1, size))
    column.putdata([
        tuple(round(top[i] + (bottom[i] - top[i]) * y / (size - 1)) for i in range(3))
        for y in range(size)
    ])
    return column.resize((size, size))


def ghost_mask():
    """White where the ghost is: round head, straight body, scalloped hem, two eye holes."""
    mask = Image.new("L", (SIZE, SIZE), 0)
    draw = ImageDraw.Draw(mask)
    center = SIZE // 2
    head_y, radius = 400, 290
    left, right, bottom = center - radius, center + radius, 790
    draw.ellipse([left, head_y - radius, right, head_y + radius], fill=255)
    draw.rectangle([left, head_y, right, bottom], fill=255)
    notch = 58  # three half-circle cut-outs leave four feet of the same width
    for x in (338, 512, 686):
        draw.ellipse([x - notch, bottom - notch, x + notch, bottom + notch], fill=0)
    for eye in (428, 596):
        draw.ellipse([eye - 46, 405 - 46, eye + 46, 405 + 46], fill=0)
    return mask


def main():
    tile = Image.new("L", (SIZE, SIZE), 0)
    ImageDraw.Draw(tile).rounded_rectangle([0, 0, SIZE - 1, SIZE - 1], radius=int(SIZE * 0.22), fill=255)
    ghost = Image.composite(
        gradient(SIZE, ACCENT, ACCENT_DARK).convert("RGBA"),
        gradient(SIZE, TILE_TOP, TILE_BOTTOM).convert("RGBA"),
        ghost_mask())
    icon = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    icon.paste(ghost, (0, 0), tile)

    here = Path(__file__).resolve().parent
    icon.save(here / "phantom.png")
    icon.save(here / "phantom.ico", sizes=[(16, 16), (24, 24), (32, 32), (48, 48), (64, 64), (128, 128), (256, 256)])
    icon.save(here / "phantom.icns")
    print("wrote phantom.png, phantom.ico, phantom.icns")


if __name__ == "__main__":
    main()
