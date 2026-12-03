#!/usr/bin/env python3
"""Strict endemism gate: read every species' lead text and demand that the
range statement be the Philippines alone.

Wikipedia's "Endemic fauna of the Philippines" category is editor-applied and
occasionally wrong (Philautus everetti sits in it while its own article says
"found in the Philippines and Malaysia"). A category is therefore necessary
but not sufficient: the article text must not name another country as part of
the native range.

Writes .hermes/strict_range.json with, per species, the range sentences found
and a verdict:
  PH_ONLY   -- range stated as Philippines and nothing else
  MULTI     -- another country named in the range  -> must be replaced
  UNSTATED  -- no range sentence at all            -> needs manual read
"""
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

UA = {"User-Agent": "MaxinesWorld-EndemicCheck/1.0 (educational)"}
OUT = Path(".hermes/strict_range.json")

# Sovereign states that would break PH endemism if named in the range.
OTHER_COUNTRIES = [
    "Malaysia", "Indonesia", "Borneo", "Sabah", "Sarawak", "Thailand", "Vietnam",
    "China", "Taiwan", "Japan", "India", "Sri Lanka", "Australia", "Papua New Guinea",
    "New Guinea", "Myanmar", "Cambodia", "Laos", "Singapore", "Brunei", "Palau",
    "Guam", "Micronesia", "Solomon Islands", "Timor", "Korea", "Nepal", "Bhutan",
    "Bangladesh", "Maldives", "Mauritius", "Egypt", "Fiji", "Vanuatu", "Tonga",
    "Samoa", "Hawaii", "Mexico", "Madagascar", "Seychelles", "East Timor",
    # Philippine endemics are usually separated from *island* congeners rather than
    # from whole countries, so the surrounding Indonesian/Malaysian islands matter
    # as much as the state names above.
    "Sulawesi", "Java", "Sumatra", "Bali", "Moluccas", "Maluku", "Talaud",
    "Sangihe", "Halmahera", "Seram", "Ambon", "Flores", "Sumbawa", "Lombok",
    "Kalimantan", "Nusa Tenggara", "Riau", "Natuna", "Anambas", "Mentawai",
    "Enggano", "Nias", "Bangka", "Belitung", "Christmas Island", "Cocos",
]

# A sentence counts as a range statement when it carries a range verb AND either a
# preposition or a place name. "inhabits the Philippines" has no preposition, so
# requiring one silently skipped it.
RANGE_VERB = re.compile(
    r"\b(?:endemic|found|native|restricted|confined|distributed|occur|occurs|"
    r"recorded|known|inhabit|inhabits|inhabiting|present|range|distribution)\b",
    re.I)
PREP_RX = re.compile(r"\b(?:in|on|to|from|throughout|across|within|near)\b", re.I)
PH_WORDS = [
    "Philippines", "Philippine", "Luzon", "Mindanao", "Visayas", "Palawan",
    "Panay", "Negros", "Cebu", "Bohol", "Samar", "Leyte", "Mindoro", "Masbate",
    "Catanduanes", "Polillo", "Babuyan", "Batanes", "Sulu", "Basilan", "Tawi-Tawi",
    "Camiguin", "Sibuyan", "Romblon", "Marinduque", "Dinagat", "Siargao",
]
GEO_ALL = PH_WORDS + OTHER_COUNTRIES

# "excluding Malaysia", "not in Borneo", "absent from Java" invert the meaning.
# "recorded as a vagrant in Taiwan" is an accidental occurrence, not a native range.
NEGATED_RX = re.compile(
    r"(?:excluding|except(?:\s+for)?|not\s+(?:in|on|from|found|known|recorded)|"
    r"absent\s+from|no\s+longer|vagrant|accidental|escapee|introduced|"
    r"captive|zoo)\s*(?:\w+\s+){0,3}$", re.I)


def get(url, tries=5):
    last = None
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA),
                                        timeout=90) as r:
                data = json.load(r)
            if not isinstance(data, dict):
                raise ValueError("not an object")
            return data
        except Exception as e:  # noqa: BLE001
            last = e
            if i == tries - 1:
                break
            time.sleep(4 * (i + 1))
    raise last if last else RuntimeError("GET failed")


