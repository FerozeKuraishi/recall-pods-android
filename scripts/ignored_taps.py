"""Counts taps the UI tests had to repeat, from an exported xcresult manifest. More than one fails (IOS-TD-11).

Usage: python3 scripts/ignored_taps.py build/screenshots/manifest.json
"""
import json, sys

ALLOWED = 1
PREFIX = "Ignored tap - "


def main(path):
    with open(path, encoding="utf-8") as file:
        tests = json.load(file)
    names = [(attachment["suggestedHumanReadableName"], test["testIdentifier"]) for test in tests for attachment in test["attachments"]]
    if not names:
        sys.exit("The results hold no attachments, so ignored taps can't be counted.")
    ignored = [(name.split("_")[0], test) for name, test in names if name.startswith(PREFIX)]
    for name, test in ignored:
        print(f"::warning::{name} in {test}. The cause is still unknown, see IOS-TD-11.")
    print(f"Ignored taps: {len(ignored)}")
    if len(ignored) > ALLOWED:
        sys.exit(f"At most {ALLOWED} is allowed in a run.")


if __name__ == "__main__":
    main(sys.argv[1])
