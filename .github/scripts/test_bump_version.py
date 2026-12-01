import tempfile
import unittest
from pathlib import Path

from bump_version import bump_version


class BumpVersionTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        (self.root / "build.gradle").write_text("version = '3.2.9'\n", encoding="utf-8")
        (self.root / "README.md").write_text(
            "<version>3.2.9</version>\n"
            "pl.maciejkopec:offline-mode-spring-boot-starter:3.2.9\n",
            encoding="utf-8",
        )

    def test_increments(self):
        for increment, expected in (("patch", "3.2.10"), ("minor", "3.3.0"), ("major", "4.0.0")):
            with self.subTest(increment=increment):
                self.setUp()
                bump_version(self.root, increment)
                self.assertIn(f"version = '{expected}'", (self.root / "build.gradle").read_text())
                readme = (self.root / "README.md").read_text()
                self.assertIn(f"<version>{expected}</version>", readme)
                self.assertIn(f"offline-mode-spring-boot-starter:{expected}", readme)

    def test_mismatched_readme_does_not_change_build(self):
        (self.root / "README.md").write_text("out of date", encoding="utf-8")
        with self.assertRaises(ValueError):
            bump_version(self.root, "patch")
        self.assertEqual("version = '3.2.9'\n", (self.root / "build.gradle").read_text())


if __name__ == "__main__":
    unittest.main()