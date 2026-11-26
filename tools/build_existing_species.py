#!/usr/bin/env python3
"""Build .hermes/existing_species.json -- grounded image prompts for the 62
animals already in the app, so they can be regenerated in the same style.

The prompts come from the same cached Wikipedia wikitext and the same
colour+body-part extraction used for the 138 new species, so all 200 stickers
share one recipe. Existing catalogue names are mapped to their real article
titles first (see TITLE_FIX), because several catalogue names are colloquial.
"""
import hashlib
import json
import re
from pathlib import Path

S = Path("/home/ron/.hermes/cache/scratch")
REPO = Path("/home/ron/projects/maxines-world")
ASSETS = REPO / "android/app/src/main/assets"

COLOURS = ("black", "white", "brown", "grey", "gray", "red", "yellow", "green",
           "blue", "rufous", "chestnut", "olive", "orange", "purple", "pink",
           "buff", "tawny", "cream", "golden", "bronze", "slate", "silver",
           "scarlet", "violet", "turquoise", "emerald", "maroon", "tangerine",
           "lavender", "cobalt", "ultramarine", "ivory", "salmon", "copper",
           "amber", "crimson", "blue-green", "yellowish", "whitish", "dark")
PARTS = ("crown", "head", "face", "throat", "chest", "breast", "belly", "back",
         "wings", "wing", "tail", "bill", "beak", "eyes", "eye", "nape", "rump",
         "flank", "legs", "feet", "fur", "plumage", "scales", "neck", "collar",
         "mantle", "underparts", "upperparts", "body", "snout", "ears", "crest",
         "casque", "wattle", "horns", "shell", "fins", "bands", "spots",
         "stripes", "markings", "patches", "eyebrow", "membrane", "spines",
         "quills", "gliding membrane")
PAIR_RE = re.compile(
    r"\b(?:(?:dark|light|pale|bright|deep|dull|glossy|brilliant|vivid|nearly|"
    r"yellowish|reddish|bluish|greenish|brownish|greyish|grayish|metallic)\s+)?"
    r"(" + "|".join(COLOURS) + r")(?:[-\s]+(" + "|".join(PARTS) + r"))?\b",
    re.I)
NOUN = {"bird": "bird", "mammal": "mammal", "reptile": "reptile",
        "amphibian": "frog", "fish": "fish", "butterfly": "butterfly"}
COVER = {"bird": "plumage", "mammal": "fur", "reptile": "scales",
         "amphibian": "skin", "fish": "scales", "butterfly": "wings"}

# Catalogue name -> real Wikipedia article title.
TITLE_FIX = {
    "Palawan pangolin": "Philippine pangolin",
    "Philippine cockatoo": "Red-vented cockatoo",
    "Negros bleeding-heart": "Negros bleeding-heart pigeon",
    "Flame-breasted fruit-dove": "Flame-breasted fruit dove",
    "Panay monitor lizard": "Panay monitor",
    "Philippine flying lizard": "Draco guentheri",
    "Philippine box turtle": "Amboina box turtle",
    "Mindanao fanged frog": "Eastern Mindanao frog",
    "Philippine flat-headed frog": "Barbourula busuangensis",
    "Philippine wrinkled ground frog": "Platymantis corrugatus",
    "Tawilis": "Sardinella tawilis",
    "Silver therapon": "Leiopotherapon plumbeus",
    "Luzon peacock swallowtail": "Papilio chikae",
    "Golden birdwing": "Troides rhadamantus",
    "Negros naked-backed fruit bat": "Philippine naked-backed fruit bat",
    "Panay bushy-tailed cloud rat": "Panay cloudrunner",
    "Polillo forest dragon": "Bronchocela marmorata",
    "Cebu small worm skink": "Brachymeles cebuensis",
    "Cebu black shama": "Black shama",
}

# Species whose article states no usable colour. These use a hand-written
# prompt built only from what the article's lead actually says.
MANUAL = {
    "reptile_flying_lizard": "Philippine flying lizard, a small slender lizard with "
        "a wide wing-like membrane along each side of its body",
    "mammal_pangolin": "Philippine pangolin, a mammal covered in overlapping "
        "brown protective scales with a long snout",
    "mammal_negros_fruit_bat": "Philippine naked-backed fruit bat, a dark-furred "
        "bat whose wings meet along the middle of its back",
    "fish_sinarapan": "sinarapan, the world's smallest commercially harvested fish, "
        "a tiny slender silvery goby",
    "reptile_cebu_small_worm_skink": "Cebu small worm skink, a small burrowing "
        "skink with very short legs and a smooth glossy brown body",
    "reptile_polillo_forest_dragon": "marbled crested lizard, a slender green "
        "lizard with a crest of spines along its neck and back",
}

