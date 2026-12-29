"""The export can be read without Apple, Google or Recall code (IOS-AC-12.1).

Usage: python -m unittest discover -s scripts -p "test_ios*.py"
"""
import copy, json, sqlite3, unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CONTRACT = json.loads((ROOT / "contracts/v1/library.json").read_text(encoding="utf-8"))


def changed(case):
    document = copy.deepcopy(CONTRACT["document"])
    path = case.get("path") or case.get("remove") or case["duplicate"]
    place = document
    for step in path[:-1]:
        place = place[step]
    if "path" in case:
        place[path[-1]] = case["value"]
    elif "remove" in case:
        del place[path[-1]]
    else:
        place.append(copy.deepcopy(place[path[-1]]))
    return document


class LibraryReaderTest(unittest.TestCase):
    def setUp(self):
        import read_library
        self.reader = read_library
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)

    def restore(self, document):
        self.reader.restore(json.dumps(document), self.db)

    def test_a_restored_library_exports_the_same_document(self):
        self.restore(CONTRACT["document"])
        self.assertEqual(CONTRACT["document"], self.reader.export(self.db))

    def test_order_does_not_matter(self):
        document = copy.deepcopy(CONTRACT["document"])
        document["shows"].reverse()
        document["shows"][1]["episodes"].reverse()
        self.restore(document)
        self.assertEqual(CONTRACT["document"], self.reader.export(self.db))

    def test_large_positions_and_protection_survive(self):
        self.restore(CONTRACT["document"])
        row = self.db.execute("SELECT position_ms, kept FROM episodes WHERE guid='Z-last-in-capitals'").fetchone()
        self.assertEqual((9007199254740993, 1), row)

    def test_unknown_optional_fields_are_ignored(self):
        document = copy.deepcopy(CONTRACT["document"])
        document["later"] = 1
        document["shows"][0]["episodes"][0]["later"] = {}
        del document["shows"][0]["episodes"][0]["summaryModel"]
        self.restore(document)
        self.assertEqual(CONTRACT["document"], self.reader.export(self.db))

    def test_damaged_files_are_refused_and_change_nothing(self):
        self.assertGreater(len(CONTRACT["invalid"]), 15)
        for case in CONTRACT["invalid"]:
            with self.subTest(case["name"]):
                db = sqlite3.connect(":memory:")
                with self.assertRaises(self.reader.BadLibrary):
                    self.reader.restore(json.dumps(changed(case)), db)
                self.assertEqual([], db.execute("SELECT name FROM sqlite_master").fetchall())
                db.close()
        for text in ("", "[]", '{"format": NaN}', '{"format": "recall-pods-library", "format": "recall-pods-library"}'):
            with self.subTest(text), self.assertRaises(self.reader.BadLibrary):
                self.reader.restore(text, self.db)


if __name__ == "__main__":
    unittest.main()
