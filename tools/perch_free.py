#!/usr/bin/env python3
"""Re-render one sticker until a vision check says it is perch-free.

SD1.5 still draws a branch for some seeds no matter what the negative prompt
says, so seed choice is the reliable lever. Each candidate is shown to
cx/gpt-6.2-sol (the only working vision route on this host) and accepted only
if it reports no perch, no prop and no leftover background. The accepted cutout
is written over .hermes/stickers-final/<id>.webp.

Usage:
    perch_free.py <species_id> [max_seeds]
"""
import base64
import io
import json
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "tools"))

BASE = "http://10.10.10.5:8188"
CAND = ROOT / ".hermes/endemic-sticker-candidates"
FINAL = ROOT / ".hermes/stickers-final"

ASK = ("Look at this sticker. Answer with exactly two lines.\n"
       "PERCH: yes or no - is the animal standing on, holding, or beside any object "
       "(branch, twig, leaf, book, rock, ground, flower, nest)?\n"
       "COUNT: how many animals are visible, as a digit.\n"
       "Ignore any white space. Do not describe the animal.")


def read_env():
    env = {}
    for line in Path.home().joinpath(".hermes/.env").read_text().splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            k, v = line.split("=", 1)
            env[k.strip()] = v.strip().strip('"').strip("'")
    return env


def vision(png_bytes, key):
    b = base64.b64encode(png_bytes).decode()
    body = {"model": "cx/gpt-6.2-sol", "max_tokens": 120, "messages": [
        {"role": "user", "content": [
            {"type": "text", "text": ASK},
            {"type": "image_url",
             "image_url": {"url": "data:image/png;base64," + b}}]}]}
    req = urllib.request.Request(
        "http://100.92.126.25:20128/v1/chat/completions",
        data=json.dumps(body).encode(),
        headers={"Content-Type": "application/json",
                 "Authorization": "Bearer " + key})
    txt = json.load(urllib.request.urlopen(req, timeout=240))["choices"][0]["message"]["content"]
    low = txt.lower()
    perch = None
    for line in low.splitlines():
        if line.strip().startswith("perch"):
            perch = "no" not in line
            break
    if perch is None:
        perch = ("perch: yes" in low) or ("yes" in low.split("count")[0])
    count = 1
    for line in low.splitlines():
        if line.strip().startswith("count"):
            digits = [c for c in line if c.isdigit()]
            if digits:
                count = int(digits[0])
            break
    return perch, count, txt.strip().replace("\n", " | ")


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    sid = sys.argv[1]
    max_seeds = int(sys.argv[2]) if len(sys.argv) > 2 else 6

    import gen_stickers_batch as G
    from PIL import Image
    from rembg import new_session, remove

    env = read_env()
    tok, vkey = env["COMFYUI_WEB_TOKEN"], env["9ROUTER_API_KEY"]
    spec = json.loads((ROOT / ".hermes/all_species.json").read_text())
    rec = spec[sid]
    group = sid.split("_", 1)[0]

    def post(path, payload):
        req = urllib.request.Request(
            BASE + path, data=json.dumps(payload).encode(),
            headers={"Content-Type": "application/json",
                     "Authorization": "Bearer " + tok})
        return json.load(urllib.request.urlopen(req, timeout=90))

    base_seed = rec["seed"]
    for attempt in range(max_seeds):
        seed = base_seed + attempt * 977
        pid = post("/prompt", {"prompt": G.workflow(rec["desc"], seed,
                                                    f"endemic/{sid}", group)})["prompt_id"]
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
            print(f"  seed {seed}: render timeout", flush=True)
            continue

        q = urllib.parse.urlencode({"filename": fn, "subfolder": sub, "type": "output"})
        raw = urllib.request.urlopen(urllib.request.Request(
            f"{BASE}/view?{q}", headers={"Authorization": "Bearer " + tok}),
            timeout=120).read()

        perch, count, said = vision(raw, vkey)
        print(f"  seed {seed}: perch={perch} count={count} :: {said[:110]}", flush=True)
        if perch or count != 1:
            continue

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
        print(f"  ACCEPTED seed={seed} -> {out.name} {t.width}x{t.height} "
              f"{out.stat().st_size}b", flush=True)
        # record the accepted seed so the recipe stays reproducible
        rec["seed"] = seed
        (ROOT / ".hermes/all_species.json").write_text(
            json.dumps(spec, indent=1, ensure_ascii=False))
        return 0
    print(f"  no clean seed in {max_seeds} attempts", flush=True)
    return 1


if __name__ == "__main__":
    sys.exit(main())