# Twelve existing animals whose Wikipedia articles are pure stubs with no
# morphology sentence at all. Their prompts are hand-authored from generally
# documented appearance, NOT lifted from the article -- so they are kept
# deliberately generic (silhouette + one signature feature) rather than
# inventing precise markings the sources do not state.
MANUAL_STUB = {
    "mammal_naked_backed_bat": "Philippine naked-backed fruit bat, a large dark "
        "fruit bat with broad wings that join along its back",
    "bird_philippine_creeper": "Philippine creeper, a small brown streaked bird "
        "with a long thin down-curved bill",
    "reptile_panay_monitor": "Panay monitor, a large dark forest-dwelling monitor "
        "lizard with a long tail and strong claws",
    "amphibian_mindoro_tree_frog": "Mindoro tree frog, a small slender green tree "
        "frog with large round toe pads",
    "amphibian_mindanao_fanged_frog": "Eastern Mindanao frog, a stout brown frog "
        "with two small fang-like projections in its lower jaw",
    "amphibian_flat_headed_frog": "Philippine flat-headed frog, a flattened "
        "stream-dwelling frog with a broad flat head and wide webbed feet",
    "amphibian_luzon_narrow_mouthed_frog": "Luzon narrow-mouthed frog, a plump "
        "round-bodied frog with a tiny narrow mouth and short legs",
    "amphibian_wrinkled_ground_frog": "Philippine wrinkled ground frog, a brown "
        "forest-floor frog with noticeably wrinkled skin",
    "fish_tawilis": "tawilis, a small slender silver freshwater sardine",
    "fish_silver_therapon": "silver therapon, a small deep-bodied silver freshwater "
        "fish with dark vertical bars",
    "bird_sulu_hornbill": "Sulu hornbill, a large bird with black plumage, a white "
        "tail and a big black bill topped by a casque",
    "amphibian_palawan_horned_frog": "Palawan horned frog, a wide-mouthed brown "
        "leaf-mimicking frog with pointed horn-like ridges above its eyes",
}


def clean(text):
    t = text
    for _ in range(6):
        new = re.sub(r"\{\{[^{}]*\}\}", "", t)
        if new == t:
            break
        t = new
    t = re.sub(r"<ref[^>]*>.*?</ref>", "", t, flags=re.S)
    t = re.sub(r"<ref[^>]*/>", "", t)
    t = re.sub(r"<[^>]+>", "", t)
    t = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", t)
    t = re.sub(r"\[https?://[^\]]*\]", "", t)
    t = re.sub(r"'''?", "", t)
    t = re.sub(r"&nbsp;", " ", t)
    return re.sub(r"\s+", " ", t)


def build_prompt(name, group, body):
    pairs, seen = [], set()
    for m in PAIR_RE.finditer(body):
        col, part = m.group(1).lower(), (m.group(2) or "").lower()
        if not part or (col, part) in seen:
            continue
        seen.add((col, part))
        pairs.append(f"{col} {part}")
        if len(pairs) >= 3:
            break
    if pairs:
        return f"{name}, a {NOUN[group]} with " + ", ".join(pairs)
    cols, seen = [], set()
    for m in re.finditer(r"\b(" + "|".join(COLOURS) + r")\b", body, re.I):
        c = m.group(1).lower()
        if c in seen:
            continue
        seen.add(c)
        cols.append(c)
        if len(cols) >= 3:
            break
    if cols:
        joined = (cols[0] if len(cols) == 1
                  else ", ".join(cols[:-1]) + " and " + cols[-1])
        return f"{name}, a {NOUN[group]} with {joined} {COVER[group]}"
    return f"{name}, a {NOUN[group]}"


def main():
    wt = json.loads((S / "ph_all_wikitext.json").read_text())
    cat = [c for c in json.loads((ASSETS / "badge_catalog.json").read_text())
           if c["id"] != "milestone_first_steps"]

    out, weak = {}, []
    for c in cat:
        sid, name = c["id"], c["name"]
        group = sid.split("_")[0]
        if sid in MANUAL:
            desc = MANUAL[sid]
        elif sid in MANUAL_STUB:
            desc = MANUAL_STUB[sid]
        else:
            title = TITLE_FIX.get(name, name)
            raw = wt.get(title, "")
            body = clean(raw)
            # drop the lead binomial parenthetical so colour words from the
            # scientific name cannot leak into the prompt
            body = re.sub(r"^[^.]{0,80}?(?:endemic|is a species|is a|are a)[^.]*\.",
                          "", body, count=1)
            desc = build_prompt(name, group, body)
            if " with " not in desc:
                weak.append(sid)
        h = hashlib.sha256(sid.encode()).hexdigest()
        out[sid] = {"seed": 60000 + int(h[:6], 16) % 20000,
                    "desc": desc, "name": name}

    dst = REPO / ".hermes/existing_species.json"
    dst.write_text(json.dumps(out, indent=1, ensure_ascii=False))
    print(f"wrote {len(out)} existing-species prompts -> {dst}")
    print(f"no colour detail (generic prompt): {len(weak)} {weak}")


if __name__ == "__main__":
    main()
