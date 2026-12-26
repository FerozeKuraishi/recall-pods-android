"""Checks run_ticket.py with saved answers. No model is needed.

Usage: python -m unittest discover -s scripts/qwen -v
"""
import subprocess, sys, tempfile, unittest
from pathlib import Path

RUNNER = Path(__file__).with_name("run_ticket.py")


def file_block(path, text): return f"===FILE {path}===\n{text}\n===END===\n"


def edit_block(path, old, new): return f"===EDIT {path}===\n<<<OLD\n{old}\n>>>NEW\n{new}\n===END===\n"


class RunTicketTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.repo, self.out = self.root / "repo", self.root / "out"
        self.repo.mkdir()
        (self.repo / "a.txt").write_text("one\ntwo\n", encoding="utf-8")
        self.brief = self.root / "brief.md"
        self.brief.write_text("Change a.txt", encoding="utf-8")

    def run_ticket(self, answer, *options):
        saved = self.root / "saved"
        saved.mkdir(exist_ok=True)
        (saved / "answer.txt").write_text(answer, encoding="utf-8")
        return subprocess.run(
            [sys.executable, str(RUNNER), str(self.repo), str(self.brief), str(self.out),
             "--answer", str(saved / "answer.txt"), *options, "--", "a.txt"],
            capture_output=True, text=True, timeout=60)

    def text(self): return (self.repo / "a.txt").read_text(encoding="utf-8")

    def test_original_usage_still_applies_edits(self):
        r = self.run_ticket(edit_block("a.txt", "two", "three"))
        self.assertEqual(0, r.returncode, r.stderr)
        self.assertEqual("one\nthree\n", self.text())

    def test_a_file_outside_the_ticket_rejects_the_whole_answer(self):
        r = self.run_ticket(edit_block("a.txt", "two", "three") + file_block("b.txt", "no"), "--allow", "a.txt")
        self.assertNotEqual(0, r.returncode)
        self.assertEqual("one\ntwo\n", self.text())
        self.assertFalse((self.repo / "b.txt").exists())

    def test_every_allowed_file_is_written(self):
        r = self.run_ticket(file_block("x/b.txt", "yes") + file_block("c.txt", "yes"), "--allow", "x/b.txt", "--allow", "c.txt")
        self.assertEqual(0, r.returncode, r.stderr)
        self.assertTrue((self.repo / "x/b.txt").is_file() and (self.repo / "c.txt").is_file())

    def test_paths_that_leave_the_repository_are_always_rejected(self):
        for path in ("../escaped.txt", "x/../../escaped.txt", (self.root / "escaped.txt").as_posix(), ".git/hooks/pre-commit"):
            with self.subTest(path):
                r = self.run_ticket(file_block(path, "no"))
                self.assertNotEqual(0, r.returncode)
                self.assertFalse((self.root / "escaped.txt").exists())
                self.assertFalse((self.repo / ".git").exists())

    def test_dry_run_writes_nothing_and_shows_the_change(self):
        r = self.run_ticket(edit_block("a.txt", "two", "three"), "--dry-run")
        self.assertEqual(0, r.returncode, r.stderr)
        self.assertEqual("one\ntwo\n", self.text())
        self.assertIn("+three", r.stdout)

    def test_replay_stops_if_a_source_changed_after_the_answer(self):
        (self.root / "saved").mkdir()
        (self.root / "saved/base.json").write_text('{"a.txt": "different"}', encoding="utf-8")
        r = self.run_ticket(edit_block("a.txt", "two", "three"))
        self.assertNotEqual(0, r.returncode)
        self.assertEqual("one\ntwo\n", self.text())

    def test_the_swift_profile_does_not_ask_for_android_code(self):
        r = self.run_ticket(file_block("b.swift", "let b = 1"), "--profile", "swift")
        self.assertEqual(0, r.returncode, r.stderr)
        system = (self.out / "system.txt").read_text(encoding="utf-8")
        self.assertIn("Swift", system)
        self.assertNotIn("Android", system)

    def test_a_misspelled_marker_rejects_the_whole_answer(self):
        bad = "===EDIT a.txt===\n<<<OLD\none\n>>>NEW\n1\n===END\n\n" + edit_block("a.txt", "two", "2")
        for answer in (bad, "===FILE a.txt===\n1\n===END\n" + file_block("b.txt", "2")):
            with self.subTest(answer[:12]):
                r = self.run_ticket(answer)
                self.assertNotEqual(0, r.returncode)
                self.assertEqual("one\ntwo\n", self.text())

    def test_unknown_options_are_refused(self):
        r = self.run_ticket(edit_block("a.txt", "two", "three"), "--alow", "a.txt")
        self.assertNotEqual(0, r.returncode)
        self.assertEqual("one\ntwo\n", self.text())

    def test_the_default_model_is_the_approved_one(self):
        self.assertIn('default="qwen4:35b-a3b"', RUNNER.read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
