#!/usr/bin/env python3
"""Regenerate the TubeReap launcher icon at the standard mipmap sizes.

Downscales the current web icon (webapp/frontend/public/icon.png) with
Pillow. Run from anywhere:

    python3 android/gen-icon.py
"""

import os

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCE = os.path.join(HERE, "..", "webapp", "frontend", "public", "icon.png")

SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}


def main():
    icon = Image.open(SOURCE).convert("RGBA")
    for name, size in SIZES.items():
        out = os.path.join(HERE, "res", "mipmap-" + name, "ic_launcher.png")
        icon.resize((size, size), Image.LANCZOS).save(out, optimize=True)
        print(out, size)


if __name__ == "__main__":
    main()
