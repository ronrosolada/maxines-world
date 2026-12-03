#!/usr/bin/env python3
"""Replace the non-endemic `reptile_box_turtle` with a verified Philippine endemic.

`reptile_box_turtle` was Cuora amboinensis (Amboina box turtle), a species native
to a wide swath of South-East Asia, not a Philippine endemic. It was carried over
from the original 62-species catalogue. Replace it with the Palawan water monitor
(Varanus palawanensis), which Wikipedia states is "endemic to the Philippines" and
files under "Endemic reptiles of the Philippines".

Updates, in order:
  1. all_species.json  (sticker generation spec)
  2. expansion_ready.json  (catalogue record schema)
  3. badge_catalog.json  (app-side badge, 63 entries -> 63 entries)
  4. renders the new sticker on DreamNAS R9700 and cuts it out
  5. writes the new record into .hermes/endemic_verification.json
"""
import hashlib
import io
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCRATCH = Path("/home/ron/.hermes/cache/scratch")
sys.path.insert(0, str(ROOT / "tools"))

NEW_ID = "reptile_palawan_water_monitor"
OLD_ID = "reptile_box_turtle"
NAME = "Palawan water monitor"
SCI = "Varanus palawanensis"
DESC = (
    "Palawan water monitor, a large lizard with dark brown black-banded scaly "
    "skin, a long thick tail and a long forked tongue"
)
GEN_DESC = "Palawan water monitor, a large lizard with dark banded scales"

RECORD = {
    "id": NEW_ID,
    "name": NAME,
    "sci": SCI,
    "group": "reptile",
    "biome": "river_guardians",
    "rarity": "rare",
    "title": "Island Giant",
    "fun_fact": (
        "It lives only in the Philippines, and nowhere else in the world! "
        "It can grow two metres long, tail included."
    ),
    "fil": NAME,
    "factFil": (
        "Ang Palawan water monitor ay mahalagang bahagi ng kalikasan sa "
        "Pilipinas. Ang pagkilos at tirahan nito ay tumutulong sa balanse ng "
        "ekosistema."
    ),
    "behavior": "Shows its signature island giant behavior",
    "period": "DIURNAL",
    "zone": "CORAL_LAGOON_FRESHWATER_STREAM",
    "primary": "sanctuary-shelter",
    "alternate": "sanctuary-path",
    "emoji": "\U0001F98E",
    "desc": DESC,
    "gen_desc": GEN_DESC,
    "source": "https://en.wikipedia.org/wiki/Palawan_water_monitor",
}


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


def main():
    # 1. all_species.json
    sp_path = ROOT / ".hermes/all_species.json"
    species = json.loads(sp_path.read_text())
    assert OLD_ID in species, "expected the old entry"
    seed = seed_for(NEW_ID)
    del species[OLD_ID]
    species[NEW_ID] = {"seed": seed, "desc": DESC, "name": NAME}
    assert len(species) == 200, len(species)
    sp_path.write_text(json.dumps(species, indent=1, ensure_ascii=False))
    print(f"all_species.json -> {len(species)} entries, seed={seed}")

    # 2. expansion_ready.json
    er_path = SCRATCH / "expansion_ready.json"
    ready = json.loads(er_path.read_text())
    ready = [r for r in ready if r["id"] != NEW_ID]
    ready.append(RECORD)
    er_path.write_text(json.dumps(ready, indent=1, ensure_ascii=False))
    print(f"expansion_ready.json -> {len(ready)} records")

    # 3. badge_catalog.json
    bc_path = ROOT / "android/app/src/main/assets/badge_catalog.json"
    cat = json.loads(bc_path.read_text())
    before = len(cat)
    cat = [b for b in cat if b["id"] not in (OLD_ID, NEW_ID)]
    cat.append({
        "id": NEW_ID,
        "biome": "river_guardians",
        "name": NAME,
        "title": "Island Giant",
        "fun_fact": (
            "The biggest lizard in the Philippines! It can swim, climb and grow "
            "as long as a car."
        ),
        "emoji": "\U0001F98E",
    })
    bc_path.write_text(json.dumps(cat, indent=1, ensure_ascii=False))
    print(f"badge_catalog.json -> {before} -> {len(cat)} entries")

    # 4. render
    import gen_stickers_batch as G

    env = read_env()
    tok = env["COMFYUI_WEB_TOKEN"]
    base = "http://10.10.10.5:8188"

    def post(path, payload):
        req = urllib.request.Request(
            base + path, data=json.dumps(payload).encode(),
            headers={"Content-Type": "application/json",
                     "Authorization": "Bearer " + tok})
        return json.load(urllib.request.urlopen(req, timeout=90))

    pid = post("/prompt", {"prompt": G.workflow(DESC, seed, f"endemic/{NEW_ID}", "reptile")})["prompt_id"]
    print("queued", pid)

    fn = sub = None
    deadline = time.time() + 300
    while time.time() < deadline:
        h = json.load(urllib.request.urlopen(urllib.request.Request(
            base + "/history?max_items=60", headers={"Authorization": "Bearer " + tok}), timeout=60))
        if pid in h:
            imgs = h[pid]["outputs"].get("9", {}).get("images", [])
            if imgs:
                fn, sub = imgs[0]["filename"], imgs[0].get("subfolder", "")
                break
        time.sleep(2)
    assert fn, "render did not complete"
    print("rendered", fn)

    # 5. cut out
    from PIL import Image
    from rembg import new_session, remove

    q = urllib.parse.urlencode({"filename": fn, "subfolder": sub, "type": "output"})
    raw = urllib.request.urlopen(urllib.request.Request(
        f"{base}/view?{q}", headers={"Authorization": "Bearer " + tok}), timeout=90).read()
    im = Image.open(io.BytesIO(raw)).convert("RGB")
    cut = remove(im, session=new_session("u2net"))
    t = cut.crop(cut.getchannel("A").getbbox())
    t.thumbnail((218, 218), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    canvas.alpha_composite(t, ((256 - t.width) // 2, (256 - t.height) // 2))
    out = ROOT / ".hermes/stickers-final" / (NEW_ID + ".webp")
    canvas.save(out, "WEBP", lossless=True, method=6)
    print(f"wrote {out} {t.width}x{t.height} {out.stat().st_size}b")

    # 6. drop the old sticker + its candidate
    for p in (ROOT / ".hermes/stickers-final" / (OLD_ID + ".webp"),
              ROOT / ".hermes/endemic-sticker-candidates" / (OLD_ID + ".png")):
        if p.exists():
            p.unlink()
            print("removed", p.relative_to(ROOT))

    # 7. verification record
    vp = ROOT / ".hermes/endemic_verification.json"
    if vp.exists():
        ver = json.loads(vp.read_text())
        ver.pop(OLD_ID, None)
        ver[NEW_ID] = {
            "name": NAME,
            "wikipedia_title": NAME,
            "wikidata": None,
            "status": "CONFIRMED",
            "evidence": [
                "lead:endemic to the Philippines",
                "category:Endemic reptiles of the Philippines",
            ],
            "existing_catalogue": False,
        }
        vp.write_text(json.dumps(ver, indent=1, ensure_ascii=False))
        print(f"endemic_verification.json -> {len(ver)} entries")
    return 0


if __name__ == "__main__":
    sys.exit(main())
