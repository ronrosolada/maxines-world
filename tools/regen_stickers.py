#!/usr/bin/env python3
"""Re-render stickers for specific catalogue ids and install the cutouts.

The art prompt lives in tools/gen_stickers_batch.py; this driver reuses it so a
targeted fix uses exactly the same recipe as the original 200. Each render is
saved to .hermes/endemic-sticker-candidates/<id>.png (the raw 512x512 source,
kept for review) and the cutout to .hermes/stickers-final/<id>.webp.

Usage:
    regen_stickers.py id [id ...] [--seed N]
"""
import io
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

CAND = ROOT / ".hermes/endemic-sticker-candidates"
FINAL = ROOT / ".hermes/stickers-final"
BASE = "http://10.10.10.5:8188"


def read_env():
    env = {}
    for line in Path.home().joinpath(".hermes/.env").read_text().splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip().strip('"').strip("'")
    return env


def render_one(sid, desc, group, seed, tok):
    import gen_stickers_batch as G
    from PIL import Image
    from rembg import new_session, remove

    def post(path, payload):
        req = urllib.request.Request(
            BASE + path, data=json.dumps(payload).encode(),
            headers={"Content-Type": "application/json",
                     "Authorization": "Bearer " + tok})
        return json.load(urllib.request.urlopen(req, timeout=90))

    wf = G.workflow(desc, seed, f"endemic/{sid}", group)
    pid = post("/prompt", {"prompt": wf})["prompt_id"]
    print(f"  queued {pid} seed={seed}", flush=True)

    fn = sub = None
    deadline = time.time() + 360
    while time.time() < deadline:
        h = json.load(urllib.request.urlopen(urllib.request.Request(
            BASE + "/history?max_items=60",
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
        raise RuntimeError(f"render did not complete for {sid}")

    q = urllib.parse.urlencode({"filename": fn, "subfolder": sub, "type": "output"})
    raw = urllib.request.urlopen(urllib.request.Request(
        f"{BASE}/view?{q}", headers={"Authorization": "Bearer " + tok}),
        timeout=120).read()

    CAND.mkdir(parents=True, exist_ok=True)
    (CAND / (sid + ".png")).write_bytes(raw)

    im = Image.open(io.BytesIO(raw)).convert("RGB")
    cut = remove(im, session=new_session("u2net"))
    t = cut.crop(cut.getchannel("A").getbbox())
    t.thumbnail((218, 218), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    canvas.alpha_composite(t, ((256 - t.width) // 2, (256 - t.height) // 2))
    out = FINAL / (sid + ".webp")
    canvas.save(out, "WEBP", lossless=True, method=6)
    print(f"  wrote {out.name} {t.width}x{t.height} {out.stat().st_size}b", flush=True)
    return out


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    seed_override = None
    for a in sys.argv[1:]:
        if a.startswith("--seed="):
            seed_override = int(a.split("=", 1)[1])
    if not args:
        print(__doc__)
        return 2

    spec = json.loads((ROOT / ".hermes/all_species.json").read_text())
    tok = read_env()["COMFYUI_WEB_TOKEN"]
    for sid in args:
        if sid not in spec:
            print(f"  {sid}: NOT IN all_species.json", flush=True)
            continue
        group = sid.split("_", 1)[0]
        rec = spec[sid]
        seed = seed_override if seed_override is not None else rec["seed"]
        print(f"=== {sid} (group={group}) ===", flush=True)
        render_one(sid, rec["desc"], group, seed, tok)
    return 0


if __name__ == "__main__":
    sys.exit(main())
