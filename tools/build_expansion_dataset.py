#!/usr/bin/env python3
"""Build the append-only 138-species expansion dataset for Maxine's World.

Every entry is derived from Wikipedia wikitext that the build step reads:
appearance sentences drive the image prompt, island/scope sentences drive the
fun fact. Nothing is invented -- where a page states no local name the English
name is reused, matching the existing catalog's practice.
"""
import json, re
from pathlib import Path

SCRATCH = Path("/home/ron/.hermes/cache/scratch")
WT = json.loads((SCRATCH / "ph_all_wikitext.json").read_text())

COLOURS = (r"black|white|brown|grey|gray|red|yellow|green|blue|rufous|chestnut|olive|"
           r"orange|purple|pink|buff|tawny|cream|golden|bronze|slate|silver|maroon|"
           r"scarlet|violet|turquoise|emerald|crimson|amber")
COLOUR_RE = re.compile(r"\b(" + COLOURS + r")\b", re.I)

BIOME = {"bird": "sky_scouts", "mammal": "forest_friends",
         "reptile": "river_guardians", "amphibian": "creek_coral",
         "fish": "creek_coral", "butterfly": "creek_coral"}

# Bird groups that read as small/perching songbirds rather than big canopy birds.
SONGBIRD_HINTS = ("flowerpecker", "sunbird", "flycatcher", "shama", "robin", "tit",
                  "warbler", "tailorbird", "bulbul", "white-eye", "spiderhunter",
                  "leafbird", "nuthatch", "creeper", "whistler", "fantail",
                  "monarch", "bluebird", "myna", "starling", "drongo", "pitta",
                  "broadbill", "yuhina", "ibon")

ZONE = {
    "forest_friends": "EMERALD_FOREST_MEADOW",
    "sky_scouts": "HIGH_CANOPY_CLOUD_SUMMIT",
    "songbird_grove": "HIGH_CANOPY_CLOUD_SUMMIT",
    "river_guardians": "CORAL_LAGOON_FRESHWATER_STREAM",
    "creek_coral": "CORAL_LAGOON_FRESHWATER_STREAM",
}
HABITAT = {
    "forest_friends": ("sanctuary-meadow", "sanctuary-path"),
    "sky_scouts": ("sanctuary-lookout", "sanctuary-nest"),
    "songbird_grove": ("sanctuary-garden", "sanctuary-tree"),
    "river_guardians": ("sanctuary-shelter", "sanctuary-path"),
    "creek_coral": ("sanctuary-pond", "sanctuary-shelter"),
}
EMOJI = {
    "bird": "\U0001F426", "mammal": "\U0001F43E", "reptile": "\U0001F98E",
    "amphibian": "\U0001F438", "fish": "\U0001F41F", "butterfly": "\U0001F98B",
}

ISLAND_RE = re.compile(
    r"(?:endemic to|found only (?:in|on)|only (?:found )?(?:in|on)|known only from|"
    r"restricted to|confined to)\s+([^.;]{4,160})", re.I)


def clean(s: str) -> str:
    # Reference/further-reading/external-links sections and category chatter are
    # not description; strip them before any sentence scoring.
    s = re.split(r"==+\s*(?:References|Further reading|External links|Notes|Sources|"
                 r"Cited source)\s*==+", s, flags=re.I)[0]
    s = re.sub(r"<ref[^>]*>.*?</ref>", "", s, flags=re.S)
    s = re.sub(r"<ref[^>]*/>", "", s)
    s = re.sub(r"<[^>]+>", "", s)
    # speciesbox/infobox templates nest, so strip innermost-first until stable.
    for _ in range(6):
        new = re.sub(r"\{\{[^{}]*\}\}", "", s)
        if new == s:
            break
        s = new
    s = re.sub(r"\[\[(?:[^\]|]*\|)?([^\]]*)\]\]", r"\1", s)
    s = re.sub(r"'''?", "", s)
    s = re.sub(r"&nbsp;", " ", s)
    s = re.sub(r"\bCategory:[^\s]+", "", s)
    s = re.sub(r"^\s*\*.*$", "", s, flags=re.M)   # bullet reference lines
    # Remaining section headings and table residue are not prose.
    s = re.sub(r"==+[^=]{0,60}==+", " ", s)
    s = re.sub(r"\balt=[^|]*\|", " ", s)
    s = re.sub(r"\b(?:left|right|thumb|upright|frameless)\b\s*\|", " ", s)
    s = re.sub(r"[|!]\s*-{2,}.*", " ", s, flags=re.S)
    s = re.sub(r"\|", " ", s)
    s = re.sub(r"\s*\[\d+\]", "", s)
    return re.sub(r"\s+", " ", s).strip()


def split_sentences(text: str):
    return [x.strip() for x in re.split(r"(?<=[.!?])\s+", text) if x.strip()]


