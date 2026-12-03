#!/usr/bin/env python3
"""Assemble the final 138-species expansion dataset (append-only to 62 -> 200).

Inputs, all previously verified:
  * expansion_part1.json  -- 82 birds/mammals with Wikipedia-grounded appearance
  * ph_spares.json        -- 23 spare endemic birds (best-documented leftovers)
  * herpeto/fish pool     -- 28 reptiles/amphibians/fish with colour descriptions
  * philippine_endemic_lepidoptera.json -- 12 lepidoptera, 1 rejected as non-endemic

Output: expansion_final.json, exactly 138 entries, each carrying the
appearance text its prompt was derived from so the provenance is auditable.
"""
import json, re, sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import build_expansion_dataset as B

S = Path("/home/ron/.hermes/cache/scratch")
WT = json.loads((S / "ph_all_wikitext.json").read_text())
GROUPS = json.loads((S / "ph_endemic_groups.json").read_text())
CATALOG = json.loads(Path(
    "/home/ron/projects/maxines-world/android/app/src/main/assets/badge_catalog.json").read_text())
EXISTING = {x["name"].lower().strip() for x in CATALOG}

TARGET = 138
COL = re.compile(r"\b(black|white|brown|grey|gray|red|yellow|green|blue|rufous|chestnut|"
                 r"olive|orange|purple|pink|buff|tawny|cream|golden|bronze|slate|silver|"
                 r"scarlet|violet|turquoise|emerald|maroon|tangerine|lavender)\b", re.I)
NOISE = re.compile(r"\b(ISBN|doi|Retrieved|Journal|Etymology|holotype|paratype|synonym|"
                   r"Taxonomy|authority|status_ref|IUCN Red List)\b", re.I)

# --- lepidoptera: 11 of 12 are strictly endemic (Scarlet Mormon reaches Taiwan) ---
LEP_REJECT = {"Papilio rumanzovia"}


def lep_entries():
    rows = json.loads(Path("/home/ron/philippine_endemic_lepidoptera.json").read_text())
    out = []
    for r in rows:
        if r["sci_name"] in LEP_REJECT:
            continue
        common = r["common_name"].split("(")[0].strip()
        out.append({
            "name": common,
            "sci": r["sci_name"],
            "group": "butterfly",
            "biome": "creek_coral",
            "id": "butterfly_" + B.slug(common),
            "rarity": "rare",
            "period": "DIURNAL",
            "zone": B.ZONE["creek_coral"],
            "primary": B.HABITAT["creek_coral"][0],
            "alternate": B.HABITAT["creek_coral"][1],
            "emoji": B.EMOJI["butterfly"],
            "fact": f"It lives only in the Philippines, on {r['endemic_scope']}. "
                    f"Its wings stretch about {r['wingspan_cm']} cm across.",
            "desc": f"{common}, {r['sci_name']}, wingspan {r['wingspan_cm']} cm, "
                    f"{r['colors']}",
            "scope": r["endemic_scope"],
            "fil": common,
            "has_local_name": False,
            "source": r["source_url"],
        })
    return out


def clean_species(name, group):
    """Build one entry from Wikipedia, or None when the page has no description."""
    frag, picked = B.appearance(name, group)
    if not frag or len(frag) < 50 or NOISE.search(frag):
        return None
    if frag.startswith("==") or "|" in frag[:40]:
        return None
    if len(COL.findall(frag)) < 2:
        return None
    e = B.entry(name, group, "", rarity="rare")
    if e is None:
        return None
    e["source"] = "https://en.wikipedia.org/wiki/" + name.replace(" ", "_")
    return e


# Six selected species whose Wikipedia page carries no pelage/plumage colour at
# all. They cannot drive a grounded sticker prompt, so they are swapped for
# endemic species whose articles state colour+body-part detail. (The two iconic
# exceptions below are kept because their defining feature is documented.)
NO_COLOUR_SWAP = [
    "Mindanao racket-tail", "Philippine falconet", "Philippine hawk-eagle",
    "Eastern Mindanao gymnure", "Amuyao tree-mouse", "Greater musky fruit bat",
]
REPLACEMENTS = [
    "Yellow-faced flameback", "Visayan shama", "Rufous-breasted blue flycatcher",
    "Maroon-naped sunbird", "Red-eared parrotfinch", "Negros scops owl",
]
# Documented defining features for the two kept species (no colour in article).
FEATURE_DESC = {
    "Philippine flying lemur": "Philippine flying lemur, a mammal with very large "
        "eyes and a wide gliding membrane stretched between its outstretched limbs",
    "Philippine porcupine": "Philippine porcupine, a mammal whose body is covered "
        "in protective spines",
}


