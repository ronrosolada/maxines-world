#!/usr/bin/env python3
"""Replace three non-endemic stickers with verified Philippine endemics.

A second, stricter audit found three catalogue species that are NOT restricted
to the Philippines, even though Wikipedia files them under "Endemic fauna of
the Philippines":

  amphibian_philautus_everetti      Philautus everetti  -> P. surdus
      Lead: "found in the Philippines and Malaysia" (Borneo: Sabah, Sarawak).
      GBIF: 40 Malaysian occurrence records.
  bird_philippine_pitta             Philippine pitta    -> Visayan blue fantail
      Erythropitta erythrogaster is a species complex; subspecies inspeculata
      is on the Talaud Islands, Indonesia.
  bird_rufous_paradise_flycatcher   Rufous paradise flycatcher
      -> Palawan blue flycatcher
      Terpsiphone cinnamomea: "native to Indonesia and the Philippines".

Each replacement keeps its taxon class and biome, so the catalogue totals stay
103 birds / 36 mammals / 26 reptiles / 17 amphibians / 13 butterflies / 7 fish
and every badge id keeps its prefix.

Run with --dry-run to inspect the plan without touching anything.
"""
import hashlib
import io
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parent.parent
SCRATCH = Path("/home/ron/.hermes/cache/scratch")
sys.path.insert(0, str(ROOT / "tools"))

REPLACEMENTS = [
    {
        "old_id": "amphibian_philautus_everetti",
        "new_id": "amphibian_philautus_surdus",
        "name": "Philautus surdus",
        "sci": "Philautus surdus",
        "group": "amphibian",
        "desc": ("Philautus surdus, a small tree frog with mottled brown and "
                 "olive-green skin and large round eyes"),
        "emoji": "\U0001F438",
        "source": "https://en.wikipedia.org/wiki/Philautus_surdus",
        "why": ("Lead: 'endemic to the Philippines and found on Bohol, Mindanao, "
                "Luzon, and Polillo islands'; no other country named."),
    },
    {
        "old_id": "bird_philippine_pitta",
        "new_id": "bird_visayan_blue_fantail",
        "name": "Visayan blue fantail",
        "sci": "Rhipidura samarensis",
        "group": "bird",
        "desc": ("Visayan blue fantail, a small bird with deep blue upperparts, "
                 "a blue-black head, white throat and a long fanned tail"),
        "emoji": "\U0001F426",
        "source": "https://en.wikipedia.org/wiki/Visayan_blue_fantail",
        "why": ("Lead: 'endemic to the Philippines on the islands of Bohol, Leyte "
                "and Samar'; no other country named."),
    },
    {
        "old_id": "bird_rufous_paradise_flycatcher",
        "new_id": "bird_palawan_blue_flycatcher",
        "name": "Palawan blue flycatcher",
        "sci": "Cyornis lemprieri",
        "group": "bird",
        "desc": ("Palawan blue flycatcher, a small bird with bright blue "
                 "upperparts, an orange-rufous breast, white throat and belly"),
        "emoji": "\U0001F426",
        "source": "https://en.wikipedia.org/wiki/Palawan_blue_flycatcher",
        "why": ("Lead: 'endemic to the Philippines found only on Palawan and its "
                "surrounding islands'; no other country named."),
    },
]


def seed_for(sid):
    return int(hashlib.sha256(sid.encode()).hexdigest()[:8], 16) % 100000


def read_env():
    env = {}
    for line in Path.home().joinpath(".hermes/.env").read_text().splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip().strip('"').strip("'")
    return env


