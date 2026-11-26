#!/usr/bin/env python3
"""Merge the 62 existing + 138 new species into one 200-entry prompt spec.

Usage: merge_all_species.py <out.json> [--originals]

Writes {id: {seed, desc, name}} covering every animal in the final app, plus
overrides for species whose hand-tuned prompt has been visually approved.
"""
import json
import sys
from pathlib import Path

REPO = Path("/home/ron/projects/maxines-world")

# Prompts confirmed against a rendered sticker and approved by Ron.
# Spread-wing pose is applied to butterflies by the generator, so these only
# need the colour tail to be correct.
APPROVED = {}


def main():
    out_path = Path(sys.argv[1]) if len(sys.argv) > 1 else REPO / ".hermes/all_species.json"
    existing = json.loads((REPO / ".hermes/existing_species.json").read_text())
    new = json.loads((REPO / ".hermes/endemic_species.json").read_text())

    overlap = set(existing) & set(new)
    if overlap:
        raise SystemExit(f"id collision between sets: {sorted(overlap)}")

    merged = {}
    merged.update(existing)
    merged.update(new)
    for k, v in APPROVED.items():
        merged[k]["desc"] = v

    out_path.write_text(json.dumps(merged, indent=1, ensure_ascii=False))

    groups = {}
    for sid in merged:
        groups[sid.split("_")[0]] = groups.get(sid.split("_")[0], 0) + 1
    print(f"wrote {len(merged)} species -> {out_path}")
    print(f"  existing {len(existing)} + new {len(new)}")
    print(f"  groups: {dict(sorted(groups.items(), key=lambda kv: -kv[1]))}")
    if len(merged) != 200:
        print(f"WARNING: expected 200, got {len(merged)}")


if __name__ == "__main__":
    main()