def leads(titles):
    """Full lead text for a batch, with exintro set so every page comes back."""
    q = urllib.parse.urlencode({
        "action": "query", "format": "json", "prop": "extracts",
        "explaintext": "1", "exintro": "1", "exlimit": "max", "exchars": "2000",
        "titles": "|".join(titles), "redirects": "1",
    })
    d = get("https://en.wikipedia.org/w/api.php?" + q)
    pages = d["query"]["pages"]
    alias = {}
    for k in ("normalized", "redirects"):
        for m in d["query"].get(k, []):
            alias[m["from"]] = m["to"]
    out = {}
    for p in pages.values():
        out[p["title"]] = " ".join((p.get("extract") or "").split())
    resolved = {}
    for t in titles:
        t2 = alias.get(t, t)
        resolved[t] = out.get(t2) or out.get(t) or ""
    return resolved


def verdict(text):
    if not text:
        return "UNSTATED", []
    sents = [s.strip() for s in re.split(r"(?<=[.!?])\s+", text) if s.strip()]
    relevant = [s for s in sents
                if RANGE_VERB.search(s)
                and (PREP_RX.search(s) or any(g in s for g in GEO_ALL))]
    others = []
    for s in relevant:
        for c in OTHER_COUNTRIES:
            for m in re.finditer(rf"\b{re.escape(c)}\b", s):
                # "excluding X" / "not in X" / "absent from X" invert the meaning
                if NEGATED_RX.search(s[:m.start()]):
                    continue
                others.append((c, s[:220]))
                break
            else:
                continue
            break
    if others:
        return "MULTI", others
    if relevant:
        return "PH_ONLY", [s[:220] for s in relevant]
    # No range phrasing at all, but a country is still named -- worth a look.
    for s in sents:
        for c in OTHER_COUNTRIES:
            if re.search(rf"\b{re.escape(c)}\b", s):
                return "UNSTATED", [(c, s[:220])]
    return "UNSTATED", []


def main():
    spec = json.load(open(".hermes/all_species.json"))
    ver = json.load(open(".hermes/endemic_verification.json"))
    # Default is a full re-read: a cached run keyed on old species ids silently
    # reuses stale verdicts after a replacement. Opt into resuming explicitly.
    out = {}
    if OUT.exists():
        if "--resume" in sys.argv:
            out = json.loads(OUT.read_text())
        else:
            print(f"ignoring existing {OUT.name} (pass --resume to keep it)")
    out = {k: v for k, v in out.items() if k in spec}

    pending = []
    for sid in spec:
        if sid in out:
            continue
        title = (ver.get(sid) or {}).get("wikipedia_title") or spec[sid].get("name")
        pending.append((sid, title))

    print(f"species={len(spec)} pending={len(pending)}", flush=True)
    B = 12
    for i in range(0, len(pending), B):
        chunk = pending[i:i + B]
        titles = [t for _, t in chunk]
        try:
            texts = leads(titles)
        except Exception as e:  # noqa: BLE001
            print(f"  batch {i} failed: {e}", flush=True)
            time.sleep(10)
            continue
        for sid, title in chunk:
            text = texts.get(title, "")
            v, ev = verdict(text)
            out[sid] = {
                "queried": title,
                "verdict": v,
                "evidence": ev[:6],
                "lead_chars": len(text),
                "lead": text[:600],
            }
        OUT.write_text(json.dumps(out, indent=1, ensure_ascii=False))
        print(f"  {min(i+B, len(pending))}/{len(pending)}", flush=True)
        time.sleep(1.5)

    from collections import Counter
    c = Counter(r["verdict"] for r in out.values())
    print("\nverdicts:", dict(c))
    for v in ("MULTI", "UNSTATED"):
        bad = {k: r for k, r in out.items() if r["verdict"] == v}
        if bad:
            print(f"\n--- {v} ({len(bad)}) ---")
            for k, r in sorted(bad.items()):
                det = r["evidence"][0] if r["evidence"] else r["lead"][:150]
                if isinstance(det, tuple):
                    det = f"{det[0]}: {det[1]}"
                print(f"  {k:44s} {det[:150]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
