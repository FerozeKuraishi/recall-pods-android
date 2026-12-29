"""Draws the iPhone icon from the shapes of the Android launcher icon (app/src/main/res/drawable/ic_launcher_*.xml).

Usage: python scripts/ios_icon.py <output.png>   (needs Pillow)
iOS rounds the corners itself, so the picture is a full square without transparency.
"""
import math, sys
from PIL import Image, ImageDraw

SIZE, SMOOTH = 1024, 4
LEFT, SPAN = 18, 72  # the part of Android's 108-unit canvas that a launcher shows
CREAM = (255, 253, 245)


def draw() -> Image.Image:
    unit = SIZE * SMOOTH / SPAN
    side = SIZE * SMOOTH
    at = lambda x, y: ((x - LEFT) * unit, (y - LEFT) * unit)

    def ring(pen, cx, cy, radius, width, color, start=0.0, end=360.0):
        x, y = at(cx, cy)
        r = (radius + width / 2) * unit
        pen.arc((x - r, y - r, x + r, y + r), start, end, fill=color, width=round(width * unit))

    def dot(pen, cx, cy, radius, color):
        (x, y), r = at(cx, cy), radius * unit
        pen.ellipse((x - r, y - r, x + r, y + r), fill=color)

    picture = Image.new("RGB", (side, side), (0x28, 0x55, 0x43))
    pen = ImageDraw.Draw(picture, "RGBA")
    pen.polygon([at(0, 0), at(108, 0), at(0, 108)], fill=(255, 255, 255, 0x0F))
    ring(pen, 96, 92, 34, 0.9, CREAM + (0x18,))
    ring(pen, 96, 92, 44, 0.9, CREAM + (0x12,))

    scale, dx, dy = 1.85, 19.5, 16.7
    place = lambda x, y: (x * scale + dx, y * scale + dy)
    width = 2.15 * scale
    for (x1, y1), (x2, y2), radius in (((25, 12), (28, 25), 10), ((21, 12), (25, 21), 6)):
        half = math.dist((x1, y1), (x2, y2)) / 2
        rise = math.sqrt(radius ** 2 - half ** 2) / (2 * half)
        center = ((x1 + x2) / 2 - (y2 - y1) * rise, (y1 + y2) / 2 + (x2 - x1) * rise)
        angle = lambda x, y: math.degrees(math.atan2(y - center[1], x - center[0]))
        first, last = angle(x2, y2), angle(x1, y1) + 360
        for step in range(2001):  # a round brush, because separate line ends leave bumps
            turn = math.radians(first + (last - first) * step / 2000)
            dot(pen, *place(center[0] + radius * math.cos(turn), center[1] + radius * math.sin(turn)), width / 2, CREAM)
    dot(pen, *place(21, 19.05), 2.05 * scale, CREAM)
    return picture.resize((SIZE, SIZE), Image.LANCZOS)


if __name__ == "__main__":
    draw().save(sys.argv[1], optimize=True)
