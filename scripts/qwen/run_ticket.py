"""Asks a local Qwen model to implement a ticket, then applies its answer to a worktree.

Usage: run_ticket.py <repo> <brief.md> <out-dir> [options] -- <context paths...>
  --allow PATH      a file the answer may write; repeat for more. One other path rejects the whole answer
  --dry-run         show the change without writing it
  --answer FILE     replay a saved answer instead of asking the model
  --profile NAME    android (default), common or swift
  --feedback FILE   review notes on the previous attempt
  --engine NAME     ollama (default) or basalt (OpenAI-compatible SSE)
  --url URL         override engine endpoint URL
  --model NAME      default qwen4:35b-a3b
  --skip-empty      ignore EDIT blocks that have no >>>NEW part
Keep <out-dir> outside the repository: it holds the full exchange.

Qwen answers with blocks:
  ===FILE <repo-relative path>===        whole new file content          ===END===
  ===EDIT <repo-relative path>===  <<<OLD ... >>>NEW ...                  ===END===
Every OLD must match exactly one place (whitespace at line ends and starts ignored). Nothing is
applied unless every block applies. The full exchange is saved in <out-dir>.
"""
import argparse, difflib, hashlib, json, re, sys, time, urllib.request
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")

cut = sys.argv.index("--") if "--" in sys.argv else len(sys.argv)
cli = argparse.ArgumentParser(allow_abbrev=False)
cli.add_argument("repo", type=Path)
cli.add_argument("brief", type=Path)
cli.add_argument("out", type=Path)
cli.add_argument("--allow", action="append")
cli.add_argument("--dry-run", action="store_true")
cli.add_argument("--answer", type=Path)
cli.add_argument("--profile", choices=["android", "common", "swift"], default="android")
cli.add_argument("--feedback", type=Path)
cli.add_argument("--engine", choices=["ollama", "basalt"], default="ollama")
cli.add_argument("--url", default=None)
cli.add_argument("--model", default="qwen4:35b-a3b")
cli.add_argument("--skip-empty", action="store_true")
opts, ctx = cli.parse_args(sys.argv[1:cut]), sys.argv[cut + 1:]
repo, brief, out, feedback, reuse, model = opts.repo, opts.brief, opts.out, opts.feedback, opts.answer, opts.model
out.mkdir(parents=True, exist_ok=True)

ROLE, LIBRARY = {
    "android": ("Kotlin and Android engineer", "Kotlin/Android standard library"),
    "common": ("Kotlin engineer writing platform-neutral common code", "Kotlin common standard library"),
    "swift": ("Swift 6 engineer", "Swift standard library, Foundation or XCTest"),
}[opts.profile]
SYSTEM = """You are a senior @ROLE@ making one small, careful change to an existing app.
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
functions, classes and imports that appear in the context or the @LIBRARY@.
Optional at the very end:
===NOTES===
<anything the reviewer must know, such as cases you could not handle>
===END===""".replace("@ROLE@", ROLE).replace("@LIBRARY@", LIBRARY)
(out / "system.txt").write_text(SYSTEM, encoding="utf-8")

def digest(rel):
    p = repo / rel
    return hashlib.sha256(p.read_text(encoding="utf-8").encode()).hexdigest() if p.is_file() else None

# The sources the answer was written against. A replay stops if any of them has changed since.
base = {c: digest(c) for c in [*ctx, *(opts.allow or [])]}
if reuse:
    saved = reuse.with_name("base.json")
    if saved.is_file():
        stale = [c for c, was in json.loads(saved.read_text(encoding="utf-8")).items() if digest(c) != was]
        if stale:
            sys.exit("NOT APPLIED: changed since the answer was written: " + ", ".join(stale))
(out / "base.json").write_text(json.dumps(base, indent=1), encoding="utf-8")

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

t0 = time.time()
if reuse:
    answer = reuse.read_text(encoding="utf-8"); res = {}
    prompt_tokens = eval_tokens = None
