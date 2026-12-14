#!/usr/bin/env python3
"""Copy the web app's icon.png into the Android project, byte for byte.

The APK's launcher icon is the web icon itself
(res/drawable-nodpi/icon.png, referenced as @drawable/icon), the in-app
brand mark is the same file, and assets/icon.png keeps an exact copy
inside the APK for verification. Run from anywhere:

    python3 android/gen-icon.py
"""

import hashlib
import os
import shutil

HERE = os.path.dirname(os.path.abspath(__file__))
SOURCE = os.path.join(HERE, "..", "webapp", "frontend", "public", "icon.png")
TARGETS = [
    os.path.join(HERE, "res", "drawable-nodpi", "icon.png"),
    os.path.join(HERE, "res", "drawable-nodpi", "brand_mark.png"),
    os.path.join(HERE, "assets", "icon.png"),
]


def main():
    digest = hashlib.sha256(open(SOURCE, "rb").read()).hexdigest()
    for out in TARGETS:
        shutil.copyfile(SOURCE, out)
        print(out, digest)


if __name__ == "__main__":
    main()