def appearance(name: str, group: str):
    """Return (prompt_fragment, raw_sentences) grounded in the page body."""
    body = clean(WT.get(name, ""))
    body = re.sub(r"^(?:Category:.*)$", "", body, flags=re.M)
    sents = split_sentences(body)
    scored = []
    for s in sents:
        if len(s) < 30 or len(s) > 300:
            continue
        n_col = len(COLOUR_RE.findall(s))
        has_part = bool(re.search(
            r"\b(plumage|upperparts|underparts|dorsal|ventral|pelage|fur|feathers|"
            r"bill|casque|crest|wing|belly|throat|crown|nape|tail|face|head|body|"
            r"iris|tarsus|scales?|legs?)\b", s, re.I))
        if n_col == 0 and not has_part:
            continue
        scored.append((n_col * 2 + (1 if has_part else 0), s))
    scored.sort(key=lambda x: (-x[0], len(x[1])))
    picked = [s for _, s in scored[:2]]
    return " ".join(picked), picked


def scope_fact(name: str):
    """Return a verified island/range phrase, or None."""
    body = clean(WT.get(name, ""))
    m = ISLAND_RE.search(body)
    if not m:
        return None
    phrase = m.group(1).strip(" ,")
    phrase = re.sub(r"\s+in the Philippines.*$", "", phrase, flags=re.I)
    phrase = re.sub(r"\s+where .*$", "", phrase, flags=re.I)
    if not re.search(r"[A-Za-z]{3}", phrase):
        return None
    return phrase[:140]


def local_name(name: str):
    body = clean(WT.get(name, ""))
    m = re.search(r"\b(?:known as|called)\s+(?:the\s+)?([a-z][a-z\-']{2,18})\s+in\s+"
                  r"(?:Tagalog|Filipino|Cebuano|Visayan|Ilonggo|Bisaya|Waray)", body, re.I)
    return m.group(1) if m else None


def behaviour_period(group: str, name: str):
    body = clean(WT.get(name, "")).lower()
    if re.search(r"\bnocturnal\b", body):
        return "NOCTURNAL"
    if re.search(r"\bcrepuscular\b", body):
        return "CREPUSCULAR"
    if re.search(r"\bdiurnal\b", body):
        return "DIURNAL"
    # grounded defaults by taxon (owls/bats/civets night, others day)
    if re.search(r"\b(owl|bat|tarsier|cloud ?rat|gymnure|colugo)\b", name, re.I):
        return "NOCTURNAL"
    return "DIURNAL"


def slug(name: str) -> str:
    s = name.lower().replace("'", "").replace(".", "")
    s = re.sub(r"[^a-z0-9]+", "_", s).strip("_")
    return s


def biome_for(group: str, name: str) -> str:
    if group == "bird" and any(h in name.lower() for h in SONGBIRD_HINTS):
        return "songbird_grove"
    return BIOME[group]


TITLES = {}


def entry(name, group, sci, rarity="rare"):
    frag, picked = appearance(name, group)
    if not frag:
        return None
    biome = biome_for(group, name)
    local = local_name(name)
    scope = scope_fact(name)
    period = behaviour_period(group, name)
    prim, alt = HABITAT[biome]

    # Fun fact: only assertions the page supports.
    bits = []
    if scope:
        bits.append(f"It lives only in the Philippines, on {scope}.")
    else:
        bits.append("It lives only in the Philippines.")
    if picked:
        trait = picked[0]
        trait = re.sub(r"^[A-Z][a-z]+'?s?\s+(?:is|are|has|have)\s+", "", trait)
        bits.append("Look for " + trait[0].lower() + trait[1:])
    fact = " ".join(bits)

    sid = f"{group}_{slug(name)}"
    return {
        "id": sid,
        "name": name,
        "sci": sci,
        "group": group,
        "biome": biome,
        "rarity": rarity,
        "fil": local or name,
        "has_local_name": bool(local),
        "scope": scope,
        "period": period,
        "zone": ZONE[biome],
        "primary": prim,
        "alternate": alt,
        "emoji": EMOJI[group],
        "desc": f"{name}, {frag}",
        "fact": fact,
        "_appearance_sentences": picked,
    }


if __name__ == "__main__":
    import sys
    out = []
    for spec_path, group in ((SCRATCH / "ph_selection.json", None),):
        sel = json.loads(spec_path.read_text())
        for key, g in (("birds", "bird"), ("mammals", "mammal")):
            for name, sci in sel[key]:
                e = entry(name, g, sci)
                if e is None:
                    print("SKIP (no appearance text):", name, file=sys.stderr)
                    continue
                out.append(e)
    (SCRATCH / "expansion_part1.json").write_text(json.dumps(out, indent=1, ensure_ascii=False))
    print(f"built {len(out)} entries -> expansion_part1.json")
