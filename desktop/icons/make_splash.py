"""Draws the pictures that show while the Windows app is loading, one for each display scale. Splash.kt starts with the same one. Needs Pillow."""
from pathlib import Path
from PIL import Image, ImageDraw

DARK, RED, WHITE = (15, 15, 15, 255), (255, 0, 51, 255), (255, 255, 255, 255)


def draw(scale):
    fine = 4  # Drawn larger and then shrunk, for smooth edges.
    unit = scale * fine
    size = (round(420 * scale) * fine, round(260 * scale) * fine)
    image = Image.new("RGBA", size)
    pen = ImageDraw.Draw(image)
    pen.rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), 20 * unit, DARK)
    width = 96 * unit
    left, top = (size[0] - width) / 2, (size[1] - width * 0.7) / 2

    def box(x, y, right, bottom):
        return left + width * x, top + width * y, left + width * right, top + width * bottom

    pen.rounded_rectangle(box(0, 0, 1, 0.7), width * 0.17, RED)
    pen.polygon([(left + width * x, top + width * y) for x, y in ((0.36, 0.18), (0.66, 0.35), (0.36, 0.52))], WHITE)
    pen.rectangle(box(0.72, 0.165, 0.89, 0.215), WHITE)
    pen.rectangle(box(0.78, 0.105, 0.83, 0.275), WHITE)
    return image.resize((size[0] // fine, size[1] // fine), Image.LANCZOS)


folder = Path(__file__).parent.with_name("splash")
folder.mkdir(exist_ok=True)
for percent in (100, 125, 150, 175, 200, 250):
    draw(percent / 100).save(folder / ("splash.png" if percent == 100 else f"splash@{percent}pct.png"), optimize=True)
