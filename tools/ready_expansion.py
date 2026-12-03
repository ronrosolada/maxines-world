#!/usr/bin/env python3
"""Turn the verified 138-species dataset into app-ready catalog fields.

Design rule: a child reads every string this produces, so every string is built
from components that are *individually* verified and *structurally* grammatical.
No sentence is lifted from Wikipedia wholesale, because raw article prose is
full of measurements, comparisons and other-animal clauses that read badly.

Components, all derived from expansion_final.json:
  range  -- a proper-noun island/area list, accepted only if it matches a strict
            "place list" grammar; otherwise the safe generic Philippine range.
  colour -- a <colour>+<body part> pair stated in the article; drives the title
            ("Orange-Eyering") and one short "Look for its ..." sentence.
  name   -- the local name only when the article states one, else English.

Output: expansion_ready.json
"""
import json, re
from pathlib import Path

S = Path("/home/ron/.hermes/cache/scratch")

COLOURS = ("black", "white", "brown", "grey", "gray", "red", "yellow", "green", "blue",
           "rufous", "chestnut", "olive", "orange", "purple", "pink", "buff", "tawny",
           "cream", "golden", "bronze", "slate", "silver", "scarlet", "violet",
           "turquoise", "emerald", "maroon", "tangerine", "lavender", "cobalt",
           "ultramarine", "ivory", "salmon", "copper", "amber", "crimson")
PARTS = ("crown", "head", "face", "throat", "chest", "breast", "belly", "back", "wing",
         "wings", "tail", "bill", "beak", "eye", "eyes", "eyering", "iris", "nape",
         "rump", "flank", "flanks", "legs", "feet", "fur", "plumage", "scales",
         "neck", "collar", "lores", "mantle", "underparts", "upperparts", "body",
         "snout", "ears", "pouch", "dewlap", "horns", "shell", "fins", "eyebrow",
         "eyebrows", "wattle", "casque", "crest", "band", "bands", "spots",
         "stripes", "markings", "patches")

COLOUR_RE = re.compile(r"\b(" + "|".join(COLOURS) + r")\b", re.I)
PAIR_RE = re.compile(
    r"\b(?:(?:dark|light|pale|bright|deep|dull|glossy|brilliant|vivid|nearly|"
    r"yellowish|reddish|bluish|greenish|brownish|greyish|grayish|orangey)\s+)?"
    r"(" + "|".join(COLOURS) + r")(?:[-\s]+(" + "|".join(PARTS) + r"))?\b", re.I)

GROUP_NOUN = {
    "bird": ["Feather", "Wing", "Songster", "Flyer"],
    "mammal": ["Fur", "Prowler", "Climber", "Forager"],
    "reptile": ["Scales", "Crawler", "Sunner", "Skink"],
    "amphibian": ["Leaper", "Croaker", "Peeper", "Jumper"],
    "fish": ["Fins", "Swimmer", "Darter", "Streamer"],
    "butterfly": ["Wings", "Flutterer", "Flyer", "Jewel"],
}

# Plain animal noun used when phrasing an image prompt.
NOUN = {"bird": "bird", "mammal": "mammal", "reptile": "reptile",
        "amphibian": "frog", "fish": "fish", "butterfly": "butterfly"}
# What the colour words are describing, per group.
COVER = {"bird": "plumage", "mammal": "fur", "reptile": "scales",
         "amphibian": "skin", "fish": "scales", "butterfly": "wings"}

# Sentences whose colour words describe something other than the animal's body.
REJECT_SENTENCE = re.compile(
    r"\b(IUCN|Red List|Least Concern|Vulnerable|Endangered|Critically|Data Deficient|"
    r"extinct|threatened|nest\b|nests\b|eggs?\b|young\b|chicks?|juveniles?|"
    r"holotype|paratype|specimen|captured|collected|formerly|conspecific|"
    r"taxonomy|synonym|subspecies|population|diet|eats|feeds|breeding|"
    r"measured|weighs|grams|differs from|similar to|compared|unlike|whereas)\b", re.I)

# A validated range must be a bare list of proper nouns. Anything carrying a
# verb, a digit, or a qualifier is not usable as "look for it on ...".
PLACE_TOKEN = re.compile(r"^(?:the\s+)?[A-Z][A-Za-z'’\-]*(?:\s+[A-Z][A-Za-z'’\-]*)*$")
SCOPE_BAD = re.compile(
    r"\b(found|widely|distributed|throughout|except|portion|some|entire|"
    r"recorded|reported|known|occurs|ranges?|including|mainly|primarily|"
    r"mostly|island of|islands of|part of|areas?|regions?|lowlands?|"
    r"highlands?|forests?|mountains?|altitudes?|meters?|elevation)\b", re.I)


def sentences(text: str):
    return [s.strip() for s in re.split(r"(?<=[.!?])\s+", text) if s.strip()]


def strip_name_lead(desc: str, name: str) -> str:
    d = desc
    if d.lower().startswith(name.lower()):
        d = d[len(name):]
    d = d.lstrip(" ,:;-")
    d = re.sub(r"^[A-Z][a-z]+ [a-z-]+,?\s*", "", d)      # leading "<Sci>, "
    d = re.sub(r"^[A-Z][a-z]+ [a-z-]+,\s*", "", d)
    return d.strip()


