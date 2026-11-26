#!/usr/bin/env python3
"""Generate Maxine's World endemic stickers on the DreamNAS R9700 via ComfyUI.

Resumable: writes one PNG per species id into OUT and records progress in
STATE so a re-run only generates what is missing.

Auth: ComfyUI on DreamNAS sits behind Caddy with a bearer token. The token is
read from ~/.hermes/.env (COMFYUI_WEB_TOKEN) or the env var of the same name;
it is never printed.
"""
import json, os, sys, time, urllib.parse, urllib.request
from pathlib import Path

HOST = os.environ.get("COMFY_HOST", "http://10.10.10.5:8188")
OUT = Path(os.environ.get("STICKER_OUT", ".hermes/endemic-sticker-candidates"))
STATE = OUT / "_state.json"
SPECIES_JSON = Path(os.environ.get("STICKER_SPECIES", ".hermes/endemic_species.json"))

NEG = ("photograph, photorealistic, 3d, CGI, vector art, flat fill, harsh outline, "
       "white outline, halo, border, scenery, habitat background, props, text, logo, "
       "watermark, extra animal, duplicate, cropped body, missing feet, deformed, "
       "frightening, aggressive, blurry, "
       # SD1.5 ignores the generic "props" token for perches, so name them.
       "perch, branch, twig, log, rock, leaf, leaves, foliage, plant, flowers, "
       "tree stump, book, stand, platform, pedestal, ground, grass, nest")


def token():
    t = os.environ.get("COMFYUI_WEB_TOKEN")
    if t:
        return t
    env = Path.home() / ".hermes" / ".env"
    if env.exists():
        for line in env.read_text().splitlines():
            if line.startswith("COMFYUI_WEB_TOKEN="):
                return line.split("=", 1)[1].strip().strip('"').strip("'")
    sys.exit("missing COMFYUI_WEB_TOKEN (env or ~/.hermes/.env)")


def post(path, payload, tok):
    req = urllib.request.Request(HOST + path, data=json.dumps(payload).encode(),
                                 headers={"Content-Type": "application/json",
                                          "Authorization": "Bearer " + tok})
    return json.load(urllib.request.urlopen(req, timeout=120))


def get(path, tok):
    req = urllib.request.Request(HOST + path, headers={"Authorization": "Bearer " + tok})
    return urllib.request.urlopen(req, timeout=300)


BUTTERFLY_POSE = ("a butterfly with both wings fully spread open and flat, "
                  "perfectly symmetrical wingspan extending out to both sides, "
                  "seen directly from above, dorsal view, wings much wider than "
                  "the body is tall, antennae and legs visible")
BUTTERFLY_NEG = (", folded wings, closed wings, side view, perched, profile view, "
                 "vertical wings, wings pointing up")

# "a reptile with white scales" makes SD1.5 draw a PERSON IN A COSTUME, and
# "a mammal with grey fur" produces human children. The abstract taxon word has
# to be replaced with a concrete everyday animal word.
NOUN_FIX = (
    ("a reptile with", "a small lizard with"),
    ("a amphibian with", "a small frog with"),
    ("a mammal with", "a small furry animal with"),
    ("a fish with", "a small fish with"),
)

# Humans, costumes and duplicates are the most common failure modes and must be
# suppressed explicitly -- they are not implied by the positive prompt.
HUMAN_NEG = (", human, person, people, child, children, boy, girl, human face, "
             "humanoid, anthropomorphic, standing upright, wearing clothes, costume, "
             "mascot suit, cosplay, group of animals, several animals, many animals, "
             "two animals, repeating pattern, grid of animals, border, frame")

# "chibi" and "friendly oversized glossy eyes" pull SD1.5 toward human faces on
# birds, fish and primates. Keep the cute proportions but forbid the face swap.
# These go in the NEGATIVE prompt, so they must all be things to avoid.
ANTI_ANTHRO = (", human face, human eyes, human nose, human mouth, human lips, "
               "human hands, human ears, human skin, wig, human hair")
