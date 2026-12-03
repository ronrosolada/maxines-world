#!/usr/bin/env python3
"""Write .hermes/endemic_species.json for tools/gen_stickers_batch.py.

Input:  ~/.hermes/cache/scratch/expansion_ready.json  (138 verified entries)
Output: .hermes/endemic_species.json   { id: {seed, desc, name} }

Seeds are derived from the species id so a re-run is byte-stable.
"""
import hashlib
import json
from pathlib import Path

REPO = Path("/home/ron/projects/maxines-world")
SRC = Path("/home/ron/.hermes/cache/scratch/expansion_ready.json")
DST = REPO / ".hermes" / "endemic_species.json"

# Two species whose articles state a defining feature but no colour. The prompt
# below restates only that documented feature (spines / patagium + large eyes).
PROMPT_OVERRIDE = {
    "mammal_philippine_porcupine":
        "Philippine porcupine, a small stout mammal whose back is covered in "
        "banded protective spines",
    "mammal_philippine_flying_lemur":
        "Philippine flying lemur, a mammal with very large round eyes and a wide "
        "gliding membrane stretched between its outstretched limbs",
}

# "Flame-breasted fruit-dove" already exists in the app under the same id
# (hyphenated). Keeping both would make the catalogue 199 unique animals, so the
# new-set row is replaced by this species, which has equally dense morphology
# text and a named island range.
DUPLICATE_OF_EXISTING = {"bird_flame_breasted_fruit_dove"}
REPLACEMENT = {
    "id": "bird_linas_sunbird",
    "name": "Lina's sunbird",
    "gen_desc": "Lina's sunbird, a bird with yellow underparts, olive back, yellow breast",
}


def main():
    rows = json.loads(SRC.read_text())
    kept, dropped = [], []
    for e in rows:
        if e["id"] in DUPLICATE_OF_EXISTING:
            dropped.append(e["id"])
        else:
            kept.append(e)
    if len(kept) != len(rows) - len(DUPLICATE_OF_EXISTING):
        raise SystemExit("duplicate removal did not match expectation")
    kept.append(REPLACEMENT)

    species = {}
    for e in kept:
        h = hashlib.sha256(e["id"].encode()).hexdigest()
        species[e["id"]] = {
            "seed": 70000 + int(h[:6], 16) % 20000,
            "desc": PROMPT_OVERRIDE.get(e["id"], e["gen_desc"]),
            "name": e["name"],
        }
    DST.parent.mkdir(parents=True, exist_ok=True)
    DST.write_text(json.dumps(species, indent=1, ensure_ascii=False))

    bare = [k for k, v in species.items()
            if not any(w in v["desc"] for w in (" with ",))]
    print(f"dropped duplicates: {dropped}  added replacement: {REPLACEMENT['id']}")
    print(f"wrote {len(species)} species -> {DST}")
    print(f"unique seeds: {len({v['seed'] for v in species.values()})}")
    print(f"prompts with no colour/detail: {len(bare)} {bare[:6]}")


if __name__ == "__main__":
    main()