def render(rec, tok):
    """Render one sticker on DreamNAS ComfyUI and cut it out to a WebP."""
    import gen_stickers_batch as G
    from PIL import Image
    from rembg import new_session, remove

    base = "http://10.10.10.5:8188"
    seed = seed_for(rec["new_id"])

    def post(path, payload):
        req = urllib.request.Request(
            base + path, data=json.dumps(payload).encode(),
            headers={"Content-Type": "application/json",
                     "Authorization": "Bearer " + tok})
        return json.load(urllib.request.urlopen(req, timeout=90))

    wf = G.workflow(rec["desc"], seed, f"endemic/{rec['new_id']}", rec["group"])
    pid = post("/prompt", {"prompt": wf})["prompt_id"]
    print(f"  queued {pid} seed={seed}", flush=True)

    fn = sub = None
    deadline = time.time() + 360
    while time.time() < deadline:
        h = json.load(urllib.request.urlopen(urllib.request.Request(
            base + "/history?max_items=60",
            headers={"Authorization": "Bearer " + tok}), timeout=60))
        if pid in h:
            for node in h[pid]["outputs"].values():
                imgs = node.get("images", [])
                if imgs:
                    fn, sub = imgs[0]["filename"], imgs[0].get("subfolder", "")
                    break
            if fn:
                break
        time.sleep(2)
    if not fn:
        raise RuntimeError(f"render did not complete for {rec['new_id']}")
    print(f"  rendered {fn}", flush=True)

    q = urllib.parse.urlencode({"filename": fn, "subfolder": sub, "type": "output"})
    raw = urllib.request.urlopen(urllib.request.Request(
        f"{base}/view?{q}", headers={"Authorization": "Bearer " + tok}),
        timeout=120).read()

    cand = ROOT / ".hermes/endemic-sticker-candidates" / (rec["new_id"] + ".png")
    cand.parent.mkdir(parents=True, exist_ok=True)
    cand.write_bytes(raw)

    im = Image.open(io.BytesIO(raw)).convert("RGB")
    cut = remove(im, session=new_session("u2net"))
    t = cut.crop(cut.getchannel("A").getbbox())
    t.thumbnail((218, 218), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    canvas.alpha_composite(t, ((256 - t.width) // 2, (256 - t.height) // 2))

    out = ROOT / ".hermes/stickers-final" / (rec["new_id"] + ".webp")
    canvas.save(out, "WEBP", lossless=True, method=6)
    print(f"  wrote {out.name} {t.width}x{t.height} {out.stat().st_size}b", flush=True)
    return out


def main():
    dry = "--dry-run" in sys.argv

    sp_path = ROOT / ".hermes/all_species.json"
    species: dict[str, Any] = json.loads(sp_path.read_text())
    ver_path = ROOT / ".hermes/endemic_verification.json"
    ver: dict[str, Any] = json.loads(ver_path.read_text())

    for rec in REPLACEMENTS:
        assert rec["old_id"] in species, rec["old_id"]
        assert rec["new_id"] not in species, rec["new_id"]
        rec["new_seed"] = seed_for(rec["new_id"])
        print(f"{rec['old_id']}\n  -> {rec['new_id']}  ({rec['name']})\n"
              f"  {rec['why']}\n  seed={rec['new_seed']}")

    if dry:
        print("\n--dry-run: no changes written")
        return 0

    env = read_env()
    tok = env["COMFYUI_WEB_TOKEN"]

    for rec in REPLACEMENTS:
        print(f"\n=== {rec['new_id']} ===", flush=True)
        render(rec, tok)

        species.pop(rec["old_id"], None)
        species[rec["new_id"]] = {
            "seed": rec["new_seed"], "desc": rec["desc"], "name": rec["name"],
        }
        ver.pop(rec["old_id"], None)
        ver[rec["new_id"]] = {
            "name": rec["name"],
            "wikipedia_title": rec["name"],
            "wikidata": None,
            "status": "CONFIRMED",
            "evidence": ["lead:endemic to the Philippines", rec["why"]],
            "existing_catalogue": False,
        }

        for p in (ROOT / ".hermes/stickers-final" / (rec["old_id"] + ".webp"),
                  ROOT / ".hermes/endemic-sticker-candidates" / (rec["old_id"] + ".png")):
            if p.exists():
                p.unlink()
                print(f"  removed {p.name}")

    assert len(species) == 200, len(species)
    assert len(ver) == 200, len(ver)
    sp_path.write_text(json.dumps(species, indent=1, ensure_ascii=False))
    ver_path.write_text(json.dumps(ver, indent=1, ensure_ascii=False))
    print(f"\nall_species.json -> {len(species)}")
    print(f"endemic_verification.json -> {len(ver)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