# ...and the corresponding push TOWARD real animal anatomy in the positive prompt.
ANATOMY_POS = (", correct animal face, natural muzzle and beak shapes, "
               "species-accurate fur, feathers or scales")


def _concretise(desc):
    low = desc
    for a, b in NOUN_FIX:
        if low.startswith(a + " ") or (" " + a + " ") in low:
            low = low.replace(a + " ", b + " ", 1)
    return low


def _article(desc):
    """'one ' + desc without producing 'one a tarsier'."""
    d = desc.strip()
    for art in ("a ", "an ", "the "):
        if d.lower().startswith(art):
            return "one " + d[len(art):]
    return "one " + d


# Species where even the concrete noun is wrong or too vague. Each states the
# real animal in plain words a 5-year-old knows.
DESC_OVERRIDE = {
    "mammal_tarsier":
        "Philippine tarsier, a tiny furry primate with enormous round eyes, long "
        "thin fingers and a long tufted tail",
    "bird_celestial_monarch":
        "Celestial monarch, a small songbird with a bright blue crest, a yellow "
        "patch under its chin and a white belly",
    "reptile_sierra_madre_monitor":
        "Northern Sierra Madre forest monitor, a large lizard with dark scaly skin "
        "dotted with yellow spots, a long neck and a long forked tongue",
    "reptile_parvoscincus_leucospilos":
        "Parvoscincus leucospilos, a tiny slender brown skink with pale white spots "
        "and very short legs",
    "amphibian_platymantis_diesmosi":
        "Platymantis diesmosi, a single small brown forest frog with moist smooth "
        "skin and long folded hind legs",
    "mammal_tarsier":
        "a tarsier, a small wild primate with enormous round glassy eyes, bare "
        "brown-gray fur, tiny hands with long thin fingers and a thin hairless tail",
    "bird_sulu_boobook":
        "a small brown owl with a round facial disk, large yellow eyes, a hooked "
        "beak and feathery ear tufts",
    "fish_sinarapan":
        "a tiny slender silver minnow-like fish with a single small dorsal fin and "
        "a forked tail",
    "bird_blue_paradise_flycatcher":
        "a single small blue songbird with a curled crest, a pale belly and a short "
        "pointed beak, perched alone",
    "bird_flame_breasted_fruit_dove":
        "a single plump dove with a bright orange-red breast and green wings, "
        "perched alone",
    "bird_cebu_flowerpecker":
        "a single tiny black and white bird with a red eye and a yellow patch on "
        "its side, alone on a bare twig",
}


def workflow(desc, seed, prefix, group=None):
    if group == "butterfly":
        # The generic "full body / all extremities" phrasing makes SD1.5 draw a
        # butterfly perched in profile: tall and narrow, which is unreadable as a
        # sticker. State the dorsal spread-wing pose explicitly instead.
        tail = desc.split(" with ", 1)
        subject = BUTTERFLY_POSE + (", " + tail[1] if len(tail) > 1 else "")
        neg = NEG + BUTTERFLY_NEG + HUMAN_NEG + ANTI_ANTHRO
    else:
        subject = f"{_article(_concretise(desc))}, full body centered, all extremities visible"
        neg = NEG + HUMAN_NEG + ANTI_ANTHRO
    positive = (subject + ANATOMY_POS + ", compact cute "
                "chibi proportions, friendly oversized glossy eyes with catchlights, soft "
                "hand-painted children's storybook illustration, subtle painterly brush "
                "texture, muted Philippine forest earth tones with selective saturation, "
                "clean silhouette, isolated on plain pure white staging background, sticker "
                "asset, square composition, subject fills 75 percent of canvas, educational "
                "and child-friendly, high quality, "
                # Keep the animal airborne so nothing is drawn under it to perch on.
                "floating in empty white space, no perch, nothing beneath the body")
    return {
        "3": {"inputs": {"seed": seed, "steps": 28, "cfg": 7.0, "sampler_name": "dpmpp_2m",
                         "scheduler": "karras", "denoise": 1, "model": ["4", 0],
                         "positive": ["6", 0], "negative": ["7", 0],
                         "latent_image": ["5", 0]}, "class_type": "KSampler"},
        "4": {"inputs": {"ckpt_name": "dreamshaper_8.safetensors"},
              "class_type": "CheckpointLoaderSimple"},
        "5": {"inputs": {"width": 512, "height": 512, "batch_size": 1},
              "class_type": "EmptyLatentImage"},
        "6": {"inputs": {"text": positive, "clip": ["4", 1]}, "class_type": "CLIPTextEncode"},
        "7": {"inputs": {"text": neg, "clip": ["4", 1]}, "class_type": "CLIPTextEncode"},
        "8": {"inputs": {"samples": ["3", 0], "vae": ["4", 2]}, "class_type": "VAEDecode"},
        "9": {"inputs": {"filename_prefix": prefix, "images": ["8", 0]}, "class_type": "SaveImage"},
    }


