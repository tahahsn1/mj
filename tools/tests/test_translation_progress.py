import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

TOOLS = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(TOOLS))
specification = importlib.util.spec_from_file_location("translation_progress", TOOLS / "translation-progress.py")
translation_progress = importlib.util.module_from_spec(specification)
specification.loader.exec_module(translation_progress)


def write(directory: Path, body: str):
    directory.mkdir(parents=True)
    (directory / "strings.xml").write_text(f"<resources>{body}</resources>", encoding="utf-8")


class TranslationProgressTest(unittest.TestCase):
    def test_percent_counts_only_translatable_english_keys(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            write(root / "values", '<string name="a">A</string><string name="b">B</string>'
                                   '<string name="c">C</string><string name="d">D</string>'
                                   '<string name="app" translatable="false">MJ</string>')
            write(root / "values-fr", '<string name="a">A</string><string name="b">B</string>'
                                      '<string name="c">C</string><string name="d">D</string>')
            write(root / "values-de", '<string name="a">A</string><string name="gone">G</string>')
            write(root / "values-xx", '<string name="a">A</string>')
            self.assertEqual(translation_progress.progress(root), [("French", 100), ("German", 25)])

    def test_render_marks_complete_languages(self):
        svg = translation_progress.render([("French", 100), ("German", 25)])
        self.assertIn('class="done"', svg)
        self.assertIn('class="fill"', svg)
        self.assertIn("3 languages, 2 complete", svg)


if __name__ == "__main__":
    unittest.main()
