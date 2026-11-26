#!/usr/bin/env python3
"""Independent endemism audit: GBIF occurrence countries.

Wikipedia categories are editor-maintained; GBIF occurrence records are
museum/herbarium specimen and observation data. Neither alone proves
endemism, but disagreement between them is the signal worth chasing.

Output: .hermes/gbif_audit.json with per-species country facets, a
PH-only flag, and a note on records that need explanation (captive
specimens, misidentifications, non-PH range).
"""
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

UA = {"User-Agent": "MaxinesWorld-EndemicCheck/1.0 (educational)"}
OUT = Path(".hermes/gbif_audit.json")

# Country codes that are legitimately non-range for a PH endemic:
# ZZ = unknown ocean/at source, AQ = Antarctica (data-entry), and records
# from zoo/museum countries appear for charismatic species.
NOISE = {"ZZ", "AQ"}


def get(url, tries=4):
    last: Exception | None = None
    for i in range(tries):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers=UA),
                                        timeout=60) as r:
                data = json.load(r)
            if not isinstance(data, dict):
                raise ValueError(f"expected object, got {type(data).__name__}")
            return data
        except Exception as e:  # noqa: BLE001 - retried below
            last = e
            if i == tries - 1:
                break
            time.sleep(3 * (i + 1))
    raise last if last else RuntimeError("GET failed")


def match(name):
    d = get("https://api.gbif.org/v1/species/match?name=" + urllib.parse.quote(name))
    return d.get("usageKey"), d.get("matchType"), d.get("scientificName")


def countries(key):
    d = get(f"https://api.gbif.org/v1/occurrence/search?taxonKey={key}"
            f"&limit=0&facet=country&facetLimit=50")
    total = d.get("count", 0)
    counts = {}
    for f in d.get("facets", []):
        for c in f.get("counts", []):
            counts[c["name"]] = c["count"]
    return total, counts


def main():
    spec = json.load(open(".hermes/all_species.json"))
    ver = json.load(open(".hermes/endemic_verification.json"))
    out = {}
    if OUT.exists():
        out = json.loads(OUT.read_text())

    todo = [k for k in spec if k not in out]
    print(f"species={len(spec)} todo={len(todo)}", flush=True)

    for n, sid in enumerate(todo, 1):
        rec = spec[sid]
        title = (ver.get(sid) or {}).get("wikipedia_title") or rec.get("name")
        rec_out = {"name": rec.get("name"), "queried": title}
        try:
            key, mtype, sci = match(title)
            rec_out.update({"usageKey": key, "matchType": mtype, "scientific": sci})
            if key:
                total, counts = countries(key)
                ph = counts.get("PH", 0)
                other = {c: v for c, v in counts.items()
                         if c != "PH" and c not in NOISE}
                rec_out.update({
                    "total": total,
                    "ph": ph,
                    "other": other,
                    "ph_share": round(ph / total, 4) if total else None,
                })
                # Flag when a material share of records sit outside PH.
                rec_out["flag"] = bool(other and total and ph / total < 0.97)
        except Exception as e:
            rec_out["error"] = f"{type(e).__name__}: {e}"
        out[sid] = rec_out
        if n % 10 == 0 or n == len(todo):
            OUT.write_text(json.dumps(out, indent=1, ensure_ascii=False))
            print(f"  {n}/{len(todo)} {sid} ph_share={rec_out.get('ph_share')}",
                  flush=True)
        time.sleep(0.25)

    OUT.write_text(json.dumps(out, indent=1, ensure_ascii=False))
    flagged = {k: v for k, v in out.items() if v.get("flag")}
    err = {k: v for k, v in out.items() if v.get("error")}
    print(f"\nwrote {OUT}")
    print(f"records={len(out)} flagged={len(flagged)} errors={len(err)}")
    for k, v in sorted(flagged.items(), key=lambda kv: kv[1].get("ph_share") or 0):
        print(f"  {k:44s} ph_share={v['ph_share']:<7} other={v['other']}")
    for k, v in err.items():
        print(f"  ERR {k}: {v['error']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
