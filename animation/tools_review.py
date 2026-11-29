"""Manage the review page items (renders/review/manifest.json).

  .venv/bin/python tools_review.py show
  .venv/bin/python tools_review.py next "text of the next-steps box"
  .venv/bin/python tools_review.py add <key> "<title>" "<what to look at>" [--before PATH] [--after PATH] [--clip PATH]
  .venv/bin/python tools_review.py gallery "<title>" id1 id2 ...   # clip grid (male | female previews)
  .venv/bin/python tools_review.py clear            # owner approved: empty the page (files move to renders/review/approved/)
"""
import json
import shutil
import sys
import time
from pathlib import Path

A = Path(__file__).resolve().parent
R = A / "renders/review"
M = R / "manifest.json"


def load():
    return json.loads(M.read_text()) if M.exists() else {"next_steps": "", "items": []}


def save(m):
    R.mkdir(parents=True, exist_ok=True)
    M.write_text(json.dumps(m, indent=2))


cmd = sys.argv[1] if len(sys.argv) > 1 else "show"
m = load()
if cmd == "show":
    print(json.dumps(m, indent=2))
elif cmd == "next":
    m["next_steps"] = sys.argv[2]
    save(m)
elif cmd == "add":
    key, title, note = sys.argv[2:5]
    it = {"key": key, "title": title, "note": note}
    rest = sys.argv[5:]
    for flag in ("--before", "--after", "--clip"):
        if flag in rest:
            it[flag[2:]] = rest[rest.index(flag) + 1]
    m["items"] = [x for x in m["items"] if x.get("key") != key] + [it]
    save(m)
elif cmd == "gallery":                                    # gallery "<title>" id1 id2 ...
    m["gallery_title"] = sys.argv[2]
    m["gallery"] = [{"id": i, "title": i.replace("-", " ").capitalize()} for i in sys.argv[3:]]
    save(m)
elif cmd == "clear":
    dest = R / "approved" / time.strftime("%Y%m%d-%H%M%S")
    dest.mkdir(parents=True, exist_ok=True)
    for p in R.glob("*.png"):
        shutil.move(str(p), dest / p.name)
    (dest / "manifest.json").write_text(json.dumps(m, indent=2))
    save({"next_steps": "", "items": [], "gallery": m.get("gallery", []), "gallery_title": m.get("gallery_title", "Clips")})
    print("cleared ->", dest)
