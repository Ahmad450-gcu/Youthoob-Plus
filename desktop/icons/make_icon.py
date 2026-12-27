"""Draws youthoob.ico, the icon of the app's file and shortcut. The same shape as drawAppMark in AppMark.kt. Needs Pillow."""
from pathlib import Path
from PIL import Image, ImageDraw

RED, WHITE = (255, 0, 51, 255), (255, 255, 255, 255)
SIZES = [16, 20, 24, 32, 40, 48, 64, 128, 256]


def draw(size):
    unit = size * 8  # Drawn larger and then shrunk, for smooth edges.
    image = Image.new("RGBA", (unit, unit))
    pen = ImageDraw.Draw(image)
    pen.rounded_rectangle((0, 0, unit - 1, unit - 1), unit * 0.22, WHITE)
    width = unit * 0.8
    left, top = unit * 0.1, (unit - width * 0.7) / 2

    def box(x, y, right, bottom):
        return left + width * x, top + width * y, left + width * right, top + width * bottom

    pen.rounded_rectangle(box(0, 0, 1, 0.7), width * 0.17, RED)
    pen.polygon([(left + width * x, top + width * y) for x, y in ((0.36, 0.18), (0.66, 0.35), (0.36, 0.52))], WHITE)
    pen.rectangle(box(0.72, 0.165, 0.89, 0.215), WHITE)
    pen.rectangle(box(0.78, 0.105, 0.83, 0.275), WHITE)
    return image.resize((size, size), Image.LANCZOS)


pictures = [draw(size) for size in SIZES]
pictures[-1].save(Path(__file__).with_name("youthoob.ico"), sizes=[(s, s) for s in SIZES], append_images=pictures[:-1])
