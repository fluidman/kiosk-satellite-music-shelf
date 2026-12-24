#!/usr/bin/env python3
"""Writes the icon of the plugin, assets/icon.png: 256 by 256, as Community Plugins asks.

It is our own drawing: spines of the shelf on their board, in the colors of the stage. The file is
kept in the repository, so this only has to run for another icon. It needs Pillow, which nothing
else here does: pip install pillow
"""
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / 'assets' / 'icon.png'

INK = '#F4EFE6'
ACCENT = '#F2603A'
STAGE = '#120D0A'
BOARD = '#4A382C'
EDGE = '#7A5C45'
SERVICE = '#8CCBFF'
SIZE = 256
SCALE = 4  # drawn four times as large and scaled down, for smooth edges

# Each spine: its left, its width, its height and its color. They stand on the board by height.
SPINES = (
    (34, 30, 152, '#2E4A5E'),
    (69, 22, 126, '#8A4A3A'),
    (96, 34, 164, '#3E5A3A'),
    (135, 26, 136, '#565670'),
    (166, 30, 156, ACCENT),
    (201, 24, 118, '#6B5436'),
)
BOARD_TOP = 198


def icon():
    size = SIZE * SCALE
    image = Image.new('RGB', (size, size), STAGE)
    draw = ImageDraw.Draw(image, 'RGBA')
    board = BOARD_TOP * SCALE
    draw.rounded_rectangle((26 * SCALE, board, 230 * SCALE, board + 9 * SCALE), radius=3 * SCALE, fill=BOARD)
    draw.rectangle((28 * SCALE, board, 228 * SCALE, board + 2 * SCALE), fill=EDGE)
    for left, width, height, color in SPINES:
        top = board - height * SCALE
        draw.rounded_rectangle((left * SCALE, top, (left + width) * SCALE, board), radius=3 * SCALE, fill=color)
        # Light from the left, a shadow at the right edge: the spine looks round.
        draw.rectangle((left * SCALE, top + 4 * SCALE, (left + width * 0.3) * SCALE, board), fill=(255, 255, 255, 34))
        draw.rectangle(((left + width * 0.76) * SCALE, top + 4 * SCALE, (left + width - 2) * SCALE, board),
                       fill=(0, 0, 0, 80))
        # A title running down the spine, and the color of a service at its foot.
        middle = (left + width / 2) * SCALE
        draw.rectangle((middle - SCALE, top + 22 * SCALE, middle + SCALE, top + (22 + height * 0.4) * SCALE), fill=INK)
        draw.rounded_rectangle(((left + 5) * SCALE, board - 10 * SCALE, (left + width - 5) * SCALE, board - 6 * SCALE),
                               radius=SCALE, fill=SERVICE)
    return image.resize((SIZE, SIZE), Image.LANCZOS)


if __name__ == '__main__':
    TARGET.parent.mkdir(parents=True, exist_ok=True)
    icon().save(TARGET, optimize=True)
    print(f'{TARGET.relative_to(ROOT)}: {TARGET.stat().st_size} bytes')
