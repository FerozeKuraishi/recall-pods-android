"""Reads a Recall Pods library export into an empty SQLite file, without Apple, Google or Recall code. Uses no network.

Usage: python3 scripts/read_library.py export.json new-library.db
The format is in specs/ios/data-schema.okf.md, "Portable snapshot".
"""
import json, re, sqlite3, sys
from pathlib import Path
from urllib.parse import urlsplit

TABLES = """
CREATE TABLE settings(name TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE shows(id INTEGER PRIMARY KEY, feed TEXT NOT NULL UNIQUE, title TEXT NOT NULL, keep_latest INTEGER NOT NULL, auto_delete INTEGER NOT NULL);
CREATE TABLE episodes(id INTEGER PRIMARY KEY, show_id INTEGER NOT NULL REFERENCES shows(id), guid TEXT NOT NULL, title TEXT NOT NULL,
  position_ms INTEGER NOT NULL, played INTEGER NOT NULL, played_at_ms INTEGER, kept INTEGER NOT NULL, auto_download_blocked INTEGER NOT NULL,
  summary TEXT, summary_model TEXT, UNIQUE(show_id, guid));
"""
FLAGS = ("wifiOnly", "cleanupEnabled", "deletePlayed", "deleteOutsideLatest", "deleteUnfinished")


class BadLibrary(ValueError):
    """The file isn't a complete version 1 export. The message never quotes the file."""


def take(place, key, check):
    if type(place) is not dict or key not in place or not check(place[key]):
        raise BadLibrary(f"'{key}' is missing or has a wrong value")
    return place[key]


# `type(x) is` and not isinstance, because Python counts True as a number.
def flag(x): return type(x) is bool
def text(x): return type(x) is str
def name(x): return text(x) and x != ""
def items(x): return type(x) is list
def whole(lowest): return lambda x: type(x) is int and lowest <= x < 2**31
def millis(x): return text(x) and re.fullmatch(r"[0-9]{1,19}", x) is not None and int(x) < 2**63
def optional(check): return lambda x: x is None or check(x)


def address(x):
    if not text(x):
        return False
    try:
        parts = urlsplit(x)
        return parts.scheme == "https" and bool(parts.hostname) and "@" not in parts.netloc
    except ValueError:
        return False


def parse(data):
    def once(pairs):
        if len({key for key, _ in pairs}) != len(pairs):
            raise BadLibrary("a name appears twice")
        return dict(pairs)

    def refuse(_):
        raise BadLibrary("not a JSON number")

    try:
        return json.loads(data, object_pairs_hook=once, parse_constant=refuse)
    except (json.JSONDecodeError, RecursionError):
        raise BadLibrary("not a JSON file") from None


def restore(data, db):
    """Checks the whole file first, then fills the empty database `db`, or changes nothing."""
    file = parse(data)
    take(file, "format", lambda x: x == "recall-pods-library")
    take(file, "version", lambda x: type(x) is int and x == 1)
    chosen = take(file, "settings", lambda x: type(x) is dict)
    settings = {key: take(chosen, key, flag) for key in FLAGS}
    settings["playedAfterDays"] = take(chosen, "playedAfterDays", whole(0))
    settings["downloadedBeforeDays"] = take(chosen, "downloadedBeforeDays", optional(whole(0)))
    shows, episodes = [], []
    for show in take(file, "shows", items):
        shows.append((len(shows) + 1, take(show, "feed", address), take(show, "title", text), take(show, "keepLatest", whole(-1)), take(show, "autoDelete", flag)))
        for one in take(show, "episodes", items):
            played_at = take(one, "playedAtMs", optional(millis))
            episodes.append((
                len(episodes) + 1, len(shows), take(one, "guid", name), take(one, "title", text), int(take(one, "positionMs", millis)),
                take(one, "played", flag), None if played_at is None else int(played_at), take(one, "kept", flag),
                take(one, "autoDownloadBlocked", flag), take(one, "summary", optional(text)),
                take(one, "summaryModel", optional(text)) if "summaryModel" in one else None))
    if len({show[1] for show in shows}) != len(shows) or len({(one[1], one[2]) for one in episodes}) != len(episodes):
        raise BadLibrary("a show or episode appears twice")
    db.executescript(TABLES)
    with db:
        db.executemany("INSERT INTO settings VALUES(?,?)", [(key, json.dumps(value)) for key, value in settings.items()])
        db.executemany("INSERT INTO shows VALUES(?,?,?,?,?)", shows)
        db.executemany("INSERT INTO episodes VALUES(?,?,?,?,?,?,?,?,?,?,?)", episodes)


def export(db):
    """The document again, from the database alone. SQLite sorts text by its UTF-8 bytes, as the format asks."""
    def episode(row):
        guid, title, position, played, played_at, kept, blocked, summary, model = row
        return {"guid": guid, "title": title, "positionMs": str(position), "played": bool(played), "playedAtMs": None if played_at is None else str(played_at),
                "kept": bool(kept), "autoDownloadBlocked": bool(blocked), "summary": summary, "summaryModel": model}

    def of(show):
        return [episode(row) for row in db.execute(
            "SELECT guid,title,position_ms,played,played_at_ms,kept,auto_download_blocked,summary,summary_model FROM episodes WHERE show_id=? ORDER BY guid", (show,))]

    return {
        "format": "recall-pods-library", "version": 1,
        "settings": {key: json.loads(value) for key, value in db.execute("SELECT name,value FROM settings")},
        "shows": [{"feed": feed, "title": title, "keepLatest": keep, "autoDelete": bool(auto), "episodes": of(show)}
                  for show, feed, title, keep, auto in db.execute("SELECT id,feed,title,keep_latest,auto_delete FROM shows ORDER BY feed").fetchall()],
    }


def main(source, target):
    if Path(target).exists():
        sys.exit("The new library file already exists. Nothing was changed.")
    data = Path(source).read_text(encoding="utf-8")
    db = sqlite3.connect(target)
    try:
        restore(data, db)
        shows, episodes = (db.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0] for table in ("shows", "episodes"))
    except BadLibrary as problem:
        db.close()
        Path(target).unlink(missing_ok=True)
        sys.exit(f"Not a library this program can read: {problem}.")
    db.close()
    print(f"Restored {shows} shows and {episodes} episodes.")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(*sys.argv[1:])