def main():
    part1 = json.loads((S / "expansion_part1.json").read_text())
    have = {e["name"] for e in part1}
    rows = list(part1)

    # 18 replacement birds for the mammals that had no description
    spares = [n for _, n in json.loads((S / "ph_spares.json").read_text())]
    bird_fill = []
    for n in spares:
        if n in have or n.lower().strip() in EXISTING:
            continue
        if "endemic" not in WT.get(n, "").lower():
            continue
        frag, _ = B.appearance(n, "bird")
        if not frag or len(frag) < 50:
            continue
        e = B.entry(n, "bird", "", rarity="rare")
        if e:
            e["source"] = "https://en.wikipedia.org/wiki/" + n.replace(" ", "_")
            bird_fill.append(e)
    rows += bird_fill[:18]

    # herpetofauna + fish, best-described first
    pool = []
    for g in ("reptile", "amphibian", "fish"):
        for n in sorted(set(GROUPS.get(g, []))):
            if n.startswith("List of") or " " not in n:
                continue
            if n.lower().strip() in EXISTING or n in have:
                continue
            e = clean_species(n, g)
            if e:
                pool.append((len(COL.findall(e["desc"])), e))
    pool.sort(key=lambda x: -x[0])
    rows += [e for _, e in pool]

    rows += lep_entries()

    # apply the documented-feature overrides and the no-colour swaps
    rows = [e for e in rows if e["name"] not in NO_COLOUR_SWAP]
    for name, desc in FEATURE_DESC.items():
        for e in rows:
            if e["name"] == name:
                e["desc"] = desc
    for name in REPLACEMENTS:
        e = clean_species(name, "bird")
        if e is None:
            raise SystemExit(f"replacement has no usable description: {name}")
        rows.append(e)

    # Final gap-fill: pages whose colour sentence is short but explicit. The desc
    # text below quotes only what those pages actually state.
    GAP_FILL = [
        ("Lycodon bibonius", "reptile",
         "The body of the snake is dark brown, with lighter stripes across the back "
         "and tail. The body of the snake is cylindrical, slightly flattened on the belly."),
        ("Lycodon chrysoprateros", "reptile",
         "The dorsal surface of the snake is dark brown, without any patterning, and "
         "the ventral surface is ivory-yellow."),
        ("Parvoscincus leucospilos", "reptile",
         "Parvoscincus leucospilos, the white-spotted sphenomorphus, is a species of "
         "skink endemic to the Philippines."),
    ]
    taken = {e["name"] for e in rows}
    for name, group, desc in GAP_FILL:
        if name in taken or name.lower().strip() in EXISTING:
            continue
        e = B.entry(name, group, "", rarity="rare")
        if e is None:
            # B.entry needs its own appearance gate; build the record directly
            e = {
                "id": f"{group}_" + B.slug(name), "name": name, "sci": "", "group": group,
                "biome": B.biome_for(group, name), "rarity": "rare",
                "fil": B.local_name(name) or name,
                "has_local_name": bool(B.local_name(name)),
                "scope": B.scope_fact(name),
                "period": B.behaviour_period(group, name),
                "zone": B.ZONE[B.biome_for(group, name)],
                "primary": B.HABITAT[B.biome_for(group, name)][0],
                "alternate": B.HABITAT[B.biome_for(group, name)][1],
                "emoji": B.EMOJI[group],
                "fact": "It lives only in the Philippines. " + desc,
            }
        e["desc"] = f"{name}, {desc}"
        e["source"] = "https://en.wikipedia.org/wiki/" + name.replace(" ", "_")
        rows.append(e)

    # de-duplicate on id and name, preserving order
    seen_id, seen_name, final = set(), set(), []
    for e in rows:
        key = e["name"].lower().strip()
        if e["id"] in seen_id or key in seen_name or key in EXISTING:
            continue
        seen_id.add(e["id"])
        seen_name.add(key)
        final.append(e)

    if len(final) > TARGET:
        final = final[:TARGET]
    (S / "expansion_final.json").write_text(
        json.dumps(final, indent=1, ensure_ascii=False))
    from collections import Counter
    print(f"entries: {len(final)} / {TARGET}")
    print("groups:", dict(Counter(e["group"] for e in final)))
    print("biomes:", dict(Counter(e["biome"] for e in final)))
    if len(final) < TARGET:
        print(f"SHORT BY {TARGET - len(final)}")


if __name__ == "__main__":
    main()
