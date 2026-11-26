#!/usr/bin/env python3
"""Render seed/suffix variants of one species for side-by-side comparison.

Usage: variant_species.py <species_id> [n_variants]

Writes <OUT>/<id>__v<k>.png so the main batch's file is never clobbered.
"""
import json
import os
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

HOST = os.environ.get("COMFY_HOST", "http://10.10.10.5:8188")
OUT = Path("/home/ron/projects/maxines-world/.hermes/variants")
SPECIES = Path("/home/ron/projects/maxines-world/.hermes/endemic_species.json")

NEG = ("photograph, photorealistic, 3d, CGI, vector art, flat fill, harsh outline, "
       "white outline, halo, border, scenery, habitat background, props, text, logo, "
       "watermark, extra animal, duplicate, cropped body, missing feet, deformed, "
       "frightening, aggressive, blurry")

# Butterflies/moths are the one group where the generic "full body, all
# extremities visible" prompt fails: the model renders them perched in profile
# like a bird, producing a tall narrow blob. The pose has to be stated as a
# flat, symmetrical, dorsal spread-wing view, and folded wings must be negated.
BUTTERFLY_POSE = ("a butterfly with both wings fully spread open and flat, "
                  "perfectly symmetrical wingspan extending out to both sides, "
                  "seen directly from above, dorsal view, wings much wider than "
                  "the body is tall, antennae and legs visible")
BUTTERFLY_NEG = (", folded wings, closed wings, side view, perched, profile view, "
                 "vertical wings, wings pointing up")

# Per-group phrasing. Butterflies and moths need an explicit wing pose or the
# model renders them perched like a bird, which reads as a tall narrow blob.
SUFFIX = {
    "butterfly": ("both wings spread fully open and clearly visible, symmetrical "
                  "wings out to the sides, seen from above, flat wingspan wider "
                  "than tall"),
    "fish": "seen from the side, full finnage visible",
    "reptile": "seen from the side, whole body and tail visible",
}


def token():
    t = os.environ.get("COMFYUI_WEB_TOKEN")
    if t:
        return t
    env = Path.home() / ".hermes" / ".env"
    for line in env.read_text().splitlines():
        if line.startswith("COMFYUI_WEB_TOKEN="):
            return line.split("=", 1)[1].strip().strip('"').strip("'")
    sys.exit("missing COMFYUI_WEB_TOKEN")


def post(path, payload, tok):
    req = urllib.request.Request(
        HOST + path, data=json.dumps(payload).encode(),
        headers={"Content-Type": "application/json",
                 "Authorization": "Bearer " + tok})
    return json.load(urllib.request.urlopen(req, timeout=120))


def get(path, tok):
    req = urllib.request.Request(
        HOST + path, headers={"Authorization": "Bearer " + tok})
    return urllib.request.urlopen(req, timeout=300)


def workflow(desc, seed, prefix, group):
    if group == "butterfly":
        # Replace the generic subject phrase with the explicit spread-wing pose.
        colours = desc.split(" with ", 1)
        tail = (", " + colours[1]) if len(colours) > 1 else ""
        subject = BUTTERFLY_POSE + tail
        neg = NEG + BUTTERFLY_NEG
        extra = ""
    else:
        subject = f"one {desc}, full body centered, all extremities visible"
        neg = NEG
        extra = SUFFIX.get(group, "")
    positive = (subject + (", " + extra if extra else "") +
                ", compact cute chibi proportions, friendly oversized glossy eyes "
                "with catchlights, soft hand-painted children's storybook "
                "illustration, subtle painterly brush texture, muted Philippine "
                "forest earth tones with selective saturation, clean silhouette, "
                "isolated on plain pure white staging background, sticker asset, "
                "square composition, subject fills 75 percent of canvas, educational "
                "and child-friendly, high quality")
    return {
        "3": {"inputs": {"seed": seed, "steps": 28, "cfg": 7.0,
                         "sampler_name": "dpmpp_2m", "scheduler": "karras",
                         "denoise": 1, "model": ["4", 0], "positive": ["6", 0],
                         "negative": ["7", 0], "latent_image": ["5", 0]},
              "class_type": "KSampler"},
        "4": {"inputs": {"ckpt_name": "dreamshaper_8.safetensors"},
              "class_type": "CheckpointLoaderSimple"},
        "5": {"inputs": {"width": 512, "height": 512, "batch_size": 1},
              "class_type": "EmptyLatentImage"},
        "6": {"inputs": {"text": positive, "clip": ["4", 1]},
              "class_type": "CLIPTextEncode"},
        "7": {"inputs": {"text": neg, "clip": ["4", 1]},
              "class_type": "CLIPTextEncode"},
        "8": {"inputs": {"samples": ["3", 0], "vae": ["4", 2]},
              "class_type": "VAEDecode"},
        "9": {"inputs": {"filename_prefix": prefix, "images": ["8", 0]},
              "class_type": "SaveImage"},
    }


def main():
    sid = sys.argv[1]
    n = int(sys.argv[2]) if len(sys.argv) > 2 else 4
    OUT.mkdir(parents=True, exist_ok=True)
    spec = json.loads(SPECIES.read_text())[sid]
    group = sid.split("_")[0]
    tok = token()
    for k in range(n):
        seed = spec["seed"] + k * 1013
        wf = workflow(spec["desc"], seed, f"variant/{sid}_v{k}", group)
        pid = post("/prompt", {"prompt": wf}, tok)["prompt_id"]
        t0 = time.time()
        while True:
            h = json.load(get("/history/" + pid, tok))
            if pid in h:
                break
            if time.time() - t0 > 180:
                print(f"TIMEOUT v{k}")
                break
            time.sleep(2)
        if pid not in h:
            continue
        imgs = []
        for out in h[pid]["outputs"].values():
            imgs += out.get("images", [])
        if not imgs:
            print(f"NO-OUTPUT v{k}")
            continue
        data = get("/view?" + urllib.parse.urlencode(imgs[0]), tok).read()
        p = OUT / f"{sid}__v{k}.png"
        p.write_bytes(data)
        print(f"OK v{k} seed={seed} {len(data)}b {time.time()-t0:.1f}s -> {p.name}")


if __name__ == "__main__":
    main()
