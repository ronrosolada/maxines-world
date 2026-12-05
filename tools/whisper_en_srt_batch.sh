#!/usr/bin/env bash
# Generate English SRT subtitles for Maxine's World video lessons with Whisper on DreamNAS.
#
# Resumable: lessons whose .en.srt already exists are skipped, so re-running only
# fills the gaps. One throwaway container per lesson so a single bad lesson cannot
# poison the batch.
#
# Translation note: the nav worker defaults to ggml-large-v3-q5_0.bin, which
# transcribes Tagalog verbatim instead of translating it. This batch derives a
# worker copy pinned to the full ggml-large-v3.bin, which does translate tl -> en.
#
# Run this ON DreamNAS (it needs the docker socket and the content share):
#   bash tools/whisper_en_srt_batch.sh
#   bash tools/whisper_en_srt_batch.sh /mnt/user/appdata/maxines-world-content/server/content
set -euo pipefail

CONTENT_ROOT="${1:-/mnt/user/appdata/maxines-world-content/server/content}"
MEDIA_ROOT="$CONTENT_ROOT/media"
CATALOG="$CONTENT_ROOT/catalog.json"
DATA_ROOT="${NAS_WHISPER_DATA:-/mnt/cache/appdata/nas-whisper/data}"
IMAGE="${NAS_WHISPER_IMAGE:-local/nas-whisper:3.0-rocm}"
WORKER="${NAS_WHISPER_WORKER:-/data/nas_maxine_worker.sh}"
HOST_WORKER="$DATA_ROOT/nas_one_worker.sh"

if [[ -f "$HOST_WORKER" && "$WORKER" == "/data/nas_maxine_worker.sh" ]]; then
    # q5 silently transcribes Tagalog; the full model is the only one that translates.
    sed 's|ggml-large-v3-q5_0.bin|ggml-large-v3.bin|' "$HOST_WORKER" > "$DATA_ROOT/nas_maxine_worker.sh"
fi

if [[ ! -f "$CATALOG" ]]; then
    echo "catalog not found: $CATALOG" >&2
    exit 1
fi
if [[ ! -d "$MEDIA_ROOT" ]]; then
    echo "media root not found: $MEDIA_ROOT" >&2
    exit 1
fi

python3 - "$CATALOG" <<'PY' | while IFS= read -r rel; do
import json, sys

with open(sys.argv[1]) as handle:
    catalog = json.load(handle)

for item in catalog.get("media", []):
    path = item.get("file")
    if not isinstance(path, str) or not path.endswith(".mp4"):
        continue
    # Catalog paths are relative to the content root, e.g. media/filipino/g1/lesson-1.mp4.
    if path.startswith("media/"):
        path = path[len("media/"):]
    print(path)
PY
    output="$MEDIA_ROOT/${rel%.*}.en.srt"
    if [[ -s "$output" ]]; then
        echo "skip  $rel"
        continue
    fi

    if [[ ! -f "$MEDIA_ROOT/$rel" ]]; then
        echo "missing media, skipping: $rel" >&2
        continue
    fi

    name="whisper-$(printf '%s' "$rel" | tr '/ ' '--' | tr -cd 'a-zA-Z0-9-')-$(date +%s)"
    echo "[$(date +%H:%M:%S)] start $rel"
    if docker run --rm --name "$name" \
        --device=/dev/kfd --device=/dev/dri --group-add 18 \
        -v "$DATA_ROOT:/data" \
        -v "$MEDIA_ROOT:/media" \
        "$IMAGE" \
        bash "$WORKER" "$rel"; then
        echo "done  $rel"
    else
        echo "fail  $rel (see container log above)" >&2
    fi
done