#!/usr/bin/env python3
"""Cut out generated stickers and normalise them to the app's delivery format.

For every PNG in the candidates dir this produces a 256x256 RGBA WebP with the
subject's long edge at 218 px, centred on a transparent canvas -- the exact
shape the existing 12 hand-delivered stickers use.

Usage: postprocess_stickers.py [id ...]     (no args = every PNG present)
"""
import io
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from rembg import new_session, remove

CAND = Path("/home/ron/projects/maxines-world/.hermes/endemic-sticker-candidates")
OUT = Path("/home/ron/projects/maxines-world/.hermes/stickers-final")
CANVAS = 256
SUBJECT = 218


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    ids = sys.argv[1:]
    if not ids:
        ids = sorted(p.stem for p in CAND.glob("*.png") if not p.name.startswith("smoke"))
    session = new_session("u2net")
    ok = bad = 0
    for sid in ids:
        src = CAND / (sid + ".png")
        if not src.exists():
            print(f"MISSING {sid}")
            bad += 1
            continue
        try:
            cut = remove(Image.open(src).convert("RGB"), session=session)
            alpha = np.array(cut)[..., 3]
            box = cut.getchannel("A").getbbox()
            if box is None:
                print(f"EMPTY-ALPHA {sid}")
                bad += 1
                continue
            sub = cut.crop(box)
            sub.thumbnail((SUBJECT, SUBJECT), Image.Resampling.LANCZOS)
            canvas = Image.new("RGBA", (CANVAS, CANVAS), (0, 0, 0, 0))
            canvas.alpha_composite(
                sub, ((CANVAS - sub.size[0]) // 2, (CANVAS - sub.size[1]) // 2))
            buf = io.BytesIO()
            canvas.save(buf, "WEBP", lossless=True, method=6)
            (OUT / (sid + ".webp")).write_bytes(buf.getvalue())
            opaque = (alpha > 200).mean() * 100
            print(f"OK {sid} subject={sub.size} bytes={len(buf.getvalue())} "
                  f"opaque={opaque:.1f}%")
            ok += 1
        except Exception as e:
            print(f"FAIL {sid}: {e}")
            bad += 1
    print(f"\ndone={ok} failed={bad} -> {OUT}")


if __name__ == "__main__":
    main()
