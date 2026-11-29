"""Write one spec per app exercise into specs/<id>.toml (never overwrites an existing spec).

  .venv/bin/python tools_make_specs.py            # create missing drafts
  .venv/bin/python tools_make_specs.py --force    # rewrite drafts (approved specs are always kept)

A draft carries what the catalog already knows: name, archetype (plan/archetypes.json), target
muscle (catalog primary muscle -> muscle group), equipment (output/equipment-scan.json -> asset ids)
and loop kind. Motion params, camera and grip come from the archetype's defaults until a spec is
tuned and marked status = "approved".
"""
import json
import re
import sys
from pathlib import Path

A = Path("/home/matrix/StudioProjects/RepIo/animation")
CATALOG = A.parent / "composeApp/src/main/java/com/grafizum/repio/data/ExerciseCatalog.kt"
sys.path.insert(0, str(A / "blender"))
from muscles import APP_MUSCLE  # noqa: E402  (numpy only, no Blender)

STILL = {"stretch_static", "hold_static"}
FULL = {"olympic_lift", "swing", "carry_walk", "cardio_locomotion", "yoga_flow", "thruster_combo",
        "floor_core_dynamic"}

rows = re.findall(r'ExerciseCatalogEntry\("([^"]+)", "([^"]+)", "([^"]+)", "([^"]+)"', CATALOG.read_text())
archetype_of = {i: k for k, ids in json.loads((A / "plan/archetypes.json").read_text()).items() for i in ids}
scan = json.loads((A / "output/equipment-scan.json").read_text())["assets"]
lib = re.findall(r'^\s+\("([a-z0-9_]+)", "[^"]+", .*"([^"]+)"\),?$', (A / "blender/equipment.py").read_text(), re.M)
assets_for_key = {}
for aid, key in lib:
    assets_for_key.setdefault(key, []).append(aid)


def pick(key, name):
    """A scan group can hold several assets (cable attachments, calf/plate-loaded machines)."""
    ids = assets_for_key.get(key, [])
    if len(ids) <= 1:
        return ids
    n = name.lower()
    words = {"att_rope": "rope", "att_v_bar": "v-bar", "att_d_handle": "single", "att_ankle_strap": "kickback",
             "calf_raise_seated": "seated", "calf_raise_donkey": "donkey", "glute_drive": "glute",
             "lateral_raise_machine": "lateral", "shrug_machine": "shrug", "att_lat_bar": "pulldown"}
    hit = [i for i in ids if words.get(i, "~") in n]
    default = {"att_straight_bar", "calf_raise_standing"} & set(ids)
    return hit[:1] or sorted(default)[:1] or ids[:1]


def toml_value(v):
    if isinstance(v, str):
        return json.dumps(v)
    if isinstance(v, bool):
        return "true" if v else "false"
    if isinstance(v, list):
        return "[" + ", ".join(toml_value(x) for x in v) + "]"
    return repr(v)


force = "--force" in sys.argv
(A / "specs").mkdir(exist_ok=True)
written = kept = 0
for eid, name, muscle, _cat in rows:
    path = A / "specs" / f"{eid}.toml"
    if path.exists():
        text = path.read_text()
        if not force or 'status = "approved"' in text:
            kept += 1
            continue
    arch = archetype_of.get(eid, "unassigned")
    equip = []
    for key, names in scan.items():
        if name in names and key != "Yoga mat":
            for aid in pick(key, name):
                if aid not in equip:
                    equip.append(aid)
    loop = "still" if arch in STILL else "full" if arch in FULL else "pingpong"
    spec = {"id": eid, "name": name, "archetype": arch, "equipment": equip,
            "muscles": [APP_MUSCLE[muscle]] if muscle in APP_MUSCLE else [], "loop": loop, "status": "draft"}
    path.write_text("".join(f"{k} = {toml_value(v)}\n" for k, v in spec.items()))
    written += 1
print(f"specs: {written} written, {kept} kept, {len(rows)} exercises")
