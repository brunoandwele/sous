#!/usr/bin/env python3
"""Builds the Sous boot animation for the M10A (Android 6) with the standard library only.

The orb springs open from a point, settles, and then breathes until the system is up: the same orb the home
screen shows, so the boot hands over to Sous without a change of scene. Frames are a small square centred on the
800x1280 panel; Android 6 clears the rest to black, which sits next to the brand dark #07080A.

Usage: gerar.py [output.zip]  (default: the kitchenhub Magisk module, which overlays /system/media)
"""
import math
import struct
import sys
import zlib
import zipfile
from pathlib import Path

SIZE = 320
FPS = 30
INTRO_FRAMES = 36
BREATH_FRAMES = 60
DARK = (0x07, 0x08, 0x0A)
VOLT = (0xCC, 0xFF, 0x00)
ORB_RADIUS = 72.0
DEFAULT_OUT = Path(__file__).resolve().parents[2] / "magisk-module/kitchenhub/system/media/bootanimation.zip"


def png(iSize: int, fnPixel) -> bytes:
    """An RGB PNG whose pixel (x, y) is fnPixel(x, y)."""
    baRows = bytearray()
    for y in range(iSize):
        baRows.append(0)  # filter: none
        for x in range(iSize):
            baRows.extend(fnPixel(x, y))

    def chunk(baTag: bytes, baData: bytes) -> bytes:
        return struct.pack(">I", len(baData)) + baTag + baData + struct.pack(">I", zlib.crc32(baTag + baData))

    baHeader = struct.pack(">IIBBBBB", iSize, iSize, 8, 2, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", baHeader)
            + chunk(b"IDAT", zlib.compress(bytes(baRows), 9)) + chunk(b"IEND", b""))


def spring(dT: float) -> float:
    """A critically-near spring from 0 to 1 with one soft overshoot, like the app's screen spring."""
    return 1.0 - math.exp(-6.0 * dT) * math.cos(7.0 * dT)


def mix(tA, tB, dK: float):
    dK = max(0.0, min(1.0, dK))
    return bytes(round(a + (b - a) * dK) for a, b in zip(tA, tB))


def orb_frame(dRadius: float, dHalo: float, dHaloAlpha: float) -> bytes:
    """The orb of [dRadius] with a soft edge, inside a fading halo ring at [dHalo]."""
    dCentre = (SIZE - 1) / 2.0

    def pixel(x: int, y: int) -> bytes:
        dDist = math.hypot(x - dCentre, y - dCentre)
        dCore = dRadius + 0.5 - dDist  # one-pixel antialiased edge
        if dCore >= 1.0:
            return bytes(VOLT)
        dRing = max(0.0, 1.0 - abs(dDist - dHalo) / 6.0) * dHaloAlpha
        tBase = mix(DARK, VOLT, dRing * 0.35)
        return mix(tBase, VOLT, dCore) if dCore > 0.0 else tBase

    return png(SIZE, pixel)


def intro_frames():
    for i in range(INTRO_FRAMES):
        dT = i / FPS
        dRadius = ORB_RADIUS * spring(dT * 1.6)
        yield orb_frame(max(0.0, dRadius), dHalo=dRadius * 1.6, dHaloAlpha=max(0.0, 1.0 - dT * 1.4))


def breath_frames():
    for i in range(BREATH_FRAMES):
        dPhase = 2 * math.pi * i / BREATH_FRAMES
        dRadius = ORB_RADIUS * (1.0 + 0.06 * math.sin(dPhase))
        dHalo = ORB_RADIUS * (1.15 + 0.45 * i / BREATH_FRAMES)
        yield orb_frame(dRadius, dHalo=dHalo, dHaloAlpha=1.0 - i / BREATH_FRAMES)


def build(cOut: Path) -> None:
    cOut.parent.mkdir(parents=True, exist_ok=True)
    # Android reads the archive in place: entries must be STORED, not deflated.
    with zipfile.ZipFile(cOut, "w", compression=zipfile.ZIP_STORED) as cZip:
        # "p <count> <pause> <folder>": part0 once, part1 until boot completes.
        cZip.writestr("desc.txt", f"{SIZE} {SIZE} {FPS}\np 1 0 part0\np 0 0 part1\n")
        for sPart, itFrames in (("part0", intro_frames()), ("part1", breath_frames())):
            for i, baFrame in enumerate(itFrames):
                cZip.writestr(f"{sPart}/{i:03d}.png", baFrame)


if __name__ == "__main__":
    build(Path(sys.argv[1]) if len(sys.argv) > 1 else DEFAULT_OUT)
