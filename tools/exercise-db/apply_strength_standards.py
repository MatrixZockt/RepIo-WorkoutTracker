#!/usr/bin/env python3
"""Write the standards-based MAXIMUM into the v5 CSV and the Tier A table.

See strength_standards.py for where every number comes from. This script is the
only writer of `maximum_progression_value` for the rows a standard covers; it
supersedes rebuild_maxima.py (2026-10-08), whose bodyweight multiples were 1RM
figures used as 12-rep working loads.

It is idempotent: re-running it rewrites the same numbers and the same single
`standards_2026-11-11` marker in `source_basis` (older `maxima_2026-10-08`
markers are removed with the number they described).

Rows no standard covers (40 of the 228 kilogram rows: wrist curls, swings,
get-ups, landmine presses, Olympic-style kettlebell work ...) keep the maximum
they were authored with, and are listed when the script runs.

Run from the repository root, then rebuild:
    python3 tools/exercise-db/apply_strength_standards.py
    python3 tools/exercise-db/build_progression.py && python3 tools/exercise-db/emit_progression_kotlin.py
"""

from __future__ import annotations

import csv
import pathlib
import re

import strength_standards as ss

HERE = pathlib.Path(__file__).resolve().parent
V5 = HERE / "data" / "exercise_progression_database_v5.csv"
TIER_A = HERE / "data" / "level_minmax_sources.csv"
MARKER = "standards_2026-11-11"
KG_UNITS = ("kg_total_barbell", "kg_per_dumbbell", "kg_per_kettlebell")


def main() -> int:
    with V5.open(newline="", encoding="utf-8-sig") as fh:
        reader = csv.DictReader(fh)
        fields = list(reader.fieldnames or [])
        rows = list(reader)

    step_by_name: dict[str, float] = {}
    changed = kept = 0
    uncovered: list[str] = []
    for row in rows:
        unit = row["level_1_unit"]
        if unit not in KG_UNITS:
            continue
        floor = float(row["level_1_value"])
        step = float(row["main_level_increment"])
        step_by_name[row["exercise_name"]] = step
        result = ss.working_top(row["exercise_name"], unit, floor, step)
        if result is None:
            uncovered.append(f"{row['exercise_name']} (keeps {row['maximum_progression_value']})")
            continue
        top, source = result
        if f"{top:g}" != row["maximum_progression_value"]:
            changed += 1
        else:
            kept += 1
        row["maximum_progression_value"] = f"{top:g}"
        basis = re.sub(r";?\s*maxima_2026-10-08:[^;]*(\([^)]*\))?", "", row.get("source_basis") or "")
        basis = re.sub(rf";?\s*{MARKER}:.*$", "", basis).strip("; ")
        row["source_basis"] = f"{basis}; {MARKER}: {source}".strip("; ")

    with V5.open("w", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=fields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)

    # Tier A: the sourced table the build enforces. Its kilogram rows take the
    # same number and the same citation, so the two writers cannot disagree.
    with TIER_A.open(newline="", encoding="utf-8-sig") as fh:
        reader = csv.DictReader(fh)
        tfields = list(reader.fieldnames or [])
        trows = list(reader)
    tier_a_changed = 0
    for row in trows:
        unit = row["unit"]
        if unit not in KG_UNITS:
            continue
        step = step_by_name.get(row["name"])
        if step is None:
            continue
        result = ss.working_top(row["name"], unit, float(row["min_value"]), step)
        if result is None:
            continue
        top, source = result
        if f"{top:g}" != row["max_value"]:
            tier_a_changed += 1
        row["max_value"] = f"{top:g}"
        row["max_source"] = source
    with TIER_A.open("w", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=tfields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(trows)

    print(f"v5 rows given a standards maximum: {changed + kept} ({changed} changed)")
    print(f"Tier A rows re-sourced            : {tier_a_changed}")
    print(f"rows no standard covers ({len(uncovered)}), left as authored:")
    for line in uncovered:
        print(f"  {line}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
