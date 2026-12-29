"""Checks what a signed iPhone build needs, on any computer (IOS-ADR-018).

Usage: python -m unittest discover -s scripts -p "test_ios*.py"
"""
import json, plistlib, re, struct, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "ios/RecallPods"
WORKFLOWS = ROOT / ".github/workflows"

# System APIs that Apple wants a reason for, and how they look in Swift.
RESTRICTED = {
    "NSPrivacyAccessedAPICategoryFileTimestamp": r"modificationDate|creationDate|contentModificationDate|\bf?l?stat(at)?\(|getattrlist",
    "NSPrivacyAccessedAPICategoryUserDefaults": r"UserDefaults|AppStorage|SceneStorage",
    "NSPrivacyAccessedAPICategoryDiskSpace": r"volumeAvailableCapacity|volumeTotalCapacity|systemFreeSize|systemSize|statv?fs",
    "NSPrivacyAccessedAPICategorySystemBootTime": r"systemUptime|mach_absolute_time",
    "NSPrivacyAccessedAPICategoryActiveKeyboards": r"activeInputModes",
}


class IosReleaseTest(unittest.TestCase):
    def test_the_app_has_one_opaque_icon(self):
        folder = APP / "Assets.xcassets/AppIcon.appiconset"
        images = json.loads((folder / "Contents.json").read_text(encoding="utf-8"))["images"]
        self.assertEqual([(i["idiom"], i["platform"], i["size"]) for i in images], [("universal", "ios", "1024x1024")])
        data = (folder / images[0]["filename"]).read_bytes()
        width, height, depth, kind = struct.unpack(">IIBB", data[16:26])
        self.assertEqual((width, height, depth, kind), (1024, 1024, 8, 2), "Apple refuses an icon with transparency")
        self.assertNotIn(b"tRNS", data)
        project = (ROOT / "ios/RecallPods.xcodeproj/project.pbxproj").read_text(encoding="utf-8")
        self.assertEqual(project.count("ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon;"), 2)

    def test_the_privacy_file_names_exactly_the_restricted_apis_that_we_use(self):
        privacy = plistlib.loads((APP / "PrivacyInfo.xcprivacy").read_bytes())
        self.assertIs(privacy["NSPrivacyTracking"], False)
        self.assertEqual((privacy["NSPrivacyTrackingDomains"], privacy["NSPrivacyCollectedDataTypes"]), ([], []))
        named = {a["NSPrivacyAccessedAPIType"]: a["NSPrivacyAccessedAPITypeReasons"] for a in privacy["NSPrivacyAccessedAPITypes"]}
        code = "\n".join(p.read_text(encoding="utf-8") for f in (APP, ROOT / "ios/RecallLibrary/Sources", ROOT / "ios/RecallRules/Sources")
                         for p in f.rglob("*.swift"))
        self.assertEqual(set(named), {name for name, look in RESTRICTED.items() if re.search(look, code)})
        self.assertEqual(named["NSPrivacyAccessedAPICategoryFileTimestamp"], ["C617.1"])  # files in the app's own folder

    def test_ci_finds_the_icon_and_the_privacy_file_in_the_built_app(self):
        ci = (WORKFLOWS / "ci.yml").read_text(encoding="utf-8")
        self.assertIn("RecallPods.app/PrivacyInfo.xcprivacy", ci)
        self.assertIn("CFBundleIcons", ci)

    def test_signing_starts_by_hand_on_main_and_is_off_by_default(self):
        text = (WORKFLOWS / "ios-release.yml").read_text(encoding="utf-8")
        triggers = re.search(r"^on:\n((?:  .*\n)+)", text, re.M).group(1)
        self.assertEqual(re.findall(r"^  (\w+):", triggers, re.M), ["workflow_dispatch"])
        self.assertRegex(triggers, r"upload:\n(?: {8}.*\n)*? {8}default: false\n")
        jobs = text.split("\njobs:\n")[1]
        self.assertEqual(len(re.findall(r"^  [\w-]+:$", jobs, re.M)), 1)
        self.assertIn("if: vars.IOS_SIGNING == 'on' && github.ref == 'refs/heads/main'\n", jobs)
        self.assertIn("    environment: ios-release\n", jobs)
        self.assertRegex(text, r"\npermissions:\n  contents: read\n")

    def test_signing_leaks_nothing(self):
        text = (WORKFLOWS / "ios-release.yml").read_text(encoding="utf-8")
        for line in text.splitlines():
            if "secrets." in line:  # only as an environment value, never inside a command
                self.assertRegex(line, r"^ {10}[A-Z_]+: \$\{\{ secrets\.IOS_[A-Z_]+ \}\}$")
        self.assertNotIn("upload-artifact", text)
        self.assertNotIn("actions/cache", text)
        self.assertNotIn("set -x", text)
        self.assertNotIn("inputs.", "".join(re.findall(r"run: \|\n((?: {10}.*\n|\n)+)", text)))
        for use in re.findall(r"uses: (\S+)", text):
            self.assertRegex(use, r"@[0-9a-f]{40}$", "a tag can be moved to other code")
        for other in WORKFLOWS.glob("*.yml"):
            if other.name != "ios-release.yml":
                self.assertNotIn("secrets.IOS_", other.read_text(encoding="utf-8"), other.name)


if __name__ == "__main__":
    unittest.main()
