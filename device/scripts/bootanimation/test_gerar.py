"""Checks the archive against what the Android 6 bootanimation reader accepts. Run: python3 -m unittest."""
import re
import struct
import tempfile
import unittest
import zipfile
from pathlib import Path

import gerar


class BootAnimationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.cDir = tempfile.TemporaryDirectory()
        cls.cOut = Path(cls.cDir.name) / "bootanimation.zip"
        gerar.build(cls.cOut)
        cls.cZip = zipfile.ZipFile(cls.cOut)

    @classmethod
    def tearDownClass(cls):
        cls.cZip.close()
        cls.cDir.cleanup()

    def test_every_entry_is_stored(self):
        self.assertTrue(all(c.compress_type == zipfile.ZIP_STORED for c in self.cZip.infolist()))

    def test_desc_parts_match_folders(self):
        sDesc = self.cZip.read("desc.txt").decode("ascii")
        self.assertTrue(sDesc.endswith("\n"))
        lsLines = sDesc.splitlines()
        self.assertRegex(lsLines[0], r"^\d+ \d+ \d+$")
        lsParts = [re.fullmatch(r"p \d+ \d+ (\w+)", s).group(1) for s in lsLines[1:]]
        stFolders = {s.split("/")[0] for s in self.cZip.namelist() if "/" in s}
        self.assertEqual(set(lsParts), stFolders)

    def test_frames_are_pngs_of_the_declared_size(self):
        iWidth, iHeight, _ = map(int, self.cZip.read("desc.txt").decode().splitlines()[0].split())
        lsFrames = [s for s in self.cZip.namelist() if s.endswith(".png")]
        self.assertGreater(len(lsFrames), 0)
        for sName in lsFrames:
            baPng = self.cZip.read(sName)
            self.assertEqual(baPng[:8], b"\x89PNG\r\n\x1a\n")
            self.assertEqual(struct.unpack(">II", baPng[16:24]), (iWidth, iHeight))

    def test_frames_fit_the_panel(self):
        iWidth, iHeight, _ = map(int, self.cZip.read("desc.txt").decode().splitlines()[0].split())
        self.assertLessEqual(iWidth, 800)
        self.assertLessEqual(iHeight, 1280)


if __name__ == "__main__":
    unittest.main()
