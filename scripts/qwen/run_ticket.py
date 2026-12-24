"""Asks a local Qwen model to implement a ticket, then applies its answer to a worktree.

Usage: qwencode.py <repo> <brief.md> <out-dir> [--feedback <file>] [--model NAME] -- <context paths...>

Qwen answers with blocks:
  ===FILE <repo-relative path>===        whole new file content          ===END===
  ===EDIT <repo-relative path>===  <<<OLD ... >>>NEW ...                  ===END===
Every OLD must match exactly one place (whitespace at line ends and starts ignored). Nothing is
applied unless every block applies. The full exchange is saved in <out-dir>.
"""
import json, re, sys, time, urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")  # Windows consoles can't print every character Qwen writes

args = sys.argv[1:]
cut = args.index("--")
opts, ctx = args[:cut], args[cut + 1:]
repo, brief, out = Path(opts[0]), Path(opts[1]), Path(opts[2])
feedback = Path(opts[opts.index("--feedback") + 1]) if "--feedback" in opts else None
reuse = Path(opts[opts.index("--answer") + 1]) if "--answer" in opts else None
model = opts[opts.index("--model") + 1] if "--model" in opts else "qwen3.6:27b-coding"
out.mkdir(parents=True, exist_ok=True)

SYSTEM = """You are a senior Kotlin and Android engineer making one small, careful change to an existing app.
Answer ONLY with change blocks, no other prose except an optional short NOTES block at the end.
To replace a whole file:
===FILE path/from/repo/root===
<complete file content>
===END===
To change part of a file (prefer this for big files):
===EDIT path/from/repo/root===
<<<OLD
<exact existing lines, copied character for character, enough to be unique>
>>>NEW
<replacement lines with correct indentation>
===END===
One EDIT block per change; several per file are fine. Never invent code you were not shown: only use
functions, classes and imports that appear in the context or the Kotlin/Android standard library.
Optional at the very end:
===NOTES===
<anything the reviewer must know, such as cases you could not handle>
===END==="""

parts = [brief.read_text(encoding="utf-8")]
for c in ctx:
    p = repo / c
    if p.is_file():
        parts.append(f"\n----- CURRENT FILE {c} -----\n{p.read_text(encoding='utf-8')}")
    else:  # an excerpt file prepared by the reviewer
        q = Path(c)
        parts.append(f"\n----- EXCERPTS ({q.name}) -----\n{q.read_text(encoding='utf-8')}")
if feedback:
    parts.append("\n----- REVIEW OF YOUR PREVIOUS ATTEMPT (fix these; files above are the current state) -----\n"
                 + feedback.read_text(encoding="utf-8"))
prompt = "\n".join(parts)
(out / "prompt.txt").write_text(prompt, encoding="utf-8")

body = {"model": model, "stream": True, "think": False, "keep_alive": "30m",
        "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": prompt}],
        "options": {"num_ctx": 40960, "temperature": 0.15, "num_predict": 16000}}
t0 = time.time()
if reuse:
    answer = reuse.read_text(encoding="utf-8"); res = {}
req = urllib.request.Request("http://127.0.0.1:11434/api/chat", json.dumps(body).encode(), {"Content-Type": "application/json"})
chunks, res = [], {}
if not reuse:
  with urllib.request.urlopen(req, timeout=3600) as r, (out / "answer.partial").open("w", encoding="utf-8") as live:
    for line in r:
        if not line.strip(): continue
        res = json.loads(line)
        piece = res.get("message", {}).get("content", "")
        chunks.append(piece); live.write(piece); live.flush()
  answer = "".join(chunks)
(out / "answer.txt").write_text(answer, encoding="utf-8")
print(f"qwen: {time.time()-t0:.0f}s, prompt {res.get('prompt_eval_count')} tokens, answer {res.get('eval_count')} tokens")

blocks = re.findall(r"===(FILE|EDIT|NOTES) ?([^\n=]*)===\n(.*?)\n===END===", answer, re.S)
if not blocks:
    sys.exit("no change blocks in the answer")
files: dict[Path, str] = {}

def current(path):
    if path not in files:
        files[path] = path.read_text(encoding="utf-8") if path.is_file() else ""
    return files[path]

def norm(s): return [l.strip() for l in s.split("\n")]

problems = []
for kind, rel, text in blocks:
    rel = rel.strip()
    if kind == "NOTES":
        print("NOTES:", text.strip()); continue
    path = repo / rel
    if kind == "FILE":
        files[path] = text.rstrip("\n") + "\n"; continue
    m = re.match(r"<<<OLD\n(.*?)\n>>>NEW\n?(.*)", text, re.S)
    if not m and "--skip-empty" in opts and ">>>NEW" not in text:
        print(f"skipped an EDIT block with no >>>NEW part for {rel}: {text[:80]!r}"); continue
    if not m:
        problems.append(f"{rel}: EDIT block is not in <<<OLD / >>>NEW form"); continue
    old, new = m.group(1), m.group(2)
    src = current(path)
    if src.count(old) == 1:
        files[path] = src.replace(old, new); continue
    lines, want = src.split("\n"), norm(old)
    while want and not want[-1]: want.pop()
    hits = [i for i in range(len(lines) - len(want) + 1) if [l.strip() for l in lines[i:i + len(want)]] == want]
    if len(hits) != 1:
        problems.append(f"{rel}: OLD text found {len(hits)} times:\n{old[:300]}"); continue
    i = hits[0]
    files[path] = "\n".join(lines[:i] + new.split("\n") + lines[i + len(want):])

if problems:
    (out / "apply-problems.txt").write_text("\n\n".join(problems), encoding="utf-8")
    sys.exit("NOT APPLIED:\n" + "\n\n".join(problems))
for path, text in files.items():
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")
    print("wrote", path.relative_to(repo))
