"""Round-trips a synthetic MTK logo partition. Run: python3 -m unittest."""
import struct
import unittest
import zlib

import logo_mtk

W, H = 40, 64


def fake_dump(iBytesPerPixel: int, iPartition: int = 1 << 20) -> bytes:
    lsBlobs = [zlib.compress(bytes([i]) * (W * H * iBytesPerPixel)) for i in range(3)]
    baHeader = struct.pack("<II", logo_mtk.MAGIC, 0) + b"LOGO" + b"\x00" * 28
    baHeader += b"\xff" * (logo_mtk.HEADER - len(baHeader))
    baImage = logo_mtk.join(baHeader, lsBlobs)
    return baImage + b"\x00" * (iPartition - len(baImage))


class LogoMtkTest(unittest.TestCase):
    def test_replaces_only_the_first_picture_and_keeps_the_length(self):
        for iBpp in (2, 4):
            baDump = fake_dump(iBpp)
            baNew = logo_mtk.replace_boot_logo(baDump, W, H)
            self.assertEqual(len(baNew), len(baDump))
            _, lsOld = logo_mtk.split(baDump)
            _, lsNew = logo_mtk.split(baNew)
            self.assertEqual(lsNew[1:], lsOld[1:])
            self.assertEqual(len(zlib.decompress(lsNew[0])), W * H * iBpp)

    def test_centre_pixel_is_volt_in_bgra(self):
        baRaw = logo_mtk.orb(W, H, 4)
        iAt = ((H // 2) * W + W // 2) * 4
        self.assertEqual(baRaw[iAt:iAt + 4], bytes((0x00, 0xFF, 0xCC, 0xFF)))

    def test_refuses_a_dump_that_is_not_a_logo(self):
        with self.assertRaises(logo_mtk.LogoError):
            logo_mtk.replace_boot_logo(b"\x00" * 4096, W, H)

    def test_refuses_a_size_that_does_not_match(self):
        with self.assertRaises(logo_mtk.LogoError):
            logo_mtk.replace_boot_logo(fake_dump(4), W + 1, H)

    def test_refuses_an_image_larger_than_the_partition(self):
        # No spare room: the orb compresses worse than the flat pictures it replaces.
        with self.assertRaises(logo_mtk.LogoError):
            logo_mtk.replace_boot_logo(fake_dump(4, iPartition=0), W, H)


if __name__ == "__main__":
    unittest.main()
