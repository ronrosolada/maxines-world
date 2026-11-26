#!/usr/bin/env python3
"""Verify every species in .hermes/all_species.json is endemic to the Philippines.

Evidence, strongest first:
  1. Wikidata P183 (endemic to) == Q928 (Philippines), or a Philippine island QID
  2. Wikipedia category matching "Endemic <taxon> of the Philippines"
  3. Wikipedia lead text stating "endemic to <the Philippines|Luzon|Mindanao|...>"

Writes .hermes/endemic_verification.json; exits non-zero if any species is
unverified so this can gate the build.
"""
import hashlib
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / ".hermes/endemic_verification.json"
CACHE_DIR = Path("/home/ron/.hermes/cache/scratch/wiki_cache")
UA = {"User-Agent": "MaxinesWorld-EndemicCheck/1.0 (ronrosolada; educational) python-urllib"}

# Philippine islands/regions that legitimately stand in for the country in a
# P183 claim -- a species endemic to Palawan is endemic to the Philippines.
PH_PLACES = {
    "Q928": "Philippines", "Q1061269": "Palawan", "Q12563": "Luzon",
    "Q130923": "Mindanao", "Q13820": "Mindoro", "Q13873": "Panay",
    "Q13872": "Negros", "Q13895": "Cebu", "Q13874": "Bohol",
    "Q13876": "Samar", "Q13875": "Leyte", "Q13902": "Masbate",
    "Q13906": "Catanduanes", "Q13903": "Marinduque", "Q13905": "Romblon",
    "Q13907": "Tablas", "Q13879": "Busuanga", "Q13880": "Calamian",
    "Q13916": "Basilan", "Q13918": "Jolo", "Q13917": "Sulu",
    "Q13921": "Tawi-Tawi", "Q13908": "Balabac", "Q13909": "Dumaran",
}

ENDEMIC_CAT = re.compile(r"endemic\s+(?:\w+\s+){0,3}of\s+the\s+philippines", re.I)
ENDEMIC_TEXT = re.compile(
    r"endemic\s+to\s+(?:the\s+)?(?:Philippines|Luzon|Mindanao|Mindoro|Palawan|Panay|"
    r"Negros|Cebu|Bohol|Samar|Leyte|Masbate|Catanduanes|Marinduque|Romblon|"
    r"Camiguin|Sibuyan|Polillo|Basilan|Jolo|Tawi-?Tawi|Babuyan|Batanes|"
    r"Calayan|Lubang|Calamian|Busuanga|Balabac|Dinagat|Siargao|Biliran|"
    r"Guimaras|Siquijor|Ticao|Burias|Alabat|Catanduanes)",
    re.I,
)
COUNTRY_ONLY = re.compile(r"endemic\s+to\s+(?:the\s+)?Philippines", re.I)

# Tier 4: published literature. Some genuinely endemic taxa carry neither a
# P183 claim nor an "endemic" category nor the word in their lead -- their
# evidence lives in a field guide or a museum/museum-press source. Each entry
# must quote the source verbatim; no quote, no override.
LITERATURE = {
    "butterfly_golden_birdwing": {
        "source": "Hardy, P.B. & Lawrence, J.M. — Field Guide to Butterflies "
                  "of the Philippines, species 001 Troides rhadamantus",
        "quote": "Distribution: Philippines, excluding Balabac, Calamian, "
                 "Palawan. ... Endemic; common.",
        "url": "https://pbh-butterflies.yolasite.com/resources/"
               "Butterflies%20of%20the%20Philippines%20A.pdf",
    },
    "butterfly_lorquins_atlas_moth": {
        "source": "Florida Museum of Natural History, McGuire Center — "
                  "Creature Corner: Atlas Moths",
        "quote": "Lorquin's Atlas Moth, Attacus lorquinii, which is endemic to "
                 "the Philippines",
        "url": "https://www.floridamuseum.ufl.edu/mcguire/news/2026/01/"
               "creature-corner-the-atlas-moth-attacus-atlas-at-the-mcguire-center/",
    },
    "butterfly_marias_red_bodied_swallowtail": {
        "source": "Hardy, P.B. & Lawrence, J.M. — Field Guide to Butterflies "
                  "of the Philippines, species 013 Pachliopta mariae",
        "quote": "Endemic; uncommon/local.",
        "url": "https://pbh-butterflies.yolasite.com/resources/"
               "Butterflies%20of%20the%20Philippines%20A.pdf",
    },
    "reptile_sierra_madre_monitor": {
        "source": "Law, S.J. et al. (2016) — Morphology, Activity Area, and "
                  "Movement Patterns of Varanus bitatawa, Herpetological "
                  "Conservation and Biology 11(3)",
        "quote": "Varanus bitatawa is a large, frugivorous, monitor lizard "
                 "endemic to the northern Sierra Madre mountain range in Luzon",
        "url": "https://www.herpconbio.org/Volume_11/Issue_3/"
               "Law_etal_2016.pdf",
    },
}