else:
    chunks = []
    prompt_tokens = eval_tokens = None
    if opts.engine == "basalt":
        endpoint = opts.url or "http://127.0.0.1:8091/v1/chat/completions"
        body = {
            "model": model,
            "stream": True,
            "reasoning_effort": "none",
            "temperature": 0.15,
            "max_tokens": 16000,
            "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": prompt}],
        }
        req = urllib.request.Request(endpoint, json.dumps(body).encode(), {"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=3600) as r, (out / "answer.partial").open("w", encoding="utf-8") as live:
            for raw in r:
                line = raw.decode("utf-8", errors="replace").strip()
                if not line or line.startswith(":") or not line.startswith("data:"):
                    continue
                payload = line[5:].strip()
                if payload == "[DONE]":
                    break
                ev = json.loads(payload)
                usage = ev.get("usage")
                if isinstance(usage, dict):
                    prompt_tokens = usage.get("prompt_tokens", prompt_tokens)
                    eval_tokens = usage.get("completion_tokens", eval_tokens)
                choices = ev.get("choices") or []
                if choices:
                    piece = (choices[0].get("delta") or {}).get("content") or ""
                    if piece:
                        chunks.append(piece); live.write(piece); live.flush()
    else:
        endpoint = opts.url or "http://127.0.0.1:11434/api/chat"
        body = {"model": model, "stream": True, "think": False, "keep_alive": "30m",
                "messages": [{"role": "system", "content": SYSTEM}, {"role": "user", "content": prompt}],
                "options": {"num_ctx": 40960, "temperature": 0.15, "num_predict": 16000}}
        req = urllib.request.Request(endpoint, json.dumps(body).encode(), {"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=3600) as r, (out / "answer.partial").open("w", encoding="utf-8") as live:
            for line in r:
                if not line.strip(): continue
                res = json.loads(line)
                prompt_tokens = res.get("prompt_eval_count", prompt_tokens)
                eval_tokens = res.get("eval_count", eval_tokens)
                piece = res.get("message", {}).get("content", "")
                chunks.append(piece); live.write(piece); live.flush()
    answer = "".join(chunks)
elapsed = max(time.time() - t0, 1e-6)
(out / "answer.txt").write_text(answer, encoding="utf-8")
rate = f", {eval_tokens / elapsed:.1f} tok/s" if eval_tokens is not None else ""
print(f"qwen ({opts.engine}): {elapsed:.1f}s, prompt {prompt_tokens} tokens, answer {eval_tokens} tokens{rate}")

blocks = re.findall(r"===(FILE|EDIT|NOTES) ?([^\n=]*)===\n(.*?)\n===END===", answer, re.S)
if not blocks:
    sys.exit("no change blocks in the answer")
files: dict[Path, str] = {}

def current(path):
    if path not in files:
        files[path] = path.read_text(encoding="utf-8") if path.is_file() else ""
    return files[path]

def refusal(rel):
    """Why an answer may not write this path, or None."""
    root, target = repo.resolve(), (repo / rel).resolve()
    if not target.is_relative_to(root):
        return "outside the repository"
    if ".git" in (part.lower() for part in target.relative_to(root).parts):
        return "inside .git"
    if opts.allow is not None and target not in [(repo / a).resolve() for a in opts.allow]:
        return "not allowed by this ticket"
    return None

def norm(s): return [l.strip() for l in s.split("\n")]

problems = []
for kind, rel, text in blocks:
    rel = rel.strip()
    if kind == "NOTES":
        print("NOTES:", text.strip()); continue
    if refusal(rel):
        problems.append(f"{rel}: {refusal(rel)}"); continue
    # A marker inside the text means a block was closed wrongly and swallowed the next one.
    if re.search(r"^===(END|FILE|EDIT|NOTES)", text, re.M) or len(re.findall(r"^(?:<<<OLD|>>>NEW)", text, re.M)) > 2:
        problems.append(f"{rel}: a block is not closed with ===END==="); continue
    path = repo / rel
    if kind == "FILE":
        files[path] = text.rstrip("\n") + "\n"; continue
    m = re.match(r"<<<OLD\n(.*?)\n>>>NEW\n?(.*)", text, re.S)
    if not m and opts.skip_empty and ">>>NEW" not in text:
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
if opts.dry_run:
    for path, text in files.items():
        name = path.relative_to(repo).as_posix()
        before = path.read_text(encoding="utf-8") if path.is_file() else ""
        print("".join(difflib.unified_diff(before.splitlines(True), text.splitlines(True), "a/" + name, "b/" + name)))
    sys.exit(0)
for path, text in files.items():
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text, encoding="utf-8", newline="\n")
    print("wrote", path.relative_to(repo))
