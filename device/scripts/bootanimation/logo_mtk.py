#!/usr/bin/env python3
"""Swaps the first picture of an MTK `logo` partition dump (the logo the bootloader shows) for the Sous orb.

It only writes a new file. Flashing it is the owner's step, with the original dump kept to flash back.
The pixel format is read from the dump itself (4 bytes per pixel = BGRA, 2 = RGB565), and the orb is
symmetric, so a panel stored rotated still shows it right. The other pictures (charging, battery) stay as they
were. The output has the dump's exact length, or the script refuses.

Usage: logo_mtk.py <logo dump> <output> [width height]   (default 800 1280, the M10A panel)
"""
import math
import struct
import sys
import zlib
from pathlib import Path

MAGIC = 0x58881688
HEADER = 512
DARK = (0x07, 0x08, 0x0A)
VOLT = (0xCC, 0xFF, 0x00)
ORB_RADIUS = 72.0


class LogoError(Exception):
    pass


def split(baDump: bytes) -> tuple[bytes, list[bytes]]:
    """The 512-byte header and the zlib blobs of every picture."""
    iMagic, iSize = struct.unpack_from("<II", baDump, 0)
    if iMagic != MAGIC or baDump[8:12] != b"LOGO":
        raise LogoError("not an MTK logo partition")
    baData = baDump[HEADER:HEADER + iSize]
    iCount, _ = struct.unpack_from("<II", baData, 0)
    lsOffsets = list(struct.unpack_from(f"<{iCount}I", baData, 8)) + [iSize]
    return baDump[:HEADER], [baData[lsOffsets[i]:lsOffsets[i + 1]] for i in range(iCount)]


def join(baHeader: bytes, lsBlobs: list[bytes]) -> bytes:
    iTable = 8 + 4 * len(lsBlobs)
    lsOffsets, iAt = [], iTable
    for baBlob in lsBlobs:
        lsOffsets.append(iAt)
        iAt += len(baBlob)
    baData = struct.pack("<II", len(lsBlobs), iAt) + struct.pack(f"<{len(lsBlobs)}I", *lsOffsets) + b"".join(lsBlobs)
    return struct.pack("<II", MAGIC, len(baData)) + baHeader[8:] + baData


def orb(iWidth: int, iHeight: int, iBytesPerPixel: int) -> bytes:
    """The orb, centred on the brand dark, in the dump's own pixel format."""
    def encode(tRgb) -> bytes:
        iR, iG, iB = tRgb
        if iBytesPerPixel == 4:
            return bytes((iB, iG, iR, 0xFF))
        return struct.pack("<H", (iR >> 3) << 11 | (iG >> 2) << 5 | iB >> 3)

    baDark, baVolt = encode(DARK), encode(VOLT)
    dCx, dCy = (iWidth - 1) / 2.0, (iHeight - 1) / 2.0
    baOut = bytearray()
    for y in range(iHeight):
        dDy = y - dCy
        if abs(dDy) > ORB_RADIUS + 1:
            baOut += baDark * iWidth
            continue
        for x in range(iWidth):
            dK = max(0.0, min(1.0, ORB_RADIUS + 0.5 - math.hypot(x - dCx, dDy)))
            baOut += baVolt if dK >= 1.0 else encode(tuple(round(d + (v - d) * dK) for d, v in zip(DARK, VOLT)))
    return bytes(baOut)


def replace_boot_logo(baDump: bytes, iWidth: int, iHeight: int) -> bytes:
    baHeader, lsBlobs = split(baDump)
    iRaw = len(zlib.decompress(lsBlobs[0]))
    iBytesPerPixel, iRest = divmod(iRaw, iWidth * iHeight)
    if iRest or iBytesPerPixel not in (2, 4):
        raise LogoError(f"first picture is {iRaw} bytes, not {iWidth}x{iHeight} at 2 or 4 bytes per pixel")
    lsBlobs[0] = zlib.compress(orb(iWidth, iHeight, iBytesPerPixel), 9)
    baNew = join(baHeader, lsBlobs)
    if len(baNew) > len(baDump):
        raise LogoError(f"new image is {len(baNew)} bytes, the partition dump only {len(baDump)}")
    # Keep the partition's length and its original tail.
    return baNew + baDump[len(baNew):]


if __name__ == "__main__":
    if len(sys.argv) not in (3, 5):
        sys.exit(__doc__)
    iW, iH = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) == 5 else (800, 1280)
    try:
        Path(sys.argv[2]).write_bytes(replace_boot_logo(Path(sys.argv[1]).read_bytes(), iW, iH))
    except LogoError as e:
        sys.exit(f"logo_mtk: {e}")