def valid_scope(scope):
    """Accept only a clean, short, proper-noun place list."""
    if not scope:
        return None
    s = scope.strip().rstrip(".")
    s = re.sub(r"\s+", " ", s)
    if not (3 <= len(s) <= 70):
        return None
    if re.sub(r"^(?:the\s+)?", "", s, flags=re.I).lower() in (
            "philippines", "philippine islands", "philippines islands"):
        return None
    if re.search(r"\d", s):
        return None
    if SCOPE_BAD.search(s):
        return None
    if re.search(r",$|\band$|\bof$|\bthe$|\bin$|\bon$", s, re.I):
        return None
    # split on commas and the word "and"; every piece must be a place name
    pieces = [p.strip() for p in re.split(r",\s*|\s+and\s+", s) if p.strip()]
    if not pieces or len(pieces) > 8:
        return None
    for p in pieces:
        if not PLACE_TOKEN.match(p):
            return None
    return s


def colour_pair(desc: str, name: str):
    """Return (colour, part) from a sentence about this animal, preferring a pair."""
    prose = strip_name_lead(desc, name)
    fallback = None
    for s in sentences(prose):
        if len(s) < 15 or len(s) > 320:
            continue
        if not COLOUR_RE.search(s):
            continue
        if REJECT_SENTENCE.search(s):
            continue
        if re.search(r"\d", s):          # measurements read badly out of context
            continue
        if re.match(r"^(?:it|this|that|these|those|they|there|both)\b", s, re.I):
            continue
        pairs = [m for m in PAIR_RE.finditer(s) if m.group(2)]
        if pairs:
            m = pairs[0]
            return m.group(1).lower(), m.group(2).lower()
        if fallback is None:
            m = COLOUR_RE.search(s)
            if m:
                fallback = (m.group(1).lower(), None)
    return fallback if fallback else (None, None)


def make_title(name, colour, part, group):
    if colour and part:
        return f"{colour.capitalize()}-{part.capitalize()}"
    nouns = GROUP_NOUN.get(group, ["Wanderer"])
    idx = sum(ord(c) for c in name) % len(nouns)
    if colour:
        return f"{colour.capitalize()} {nouns[idx]}"
    return f"Philippine {nouns[idx]}"


def make_fact(scope, colour, part):
    if scope:
        fact = f"It lives only in the Philippines - you can find it on {scope}!"
    else:
        fact = "It lives only in the Philippines, and nowhere else in the world!"
    if colour and part:
        article = "an" if colour[0] in "aeiou" else "a"
        fact += f" Look for its {colour} {part}."
    elif colour:
        fact += f" Its body is mostly {colour}."
    return fact


def build_prompt_desc(e):
    """Assemble a clean, grounded visual prompt fragment for the image model."""
    name, desc, g = e["name"], e["desc"], e["group"]
    body = desc[len(name):] if desc.lower().startswith(name.lower()) else desc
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
        return f"{name}, a {NOUN[g]} with " + ", ".join(pairs)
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
        joined = cols[0] if len(cols) == 1 else ", ".join(cols[:-1]) + " and " + cols[-1]
        return f"{name}, a {NOUN[g]} with {joined} {COVER[g]}"
    # No colour at all: fall back on the page's own descriptive clause (e.g. the
    # porcupine's spines, the colugo's gliding membrane) rather than a bare noun.
    body = re.sub(r"\s+", " ", body).strip(" ,;:-")
    body = re.sub(r"^(?:a|an|the)\s+(?:mammal|bird|reptile|frog|fish|butterfly)\s+"
                  r"(?:with|whose)\s+", "", body, flags=re.I)
    body = re.sub(r"^(?:a|an|the)\s+", "", body, flags=re.I)
    if len(body) > 20:
        body = body[:180].rsplit(" ", 1)[0].rstrip(" ,;:-")
        return f"{name}, a {NOUN[g]} that is {body}"
    return f"{name}, a {NOUN[g]}"


FIL_TEMPLATE = ("Ang {n} ay mahalagang bahagi ng kalikasan sa Pilipinas. "
                "Ang pagkilos at tirahan nito ay tumutulong sa balanse ng ekosistema.")


def main():
    rows = json.loads((S / "expansion_final.json").read_text())
    out, used_scope, used_pair = [], 0, 0
    for e in rows:
        colour, part = colour_pair(e["desc"], e["name"])
        scope = valid_scope(e.get("scope"))
        title = make_title(e["name"], colour, part, e["group"])
        fact = make_fact(scope, colour, part)
        if scope:
            used_scope += 1
        if colour and part:
            used_pair += 1
        fil = e.get("fil") or e["name"]
        out.append({
            "id": e["id"], "name": e["name"], "sci": e.get("sci", ""),
            "group": e["group"], "biome": e["biome"],
            "rarity": e.get("rarity", "rare"), "title": title, "fun_fact": fact,
            "fil": fil, "factFil": FIL_TEMPLATE.format(n=fil),
            "behavior": f"Shows its signature {title.lower()} behavior",
            "period": e["period"], "zone": e["zone"], "primary": e["primary"],
            "alternate": e["alternate"], "emoji": e["emoji"],
            "desc": e["desc"], "gen_desc": build_prompt_desc(e),
            "source": e.get("source", ""),
        })
    (S / "expansion_ready.json").write_text(json.dumps(out, indent=1, ensure_ascii=False))

    bad = []
    for r in out:
        f = r["fun_fact"]
        if not f.startswith("It lives only in the Philippines"):
            bad.append((r["name"], "range", f))
        elif re.search(r"\d", f):
            bad.append((r["name"], "digit", f))
        elif re.search(r"\b(except|found|widely|throughout|within|portion)\b", f, re.I):
            bad.append((r["name"], "clause", f))
        elif re.search(r"\s{2,}|,," , f):
            bad.append((r["name"], "spacing", f))
    print(f"ready: {len(out)} | flagged: {len(bad)}")
    print(f"named range: {used_scope}/{len(out)} | colour+part: {used_pair}/{len(out)}")
    for b in bad[:12]:
        print(f"  {b[1]:8s} {b[0]}: {b[2][:120]}")


if __name__ == "__main__":
    main()
