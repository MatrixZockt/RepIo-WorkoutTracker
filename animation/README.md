# RepIo exercise animations

Looping 3D exercise clips for the RepIo app, rendered headless in Blender 5.2. Everything for
this work lives in this folder (branch `demo-animation`); nothing here is wired into the app yet.

## Look
"Sandstone" mannequin: warm clay skin `#C9BEAE`, espresso compression shorts `#2C2520`, the
target muscle in RepIo mint `#00BFA5`, warm-charcoal equipment, on RepIo's dark `#121212`.
The faceless head and the body come from Blender Studio's **Human Base Meshes** (CC0).

## Rebuild from scratch
Generated files (`*.blend`, renders, frames) are not in git; these commands recreate them.

```bash
cd animation
# 1. third-party sources (CC0 body/heads, MPFB add-on kept inside blender-user/)
mkdir -p third_party/downloads && cd third_party/downloads
curl -LO https://download.blender.org/demo/asset-bundles/human-base-meshes/human-base-meshes-bundle-v1.4.1.zip
cd .. && mkdir -p hbm && unzip -q downloads/human-base-meshes-bundle-v1.4.1.zip -d hbm && cd ..
python3 -m venv .venv && .venv/bin/pip install pillow numpy scikit-image

export BLENDER_USER_RESOURCES=$PWD/blender-user      # keeps add-ons/config inside this folder
# 2. character (~25 s) and equipment library (~4 min)
blender -b --python blender/build_character.py
CHARACTER=female blender -b --python blender/build_character.py   # same skeleton, sports top
blender -b --python blender/build_equipment.py
# 3. exercises: render + package + check (one Blender start per batch)
.venv/bin/python tools_batch.py --approved                 # every approved spec
.venv/bin/python tools_batch.py --archetype curl           # one movement family
.venv/bin/python tools_batch.py bench-press --character female
```

## How an exercise is made
Every app exercise has a spec, `specs/<catalog-id>.toml`: name, archetype (base movement),
equipment, target muscles, loop kind (`pingpong` 21 rendered frames played forward and back,
`full` for asymmetric moves, `still` for holds and stretches), plus optional `camera`, `params`
and `render` overrides. A `[params.female]` (or `[camera.female]`) table overrides values for
one character only, e.g. a lower lat-pulldown top for her shorter arms. `tools_make_specs.py` writes a `draft` for every catalog entry; a spec
becomes `approved` once its clip has been reviewed. The motion itself lives in
`blender/archetypes/<archetype>.py` (`build(spec, rig)` and `pose(state, a)`), shared by every
exercise of that family; `blender/render_exercise.py` renders any spec for either character.
Clips land in `output/<character>/<id>/` and every batch adds a row per clip to `output/qa.csv`
(loop seam, cropped at the frame edge, hand more than 5 mm off its bar, size, render time).

Renders run on the graphics card (OptiX) by default; `RENDER_DEVICE=CPU` only as a fallback.

## Layout
| Path | What |
|---|---|
| `blender/build_character.py` | mannequin: CC0 body, faceless head, skeleton from the mesh's joint seams, shorts, muscle masks |
| `blender/landmarks.py` | male <-> female mapping from the shared face-set seams (female skeleton, muscle outlines) |
| `blender/hand_lab.py` | hand on a bar in isolation, for tuning grips by eye |
| `blender/muscles.py` | anatomical highlights for the app's 18 muscle groups (`m_<group>` attributes) |
| `blender/pose.py` | posing helpers (local rotations, aim, finger grip) |
| `blender/equipment.py`, `build_equipment.py` | 70 equipment assets from one parts kit |
| `specs/` | one spec per app exercise (601) |
| `blender/archetypes/` | base movements: curl, press_horizontal, squat, pulldown, push_up so far |
| `blender/exlib.py` | shared machinery: IK limbs, palm-supported bar grips, finger contact fit, timing |
| `blender/render_exercise.py`, `tools_batch.py` | generic renderer and batch runner with QA |
| `tools_make_specs.py` | draft specs from the app catalog |
| `blender/style.py` | palette, lights, camera, render settings |
| `tools_package.py` | frames -> webm (alpha) / mp4 / webp, contact sheet, loop-seam check |
| `output/` | deliverables and review sheets |
| `reference/` | RepDB study frames - local only, never committed |
