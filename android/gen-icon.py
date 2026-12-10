#!/usr/bin/env python3
"""Generate the TubeReap launcher icon at the standard mipmap sizes.

Pure standard library: draws a rounded blue tile with a white download
arrow using 4x4 supersampling, then writes PNGs.
"""

import math
import os
import struct
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
BACKGROUND = (0x15, 0x65, 0xC0, 0xFF)
FOREGROUND = (0xFF, 0xFF, 0xFF, 0xFF)
TRANSPARENT = (0, 0, 0, 0)
SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
SAMPLES = 4


def point_in_rounded_rect(x, y, left, top, right, bottom, radius):
    if x < left or x > right or y < top or y > bottom:
        return False
    cx = min(max(x, left + radius), right - radius)
    cy = min(max(y, top + radius), bottom - radius)
    return (x - cx) ** 2 + (y - cy) ** 2 <= radius ** 2


def point_in_triangle(px, py, ax, ay, bx, by, cx, cy):
    def sign(x1, y1, x2, y2, x3, y3):
        return (x1 - x3) * (y2 - y3) - (x2 - x3) * (y1 - y3)

    d1 = sign(px, py, ax, ay, bx, by)
    d2 = sign(px, py, bx, by, cx, cy)
    d3 = sign(px, py, cx, cy, ax, ay)
    has_negative = d1 < 0 or d2 < 0 or d3 < 0
    has_positive = d1 > 0 or d2 > 0 or d3 > 0
    return not (has_negative and has_positive)


def sample(x, y):
    """Return the icon color at normalized coordinates (0..1)."""
    # Rounded square background.
    if not point_in_rounded_rect(x, y, 0.04, 0.04, 0.96, 0.96, 0.22):
        return TRANSPARENT
    # Arrow shaft.
    if 0.43 <= x <= 0.57 and 0.24 <= y <= 0.58:
        return FOREGROUND
    # Arrow head.
    if point_in_triangle(x, y, 0.29, 0.50, 0.71, 0.50, 0.50, 0.72):
        return FOREGROUND
    # Tray.
    if point_in_rounded_rect(x, y, 0.30, 0.76, 0.70, 0.84, 0.03):
        return FOREGROUND
    return BACKGROUND


def render(size):
    pixels = bytearray()
    step = 1.0 / size
    for py in range(size):
        for px in range(size):
            red = green = blue = alpha = 0
            for sy in range(SAMPLES):
                for sx in range(SAMPLES):
                    x = (px + (sx + 0.5) / SAMPLES) * step
                    y = (py + (sy + 0.5) / SAMPLES) * step
                    r, g, b, a = sample(x, y)
                    red += r * a
                    green += g * a
                    blue += b * a
                    alpha += a
            count = SAMPLES * SAMPLES
            if alpha:
                pixels.extend((red // alpha, green // alpha, blue // alpha, alpha // count))
            else:
                pixels.extend((0, 0, 0, 0))
    return bytes(pixels)


def chunk(kind, data):
    body = kind + data
    return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body) & 0xFFFFFFFF)


def write_png(path, size, pixels):
    rows = bytearray()
    stride = size * 4
    for y in range(size):
        rows.append(0)
        rows.extend(pixels[y * stride:(y + 1) * stride])
    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    data = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header)
    data += chunk(b"IDAT", zlib.compress(bytes(rows), 9))
    data += chunk(b"IEND", b"")
    with open(path, "wb") as handle:
        handle.write(data)


def main():
    for density, size in SIZES.items():
        directory = os.path.join(HERE, "res", "mipmap-" + density)
        os.makedirs(directory, exist_ok=True)
        path = os.path.join(directory, "ic_launcher.png")
        write_png(path, size, render(size))
        print("wrote", os.path.relpath(path, HERE))


if __name__ == "__main__":
    main()
