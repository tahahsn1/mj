import struct
import sys
import tempfile
import unittest
import zlib
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from releasing import screenshots  # noqa: E402


def png(width: int, height: int, color_type: int = 2) -> bytes:
    header = struct.pack(">IIBBBBB", width, height, 8, color_type, 0, 0, 0)
    chunk = b"IHDR" + header
    return (screenshots.PNG_SIGNATURE + struct.pack(">I", len(header)) + chunk
            + struct.pack(">I", zlib.crc32(chunk)))


def complete_png(width: int, height: int, padding: int = 0) -> bytes:
    def chunk(kind: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))
    rows = zlib.compress(bytes(1 + width * 3) * height)
    return (png(width, height)
            + chunk(b"IDAT", rows) + (chunk(b"prVt", bytes(padding)) if padding else b"") + chunk(b"IEND", b""))


def jpeg(width: int, height: int) -> bytes:
    app0 = b"\xff\xe0" + struct.pack(">H", 16) + b"JFIF\x00" + bytes(9)
    sof = b"\xff\xc0" + struct.pack(">HBHHB", 17, 8, height, width, 3) + bytes(9)
    return b"\xff\xd8" + app0 + sof + b"\xff\xd9"


class ScreenshotTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.fastlane = Path(directory.name)

    def shots(self, language: str, images: dict[str, bytes]) -> None:
        folder = self.fastlane / language / "images" / screenshots.PHONE_SCREENSHOTS
        folder.mkdir(parents=True)
        for name, data in images.items():
            (folder / name).write_bytes(data)

    def test_reads_png_and_jpeg_sizes(self):
        self.assertEqual(screenshots.image_size(png(1440, 2880)), ("png", 1440, 2880, False))
        self.assertEqual(screenshots.image_size(png(1440, 2880, 6)), ("png", 1440, 2880, True))
        self.assertEqual(screenshots.image_size(jpeg(1080, 1920)), ("jpeg", 1080, 1920, False))

    def test_store_images_pass(self):
        self.shots("en-US", {"01.png": png(1440, 2880), "02.jpg": jpeg(1080, 1920)})
        self.assertEqual(screenshots.screenshot_problems(self.fastlane, {"en-US"}), [])

    def test_alpha_shape_size_count_type_and_listing_problems_fail(self):
        self.shots("en-US", {"01.png": png(1080, 2283, 6), "02.png": png(300, 500), "03.webp": b"RIFF....WEBP"})
        self.shots("de-DE", {"01.png": png(1440, 2880)})
        problems = screenshots.screenshot_problems(self.fastlane, {"en-US"})
        self.assertEqual(len(problems), 6, problems)
        self.assertTrue(any("transparency" in problem for problem in problems))
        self.assertTrue(any("twice" in problem for problem in problems))
        self.assertTrue(any("from 320 to 3840" in problem for problem in problems))
        self.assertTrue(any("03.webp" in problem for problem in problems))
        self.assertTrue(any("de-DE has phone screenshots but no store listing" in problem for problem in problems))
        self.assertTrue(any("de-DE has 1 phone screenshots" in problem for problem in problems))

    def icon(self, language: str, data: bytes) -> None:
        folder = self.fastlane / language / "images"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / screenshots.ICON_FILE).write_bytes(data)

    def test_a_512_png_icon_passes(self):
        self.icon("en-US", complete_png(512, 512))
        self.assertEqual(screenshots.icon_problems(self.fastlane), [])

    def test_a_cut_short_icon_fails(self):
        self.icon("en-US", complete_png(512, 512)[:-12])
        self.icon("de-DE", png(512, 512))
        problems = screenshots.icon_problems(self.fastlane)
        self.assertEqual(len(problems), 2, problems)
        self.assertTrue(all("is cut short" in problem for problem in problems))

    def test_a_wrong_size_jpeg_or_large_icon_fails(self):
        self.icon("en-US", png(432, 432))
        self.icon("de-DE", jpeg(512, 512))
        self.icon("fr-FR", complete_png(512, 512, padding=screenshots.ICON_MAXIMUM_BYTES))
        problems = screenshots.icon_problems(self.fastlane)
        self.assertEqual(len(problems), 3, problems)
        self.assertTrue(any(problem.startswith("en-US icon.png: Play wants a 512x512 PNG") for problem in problems))
        self.assertTrue(any(problem.startswith("de-DE icon.png: Play wants a 512x512 PNG") for problem in problems))
        self.assertTrue(any(problem.startswith("fr-FR icon.png: is") for problem in problems))

    def test_upload_only_when_the_set_changed(self):
        self.shots("en-US", {"01.png": png(1440, 2880), "02.png": png(1440, 2881)})
        paths = screenshots.screenshot_paths(self.fastlane / "en-US")
        same = [{"sha256": screenshots.sha256(path)} for path in paths]
        self.assertFalse(screenshots.changed(paths, same))
        self.assertTrue(screenshots.changed(paths, same[:1]))
        self.assertTrue(screenshots.changed(paths, list(reversed(same))))


if __name__ == "__main__":
    unittest.main()
