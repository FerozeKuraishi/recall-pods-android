"""Breaks one rule per requirement and checks that a unit test notices.

Usage: python scripts/red_checks.py <throwaway worktree> [id ...]

Use a separate worktree, because source files are edited and then restored:
  git worktree add --detach ../recall-red && python scripts/red_checks.py ../recall-red
Prints a Markdown table: the rule, the tests that failed, and whether a failure came from the expected class.
"""
import os, shutil, subprocess, sys
import xml.etree.ElementTree as ET
from pathlib import Path

SRC = "app/src/main/java/app/recall/pods/"
CHECKS = [  # id, what is broken, file, exact text, replacement, test class that must notice
    ("POD-REQ-01", "Download played episodes too", "policy/Retention.kt",
     "!it.downloaded && !it.played && ", "!it.downloaded && ", "RetentionTest"),
    ("POD-REQ-02", "Clean up protected episodes", "policy/Retention.kt",
     "e.downloaded && !e.kept && ", "e.downloaded && ", "RetentionTest"),
    ("POD-REQ-03", "Resume a finished episode at its end", "play/PlaybackRules.kt",
     "if (ended || (durationMs > 0 && positionMs >= durationMs - 5000)) 0L else ", "", "UxHelpersTest"),
    ("POD-REQ-04", "Save an empty summary", "ai/Features.kt",
     "text.trim().ifEmpty { null }", "text.trim()", "AiUtilsTest"),
    ("POD-REQ-05", "Number excerpts from 2", "ai/Features.kt",
     "header(i + 1, t) + x", "header(i + 2, t) + x", "PromptBudgetTest"),
    ("POD-REQ-06", "Switch away from a working model", "ui/ModelActions.kt",
     "!activeReady && downloadedVerified", "downloadedVerified", "ModelActionsTest"),
    ("POD-REQ-07", "Accept a file with the wrong checksum", "feed/Net.kt",
     "val actual = sha256Hex(part)", "val actual = expectedSha256!!", "AiUtilsTest"),
    ("POD-REQ-08", "Treat mobile data as Wi-Fi", "policy/DownloadPolicy.kt",
     "facts.wifi && !facts.cellular && ", "(facts.wifi || facts.cellular) && ", "DownloadAndLogsTest"),
    ("POD-REQ-09", "Send a key to another server", "ai/ServerPolicy.kt",
     "if (keyOrigin != allowed.origin.toString()) throw ServerBlocked(KEY_OTHER_ADDRESS)", "", "ServerPolicyTest"),
    ("POD-REQ-10", "Write free text to the log", "diag/AppLogs.kt",
     'safeCode(event, "invalid_event")', "event", "DownloadAndLogsTest"),
    ("POD-REQ-11", "Count any answer as delivered", "ai/AiReport.kt",
     "if (response.code !in 200..299)", "if (response.code < 0)", "ReportSendTest"),
    ("POD-ADR-002", "Forget which start crashed", "ai/CrashGuard.kt",
     "if (wasCrash) store.setFailedSync(store.getFailed() + crashed)", "", "CrashGuardTest"),
    ("POD-ADR-004", "Reuse a deleted episode's id", "data/Store.kt",
     "maxOf(lastIssued, maxPresent, 0L) + 1", "maxOf(maxPresent, 0L) + 1", "EpisodeIdentityTest"),
]

root = Path(sys.argv[1]).resolve()
wanted = set(sys.argv[2:])
if root == Path(__file__).resolve().parents[1]:
    sys.exit("Use a separate worktree, not the one you are working in.")
results = root / "app/build/test-results/testDebugUnitTest"
gradlew = str(root / ("gradlew.bat" if os.name == "nt" else "gradlew"))


def run_tests():
    """Returns (tests run, names of failed tests, Gradle output)."""
    shutil.rmtree(results, ignore_errors=True)
    p = subprocess.run([gradlew, ":app:testDebugUnitTest", "--console=plain", "-q"], cwd=root,
                       capture_output=True, text=True, encoding="utf-8", errors="replace")
    total, failed = 0, []
    for f in results.glob("*.xml"):
        for case in ET.parse(f).getroot().iter("testcase"):
            total += 1
            if case.find("failure") is not None:
                failed.append((case.get("classname").split(".")[-1], case.get("name")))
    return total, failed, p.stdout + p.stderr


total, failed, out = run_tests()
if not total or failed:
    sys.exit(f"The unchanged code must pass first: {total} run, failed {failed}\n{out[-2000:]}")
print(f"Unchanged code: {total} tests passed.\n", flush=True)
print("| Requirement | Rule broken on purpose | Failed | Tests that noticed |\n| :--- | :--- | ---: | :--- |", flush=True)
bad = 0
for ident, what, rel, old, new, expect in CHECKS:
    if wanted and ident not in wanted:
        continue
    path = root / SRC / rel
    original = path.read_bytes()
    text = original.decode("utf-8")
    if text.count(old) != 1:
        sys.exit(f"{ident}: text to change found {text.count(old)} times in {rel}")
    try:
        path.write_bytes(text.replace(old, new).encode("utf-8"))
        total, failed, out = run_tests()
    finally:
        path.write_bytes(original)
    if not total:
        bad += 1
        print(f"| `{ident}` | {what} | - | DID NOT COMPILE |\n{out[-800:]}", flush=True)
        continue
    noticed = any(c == expect for c, _ in failed)
    bad += not noticed
    names = "<br/>".join(f"`{c}.{n}`" for c, n in sorted(failed)) or "NONE"
    print(f"| `{ident}` | {what} | {len(failed)} | {names} |", flush=True)
sys.exit(1 if bad else 0)
