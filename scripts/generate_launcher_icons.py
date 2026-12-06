#!/usr/bin/env python3
"""Rebuild the app icons on Android, iOS and iPadOS from one source image.

Source of truth, committed: docs/assets/orbin-app-icon.png — a square, opaque raster (the
glowing hexagon with concentric rings on a violet-to-navy ground). Its glow and radial
gradients cannot be drawn by an Android vector drawable, so every platform uses the raster.

Written by this script and committed:

* iOS / iPadOS: Assets.xcassets/AppIcon.appiconset/AppIcon.png (1024 px, opaque RGB; one
  universal size serves iPhone and iPad) and LaunchMark.imageset (80/160/240 px).
* Android: the adaptive-icon foreground layer drawable-<density>/ic_launcher_foreground.png
  (108 dp), which the splash screen also shows, and the legacy mipmap-<density> squares and
  circles (48 dp; unused at minSdk 35, kept for completeness).
* docs/assets/launcher-icons-after.png: a preview of the icon under the common masks.

Not written here: the Android 13+ themed-icon layer
(app/src/main/res/drawable/ic_launcher_monochrome.xml), a hand-drawn white silhouette of the
same hexagon and rings, since a monochrome layer cannot be derived from a raster faithfully.

Requires Pillow and numpy. Run from any directory:

    python3 scripts/generate_launcher_icons.py
    python3 scripts/generate_launcher_icons.py --check
"""
from __future__ import annotations

import argparse
import io
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs/assets/orbin-app-icon.png"
RES = ROOT / "app/src/main/res"
XCASSETS = ROOT / "iosApp/Orbin/Assets.xcassets"

# Android adaptive icon: a 108 dp layer of which launchers show about the middle 72 dp. The
# whole artwork is fitted to those 72 dp, as iOS shows all of it, and the 18 dp border beyond
# continues the artwork's own dark edge colours outward, so no mask shape or launcher
# animation reveals a seam or a copy of the glow. The
# hexagon (about 41 dp tall in the 72 dp face) stays well inside the 66 dp safe circle.
LAYER_DP = 108
FACE_DP = 72
DENSITIES = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
LEGACY_DP = 48

# iOS launch mark: the centre of the artwork (the hexagon and its glow) as a rounded tile.
LAUNCH_CROP = 0.70
LAUNCH_CORNER = 0.2237  # the iOS app-icon corner ratio
LAUNCH_SIZES = (("LaunchMark.png", 80), ("LaunchMark@2x.png", 160), ("LaunchMark@3x.png", 240))


def encode_png(image: Image.Image) -> bytes:
    out = io.BytesIO()
    image.save(out, format="PNG", optimize=True)
    return out.getvalue()


def load_source() -> Image.Image:
    image = Image.open(SOURCE).convert("RGB")
    if image.width != image.height:
        raise SystemExit(f"{SOURCE} must be square, got {image.size}")
    return image


def rounded_mask(size: int, ratio: float) -> Image.Image:
    # Drawn at 4x and reduced, for a smooth edge.
    scale = 4
    big = Image.new("L", (size * scale, size * scale), 0)
    ImageDraw.Draw(big).rounded_rectangle(
        (0, 0, size * scale - 1, size * scale - 1), radius=size * scale * ratio, fill=255
    )
    return big.resize((size, size), Image.LANCZOS)


def circle_mask(size: int) -> Image.Image:
    scale = 4
    big = Image.new("L", (size * scale, size * scale), 0)
    ImageDraw.Draw(big).ellipse((0, 0, size * scale - 1, size * scale - 1), fill=255)
    return big.resize((size, size), Image.LANCZOS)


def adaptive_layer(source: Image.Image) -> Image.Image:
    """The artwork on the 108 dp canvas: fitted to the middle 72 dp, edge colours carried outward."""
    side = source.width
    pad = round(side * (LAYER_DP - FACE_DP) / FACE_DP / 2)
    pixels = np.asarray(source)
    extended = Image.fromarray(np.pad(pixels, ((pad, pad), (pad, pad), (0, 0)), mode="edge"))
    # Blur the border so the repeated edge pixels read as a smooth continuation of the ground.
    canvas = extended.filter(ImageFilter.GaussianBlur(radius=side * 0.04))
    canvas.paste(source, (pad, pad))
    return canvas


def preview(app_icon: Image.Image, layer: Image.Image) -> Image.Image:
    """iOS icon, then the Android layer under circle, squircle and rounded-square masks."""
    tile = 256
    gap = 32
    sheet = Image.new("RGB", (gap + 4 * (tile + gap), tile + 2 * gap), "#F2F2F7")
    ios = app_icon.resize((tile, tile), Image.LANCZOS)
    sheet.paste(ios, (gap, gap), rounded_mask(tile, LAUNCH_CORNER))
    # Launchers show the middle 72 of the 108 dp layer.
    inset = round(layer.width * (LAYER_DP - FACE_DP) / LAYER_DP / 2)
    face = layer.crop((inset, inset, layer.width - inset, layer.height - inset)).resize((tile, tile), Image.LANCZOS)
    masks = (circle_mask(tile), rounded_mask(tile, 0.38), rounded_mask(tile, 0.16))
    for index, mask in enumerate(masks, start=1):
        sheet.paste(face, (gap + index * (tile + gap), gap), mask)
    return sheet


def outputs():
    source = load_source()

    app_icon = source.resize((1024, 1024), Image.LANCZOS)
    yield XCASSETS / "AppIcon.appiconset/AppIcon.png", encode_png(app_icon)

    crop = round(source.width * LAUNCH_CROP)
    offset = (source.width - crop) // 2
    centre = source.crop((offset, offset, offset + crop, offset + crop))
    for name, size in LAUNCH_SIZES:
        mark = centre.resize((size, size), Image.LANCZOS).convert("RGBA")
        mark.putalpha(rounded_mask(size, LAUNCH_CORNER))
        yield XCASSETS / "LaunchMark.imageset" / name, encode_png(mark)

    layer = adaptive_layer(source)
    for density, factor in DENSITIES.items():
        size = round(LAYER_DP * factor)
        yield RES / f"drawable-{density}/ic_launcher_foreground.png", encode_png(
            layer.resize((size, size), Image.LANCZOS)
        )
        legacy = round(LEGACY_DP * factor)
        square = source.resize((legacy, legacy), Image.LANCZOS)
        yield RES / f"mipmap-{density}/ic_launcher.png", encode_png(square)
        round_icon = square.convert("RGBA")
        round_icon.putalpha(circle_mask(legacy))
        yield RES / f"mipmap-{density}/ic_launcher_round.png", encode_png(round_icon)

    yield ROOT / "docs/assets/launcher-icons-after.png", encode_png(preview(app_icon, layer))


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--check", action="store_true", help="fail if a committed icon is out of date")
    args = parser.parse_args()
    stale = []
    for path, content in outputs():
        if args.check:
            if not path.exists() or path.read_bytes() != content:
                stale.append(path.relative_to(ROOT))
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(content)
            print(f"wrote {path.relative_to(ROOT)}")
    if stale:
        print("Out of date; run scripts/generate_launcher_icons.py:")
        for path in stale:
            print(f"  {path}")
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