def api(base, params, tries=8):
    url = base + "?" + urllib.parse.urlencode(params)
    key = CACHE_DIR / (hashlib.sha256(url.encode()).hexdigest()[:32] + ".json")
    if key.exists():
        try:
            return json.loads(key.read_text())
        except json.JSONDecodeError:
            pass
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers=UA)
            data = json.load(urllib.request.urlopen(req, timeout=90))
            key.parent.mkdir(parents=True, exist_ok=True)
            key.write_text(json.dumps(data))
            return data
        except urllib.error.HTTPError as e:
            last = e
            if e.code in (429, 503):
                time.sleep(min(30, 4 * (i + 1) ** 2))
                continue
            raise
        except (urllib.error.URLError, TimeoutError) as e:
            last = e
            time.sleep(min(30, 3 * (i + 1) ** 2))
    raise RuntimeError(f"API unavailable after {tries} tries: {last} :: {url[:120]}")


def wikidata_batch(titles):
    """title -> (qid, [P183 qids]). Resolves title->QID first, so a batch
    response can never bleed one entity's claims onto its neighbours."""
    qid_of = {}
    for i in range(0, len(titles), 25):
        chunk = titles[i:i + 25]
        d = api("https://en.wikipedia.org/w/api.php", {
            "action": "query", "format": "json", "prop": "pageprops",
            "ppprop": "wikibase_item", "titles": "|".join(chunk), "redirects": "1",
        })
        q = d.get("query", {})
        # follow normalisation + redirect chains back to the title we asked for
        alias = {}
        for key in ("normalized", "redirects"):
            for r in q.get(key, []):
                alias[r["from"]] = r["to"]
        for p in (q.get("pages") or {}).values():
            qid = (p.get("pageprops") or {}).get("wikibase_item")
            if qid:
                qid_of[p["title"]] = qid
        for t in chunk:
            cur, seen = t, 0
            while cur in alias and seen < 5:
                cur = alias[cur]
                seen += 1
            if cur in qid_of:
                qid_of[t] = qid_of[cur]
        time.sleep(0.35)

    p183_of = {}
    qids = sorted(set(qid_of.values()))
    for i in range(0, len(qids), 25):
        chunk = qids[i:i + 25]
        d = api("https://www.wikidata.org/w/api.php", {
            "action": "wbgetentities", "format": "json", "ids": "|".join(chunk),
            "props": "claims",
        })
        for qid, ent in (d.get("entities") or {}).items():
            vals = []
            for st in ent.get("claims", {}).get("P183", []):
                try:
                    vals.append(st["mainsnak"]["datavalue"]["value"]["id"])
                except (KeyError, TypeError):
                    pass
            p183_of[qid] = vals
        time.sleep(0.35)

    return {t: (qid, p183_of.get(qid, [])) for t, qid in qid_of.items()}


def wiki_batch(titles):
    """title -> dict(categories, extract).

    exlimit must be 'max' AND exintro must be set: MediaWiki caps extracts at
    ONE page per query when exintro is absent, no matter what exlimit says.
    """
    out = {}
    for i in range(0, len(titles), 15):
        chunk = titles[i:i + 15]
        d = api("https://en.wikipedia.org/w/api.php", {
            "action": "query", "format": "json", "prop": "categories|extracts",
            "explaintext": "1", "cllimit": "500", "exlimit": "max",
            "exintro": "1", "exchars": "1800", "titles": "|".join(chunk),
            "redirects": "1",
        })
        q = d.get("query", {})
        alias = {}
        for key in ("normalized", "redirects"):
            for r in q.get(key, []):
                alias[r["from"]] = r["to"]
        for p in (q.get("pages") or {}).values():
            if "missing" in p:
                continue
            rec = {
                "categories": [c["title"].replace("Category:", "")
                               for c in p.get("categories", [])],
                "extract": p.get("extract") or "",
            }
            out[p["title"]] = rec
            # alias every requested title that resolves here, so a redirecting
            # vernacular name ("Sinarapan" -> "Sardinella tawilis") still finds
            # its own text instead of falling through to UNVERIFIED
            for t in chunk:
                cur, seen = t, 0
                while cur in alias and seen < 5:
                    cur = alias[cur]
                    seen += 1
                if cur == p["title"]:
                    out[t] = rec
        time.sleep(0.4)
    return out


