"""Draws youthoob.ico, the icon of the app's file and shortcut. The same shape as AppIcon in WindowLook.kt. Needs Pillow."""
from pathlib import Path
from PIL import Image, ImageDraw

RED, WHITE = (255, 0, 51, 255), (255, 255, 255, 255)
SIZES = [16, 20, 24, 32, 40, 48, 64, 128, 256]


def draw(size):
    unit = size * 8  # Drawn larger and then shrunk, for smooth edges.
    image = Image.new("RGBA", (unit, unit))
    pen = ImageDraw.Draw(image)
    pen.rounded_rectangle((0, 0, unit - 1, unit - 1), unit * 0.26, RED)
    pen.polygon([(unit * x, unit * y) for x, y in ((0.24, 0.27), (0.66, 0.54), (0.24, 0.81))], WHITE)
    pen.rectangle((unit * 0.60, unit * 0.24, unit * 0.86, unit * 0.32), WHITE)
    pen.rectangle((unit * 0.69, unit * 0.15, unit * 0.77, unit * 0.41), WHITE)
    return image.resize((size, size), Image.LANCZOS)


pictures = [draw(size) for size in SIZES]
pictures[-1].save(Path(__file__).with_name("youthoob.ico"), sizes=[(s, s) for s in SIZES], append_images=pictures[:-1])
