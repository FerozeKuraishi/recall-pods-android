"""Checks the Xcode project's structure on any computer, without Xcode.

Usage: python -m unittest discover -s scripts -p "test_ios*.py"
"""
import plistlib, re, unittest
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