def load_titles():
    """species id -> list of candidate English Wikipedia titles, best first.

    Many Philippine butterflies and small vertebrates have a vernacular name but
    no Wikipedia article under it; the scientific name almost always resolves.
    """
    species = json.loads((ROOT / ".hermes/all_species.json").read_text())
    rows = json.loads(Path("/home/ron/.hermes/cache/scratch/existing_rows.json").read_text())
    tmap = json.loads(Path("/home/ron/.hermes/cache/scratch/existing_title_map.json").read_text())
    ready = json.loads(Path("/home/ron/.hermes/cache/scratch/expansion_ready.json").read_text())
    ready_by_id = {r["id"]: r for r in ready}

    existing_ids = {r["id"] for r in rows}
    cands = {}
    for r in rows:
        c = [tmap.get(r["title"], r["title"])]
        if r.get("sci"):
            c.append(r["sci"])
        cands[r["id"]] = [x for x in c if x]
    for sid, rec in species.items():
        if sid in existing_ids:
            continue
        r = ready_by_id.get(sid) or {}
        c = []
        if r.get("name") or rec.get("name"):
            c.append(r.get("name") or rec.get("name"))
        if r.get("sci"):
            c.append(r["sci"])
        cands[sid] = [x for x in dict.fromkeys(c) if x]
    return species, cands, existing_ids


def resolve(cands, existing_titles):
    """Pick the first candidate title that actually exists on enwiki."""
    for t in cands:
        if t in existing_titles:
            return t
    return cands[0] if cands else None


def main():
    species, cands, existing_ids = load_titles()
    all_titles = sorted({t for c in cands.values() for t in c})
    print(f"species={len(species)} candidate titles={len(all_titles)}")

    wd = wikidata_batch(all_titles)
    wk = wiki_batch(all_titles)

    results = {}
    for sid, rec in sorted(species.items()):
        title = resolve(cands.get(sid, []), set(wk))
        wdrec = wd.get(title)
        wkrec = wk.get(title) or {}

        evidence, status = [], "UNVERIFIED"

        if wdrec:
            qid, p183 = wdrec
            ph_hits = [PH_PLACES[q] for q in p183 if q in PH_PLACES]
            if ph_hits:
                status = "CONFIRMED"
                evidence.append(f"Wikidata {qid} P183={','.join(ph_hits)}")
        else:
            qid = None
        real_title = title

        for c in wkrec.get("categories", []):
            if ENDEMIC_CAT.search(c):
                evidence.append(f"category:{c}")
                status = "CONFIRMED"

        text = wkrec.get("extract", "")
        if status != "CONFIRMED" and text:
            m = ENDEMIC_TEXT.search(text)
            if m:
                status = "CONFIRMED"
                evidence.append(f"lead:{' '.join(m.group(0).split())}")

        if status != "CONFIRMED":
            if sid in LITERATURE:
                lit = LITERATURE[sid]
                status = "CONFIRMED_LITERATURE"
                evidence.append(f"literature:{lit['source']} :: \"{lit['quote']}\"")
            elif not wkrec:
                status = "NO_ARTICLE"
            elif COUNTRY_ONLY.search(text):
                status = "PH_ONLY_AMBIGUOUS"

        results[sid] = {
            "name": rec.get("name"),
            "wikipedia_title": real_title,
            "wikidata": qid,
            "status": status,
            "evidence": evidence,
            "existing_catalogue": sid in existing_ids,
        }

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(results, indent=1, ensure_ascii=False))

    from collections import Counter
    counts = Counter(r["status"] for r in results.values())
    print("\nstatus:", dict(counts))
    verified = sum(v for k, v in counts.items() if k.startswith("CONFIRMED"))
    lit = counts.get("CONFIRMED_LITERATURE", 0)
    print(f"verified: {verified}/{len(results)} "
          f"({counts.get('CONFIRMED', 0)} automated + {lit} literature)")
    bad = {k: v for k, v in results.items()
           if not v["status"].startswith("CONFIRMED")}
    if bad:
        print(f"\n{len(bad)} NOT CONFIRMED:")
        for k, v in sorted(bad.items()):
            print(f"  {k:40s} {v['status']:20s} {v['wikipedia_title']}")
    print(f"\nwrote {OUT}")
    return 0 if not bad else 1


if __name__ == "__main__":
    sys.exit(main())
