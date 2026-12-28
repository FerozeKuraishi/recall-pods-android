"""Usage: python -m unittest discover -s scripts -p "test_ios*.py" """
import json, subprocess, sys, tempfile, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class IgnoredTapsTest(unittest.TestCase):
    def check(self, names):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder, "manifest.json")
            if names is not None:
                attachments = [{"suggestedHumanReadableName": name} for name in names]
                path.write_text(json.dumps([{"testIdentifier": "AppShellUITests/testOne()", "attachments": attachments}]), encoding="utf-8")
            return subprocess.run([sys.executable, str(ROOT / "scripts/ignored_taps.py"), str(path)], capture_output=True, text=True)

    def test_no_ignored_tap_passes_without_a_warning(self):
        result = self.check(["Latest_0_AB.png"])
        self.assertEqual((0, "Ignored taps: 0\n"), (result.returncode, result.stdout))

    def test_one_passes_with_a_warning_that_names_the_control_and_the_test(self):
        result = self.check(["Latest_0_AB.png", "Ignored tap - Stop playback_0_CD.png"])
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertIn("::warning::Ignored tap - Stop playback in AppShellUITests/testOne()", result.stdout)

    def test_two_fail(self):
        result = self.check(["Ignored tap - Add_0_AB.png", "Ignored tap - Stop_0_CD.png"])
        self.assertEqual(1, result.returncode)
        self.assertIn("Ignored taps: 2", result.stdout)

    def test_missing_results_fail(self):
        self.assertNotEqual(0, self.check(None).returncode)
        self.assertNotEqual(0, self.check([]).returncode)

    def test_ci_counts_them_after_every_simulator_run(self):
        ci = (ROOT / ".github/workflows/ci.yml").read_text(encoding="utf-8")
        job = ci.split("\n  ios-simulator:\n")[1]
        self.assertRegex(job, r"if: always\(\)\n\s+run: python3 scripts/ignored_taps\.py build/screenshots/manifest\.json")


if __name__ == "__main__":
    unittest.main()