def load_state():
    if STATE.exists():
        return json.loads(STATE.read_text())
    return {}


def save_state(s):
    STATE.parent.mkdir(parents=True, exist_ok=True)
    STATE.write_text(json.dumps(s, indent=1, sort_keys=True))


def generate(todo, tok, timeout_s=600):
    OUT.mkdir(parents=True, exist_ok=True)
    st = load_state()
    species = json.loads(SPECIES_JSON.read_text())
    done = failed = 0
    for sid in todo:
        if sid in st and (OUT / (sid + ".png")).exists():
            continue
        rec = species[sid]
        seed, desc = rec["seed"], rec["desc"]
        group = sid.split("_")[0]
        desc = DESC_OVERRIDE.get(sid, desc)
        try:
            pid = post("/prompt", {"prompt": workflow(desc, seed, "endemic/" + sid, group)}, tok)["prompt_id"]
        except Exception as e:
            print(f"SUBMIT-FAIL {sid}: {e}", flush=True)
            st[sid] = {"status": "submit-failed", "error": str(e)[:200]}
            save_state(st); failed += 1; continue
        t0 = time.time()
        h = None
        while True:
            try:
                h = json.load(get("/history/" + pid, tok))
            except Exception as e:
                st[sid] = {"status": "poll-failed", "error": str(e)[:200]}
                save_state(st); failed += 1; print(f"POLL-FAIL {sid}: {e}", flush=True); h = None; break
            if pid in h:
                break
            if time.time() - t0 > timeout_s:
                st[sid] = {"status": "timeout"}
                save_state(st); failed += 1; print(f"TIMEOUT {sid}", flush=True); h = None; break
            time.sleep(2)
        if h is None:
            continue
        imgs = []
        for output in h[pid]["outputs"].values():
            imgs += output.get("images", [])
        if not imgs:
            st[sid] = {"status": "no-output"}
            save_state(st); failed += 1; print(f"NO-OUTPUT {sid}", flush=True); continue
        im = imgs[0]
        try:
            data = get("/view?" + urllib.parse.urlencode(im), tok).read()
        except Exception as e:
            st[sid] = {"status": "download-failed", "error": str(e)[:200]}
            save_state(st); failed += 1; print(f"DL-FAIL {sid}: {e}", flush=True); continue
        (OUT / (sid + ".png")).write_bytes(data)
        st[sid] = {"status": "ok", "prompt_id": pid, "filename": im["filename"],
                   "bytes": len(data), "seed": seed}
        save_state(st); done += 1
        print(f"OK {sid} pid={pid} {len(data)}b {time.time()-t0:.1f}s", flush=True)
    return done, failed


if __name__ == "__main__":
    args = sys.argv[1:]
    species = json.loads(SPECIES_JSON.read_text())
    todo = args or sorted(species)
    # optional numeric cap for staged runs
    cap = int(os.environ.get("CAP", "0"))
    if cap:
        todo = [s for s in todo if s not in load_state() or not (OUT / (s + ".png")).exists()][:cap]
    d, f = generate(todo, token())
    print(f"done={d} failed={f} total_ok={sum(1 for v in load_state().values() if v.get('status')=='ok')}")
