"""Render, package and check a batch of exercises in one Blender start (GPU).

  .venv/bin/python tools_batch.py bench-press squat          # by id
  .venv/bin/python tools_batch.py --archetype curl           # a whole movement family
  .venv/bin/python tools_batch.py --approved                 # every approved spec
  options: --character female, --dry (list what would render)

Specs whose archetype has no motion module yet are skipped and listed. Results go to
output/<character>/<id>/ and one row per clip to output/qa.csv (frames, sizes, render time,
loop seam, cropped at the frame edge, hand off its bar > 5 mm -> PASS/CHECK).
"""
import argparse
import csv
import json
import os
import re
import subprocess
import time
import tomllib
from pathlib import Path

A = Path("/home/matrix/StudioProjects/RepIo/animation")
ap = argparse.ArgumentParser()
ap.add_argument("ids", nargs="*")
ap.add_argument("--archetype")
ap.add_argument("--approved", action="store_true")
ap.add_argument("--character", default="male")
ap.add_argument("--dry", action="store_true")
args = ap.parse_args()

specs = {p.stem: tomllib.loads(p.read_text()) for p in sorted((A / "specs").glob("*.toml"))}
pick = [s for i, s in specs.items()
        if (i in args.ids) or (args.archetype and s["archetype"] == args.archetype)
        or (args.approved and s.get("status") == "approved")]
have = {p.stem for p in (A / "blender/archetypes").glob("*.py") if p.stem != "__init__"}
todo = [s for s in pick if s["archetype"] in have]
skipped = [s["id"] for s in pick if s["archetype"] not in have]
print(f"{len(todo)} to render, {len(skipped)} without a motion yet" + (f": {', '.join(skipped[:12])}" if skipped else ""))
if args.dry or not todo:
    raise SystemExit

env = {**os.environ, "BLENDER_USER_RESOURCES": str(A / "blender-user"), "CHARACTER": args.character, "MODE": "anim"}
t0 = time.time()
subprocess.run(["blender", "-b", "--python", str(A / "blender/render_exercise.py"), "--",
                *[str(A / "specs" / f"{s['id']}.toml") for s in todo]], env=env, check=True,
               stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

rows = []
for s in todo:
    slug = f"{args.character}/{s['id']}"
    meta = json.loads((A / "output" / slug / "render.json").read_text())
    if meta.get("skipped"):                                 # glitch found BEFORE rendering: nothing was rendered
        rows.append({"id": s["id"], "character": args.character, "archetype": s["archetype"], "loop": meta["loop"],
                     "frames_rendered": 0, "render_s": meta["seconds"], "clip_kb": 0, "webp_kb": 0, "seam_ok": False,
                     "cropped": False, "reach_mm": 0, "clip_mm": 0, "joint_deg": 0, "joint_where": "",
                     "torso_mm": 0, "torso_where": "", "glitches": meta["glitches"],
                     "glitch_where": meta["glitch_pre"][0]["what"], "qa": "GLITCH"})
        print(f"GLITCH {s['id']:<40} not rendered: {meta['glitch_pre'][0]['what']}")
        continue
    rep = subprocess.run([str(A / ".venv/bin/python"), str(A / "tools_package.py"), slug],
                         env={**os.environ, "FPS": str(meta["fps"])}, capture_output=True, text=True, check=True).stdout
    num = lambda pat: float(re.search(pat, rep).group(1))
    seam_ok = "seam ok: True" in rep or meta["loop"] == "still"
    cropped = "cropped at frame edge: True" in rep
    reach_ok = meta.get("reach_mm", 0) <= 5.0          # every hand really holds its bar
    clip_ok = meta.get("clip_mm", 0) <= 8.0            # no load passes through the body
    joint_ok = meta.get("joint_deg", 0) <= 2.0         # every joint inside its human range
    torso_ok = meta.get("torso_mm", 0) <= 12.0         # limbs don't reshape the torso
    self_ok = meta.get("self_mm", 0) <= 12.0           # no body part inside another (hitbox)
    rows.append({"id": s["id"], "character": args.character, "archetype": s["archetype"], "loop": meta["loop"],
                 "frames_rendered": meta["frames"], "render_s": meta["seconds"],
                 "clip_kb": num(r"clip\.mp4 ([\d.]+) KB"), "webp_kb": num(r"clip\.webp ([\d.]+) KB"),
                 "seam_ok": seam_ok, "cropped": cropped, "reach_mm": meta.get("reach_mm", 0),
                 "clip_mm": meta.get("clip_mm", 0),
                 "joint_deg": meta.get("joint_deg", 0), "joint_where": meta.get("joint_where", ""),
                 "torso_mm": meta.get("torso_mm", 0), "torso_where": meta.get("torso_where", ""),
                 "self_mm": meta.get("self_mm", 0), "self_where": meta.get("self_where", ""),
                 "glitches": meta.get("glitches", 0),
                 "glitch_where": (meta.get("glitch_post") or [{"what": ""}])[0]["what"],
                 "qa": ("GLITCH" if meta.get("glitches", 0) else
                        "PASS" if seam_ok and not cropped and reach_ok and clip_ok and joint_ok and torso_ok and self_ok else "CHECK")})
    if rows[-1]["qa"] != "PASS":                        # never leave a broken clip lying around
        for f in ("clip.mp4", "clip.webp", "poster.webp", "preview.mp4", "contact-sheet.png"):
            (A / "output" / slug / f).unlink(missing_ok=True)
    print(f"{rows[-1]['qa']:5} {s['id']:<40} {meta['seconds']:>6}s  {rows[-1]['clip_kb']:>6} KB")

qa = A / "output/qa.csv"
old = [r for r in csv.DictReader(qa.open())] if qa.exists() else []
keep = [r for r in old if (r["id"], r["character"]) not in {(r2["id"], r2["character"]) for r2 in rows}]
with qa.open("w", newline="") as f:
    names = list(rows[0])
    for r in keep + rows:
        names += [k for k in r if k not in names]
    w = csv.DictWriter(f, fieldnames=names, restval="")
    w.writeheader()
    w.writerows(keep + rows)
print(f"done in {time.time() - t0:.0f}s - {sum(r['qa'] == 'PASS' for r in rows)}/{len(rows)} PASS -> output/qa.csv")
