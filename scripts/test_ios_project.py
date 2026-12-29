"""Checks the Xcode project's structure on any computer, without Xcode.

Usage: python -m unittest discover -s scripts -p "test_ios*.py"
"""
import json, plistlib, re, unittest
from pathlib import Path

IOS = Path(__file__).resolve().parents[1] / "ios"
PROJECT = IOS / "RecallPods.xcodeproj"


class IosProjectTest(unittest.TestCase):
    def project(self): return (PROJECT / "project.pbxproj").read_text(encoding="utf-8")

    def test_the_scheme_is_shared_and_runs_both_test_targets(self):
        scheme = PROJECT / "xcshareddata/xcschemes/RecallPods.xcscheme"
        self.assertTrue(scheme.is_file(), "no shared RecallPods scheme")
        text = scheme.read_text(encoding="utf-8")
        for target in ("RecallPods", "RecallPodsTests", "RecallPodsUITests"):
            self.assertIn(f'BlueprintName = "{target}"', text)

    def test_the_app_uses_the_local_packages(self):
        for package in ("RecallRules", "RecallLibrary"):
            self.assertRegex(self.project(), rf"XCLocalSwiftPackageReference;\s+relativePath = {package};")

    def test_every_object_the_project_mentions_is_defined_once(self):
        text = self.project()
        defined = re.findall(r"^\t\t([0-9A-F]{24}) .*= \{", text, re.M)
        self.assertEqual(len(defined), len(set(defined)))
        self.assertEqual(set(defined), set(re.findall(r"\b[0-9A-F]{24}\b", text)))

    def test_the_minimum_version_is_ios_17_and_no_signing_team_is_committed(self):
        text = self.project()
        self.assertEqual({"17.0"}, set(re.findall(r"IPHONEOS_DEPLOYMENT_TARGET = ([\d.]+);", text)))
        self.assertNotIn("DEVELOPMENT_TEAM", text)

    def test_playback_may_go_on_while_the_phone_is_locked(self):
        self.assertEqual(self.project().count('INFOPLIST_FILE = "RecallPods-Info.plist";'), 2)
        info = plistlib.loads((IOS / "RecallPods-Info.plist").read_bytes())
        self.assertIn("only if you connect one", info.pop("NSLocalNetworkUsageDescription"))  # AI answers, IOS-ADR-014
        self.assertEqual(info.pop("RecallSupportEmail"), "$(RECALL_SUPPORT_EMAIL)")  # reports, IOS-ADR-016
        self.assertEqual(info, {"UIBackgroundModes": ["audio"]})

    def test_reports_go_to_the_address_in_the_privacy_policy(self):
        policy = (IOS.parent / "docs/legal/privacy-policy.md").read_text(encoding="utf-8")
        address = re.search(r"^Contact: (\S+)$", policy, re.M).group(1)
        self.assertEqual([address] * 2, re.findall(r'RECALL_SUPPORT_EMAIL = "([^"]*)";', self.project()))

    def test_text_colours_are_easy_to_read(self):
        """WCAG AA for small text, on every background the app uses, in light and dark."""
        def light(channels):
            r, g, b = (c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4 for c in channels)
            return 0.2126 * r + 0.7152 * g + 0.0722 * b

        def hexes(text): return [int(text[i:i + 2], 16) / 255 for i in (0, 2, 4)]
        # Page, grouped page, and a grey button on them. Dark: page, card, raised card, and a grey button on that.
        backgrounds = {"light": ["FFFFFF", "F2F2F7", "E5E5EA"], "dark": ["000000", "1C1C1E", "2C2C2E", "3A3A3C"]}
        for name in ("AccentColor", "Quiet", "Warning"):
            colours = json.loads((IOS / f"RecallPods/Assets.xcassets/{name}.colorset/Contents.json").read_text(encoding="utf-8"))["colors"]
            self.assertEqual(2, len(colours), name)
            for colour in colours:
                mode = "dark" if "appearances" in colour else "light"
                parts = colour["color"]["components"]
                text = light([int(parts[c], 16) / 255 for c in ("red", "green", "blue")])
                for background in backgrounds[mode]:
                    behind = light(hexes(background))
                    ratio = (max(text, behind) + 0.05) / (min(text, behind) + 0.05)
                    self.assertGreaterEqual(ratio, 4.5, f"{name} on {background}, {mode}")

    def test_headings_notes_and_main_buttons_use_the_readable_colours(self):
        """iOS draws list headings and notes in a pale grey, and white on the pale green of dark mode."""
        for path in sorted((IOS / "RecallPods").glob("*.swift")):
            text = path.read_text(encoding="utf-8")
            with self.subTest(path.name):
                self.assertNotIn('Section("', text)
                for part in re.findall(r"(?:header|footer|description): (?:\{\s*)?Text\(.*?(?=\n\s*[}),])", text, re.S):
                    self.assertIn("Color.quietText", part)
                if path.name != "Readable.swift":
                    self.assertNotIn(".borderedProminent", text)

    def test_the_screens_use_the_readable_colours(self):
        for source in (IOS / "RecallPods").glob("*.swift"):
            self.assertNotRegex(source.read_text(encoding="utf-8"), r"foregroundStyle\(\.(secondary|red)\)|Color\.(red|secondary)\b", source.name)

    def test_ci_still_checks_both_apps_and_the_specs(self):
        ci = (IOS.parent / ".github/workflows/ci.yml").read_text(encoding="utf-8")
        jobs = set(re.findall(r"^  ([\w-]+):$", ci.split("\njobs:\n")[1], re.M))
        self.assertLessEqual({"specs", "android", "ios-rules-linux", "ios-build-mac", "ios-simulator", "ios-small-phone"}, jobs)

    def test_the_library_has_no_screens_and_sample_data_is_debug_only(self):
        sources = list((IOS / "RecallLibrary/Sources/RecallLibrary").rglob("*.swift"))
        self.assertTrue(sources)
        for source in sources:
            self.assertNotRegex(source.read_text(encoding="utf-8"), r"(?m)^\s*import (SwiftUI|UIKit)", source.name)
        sample = (IOS / "RecallPods/SampleLibrary.swift").read_text(encoding="utf-8").strip()
        self.assertTrue(sample.startswith("#if DEBUG\n") and sample.endswith("\n#endif") and sample.count("#if") == 1)

    def test_the_rules_import_nothing(self):
        sources = list((IOS / "RecallRules/Sources").rglob("*.swift"))
        self.assertTrue(sources)
        for source in sources:
            self.assertNotRegex(source.read_text(encoding="utf-8"), r"(?m)^\s*(@\w+ )*import ", source.name)


if __name__ == "__main__":
    unittest.main()
