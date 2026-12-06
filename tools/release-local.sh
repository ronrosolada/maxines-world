#!/usr/bin/env bash
# release-local.sh — sign and publish exactly one existing release tag.
#
# Usage: tools/release-local.sh vX.Y.Z [--first-install]
#
# Gate order, each step refusing on its own:
#   1. clean working tree; HEAD is the tag's commit
#   2. the tag's release-gate run succeeded on the mirror for that exact SHA
#   3. signed build; versionCode comes from the tag, never from a commit count
#   4. exactly one signer, whose SHA-256 certificate digest matches the pin
#   5. package identity plus a versionCode newer than the served APK
#   6. stage to releases/<tag>/ on the NAS, then repoint the OTA symlinks
#   7. fetch both served URLs and compare SHA-256
#
# Publishing touches the live content server. Refused runs are harmless: they
# make zero ssh/scp calls. This script never creates tags, commits, or pushes.
#
# Environment:
#   EXPECTED_CERT_SHA256  signing-cert SHA-256, lowercase hex, no colons
#                         (falls back to tools/release-cert.sha256)
#   MIRROR_REPO           default ronrosolada/maxines-world
#   CONTENT_HOST          default maxines.home
#   NAS_HOST              default root@10.10.10.5
#   CONTENT_DIR           default /mnt/user/appdata/maxines-world-content/server/content
#   APKSIGNER / AAPT2     optional overrides; otherwise ANDROID_HOME build-tools
#                         is used when present, otherwise PATH lookup

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

TAG=""
FIRST_INSTALL=0

usage() {
    echo "usage: tools/release-local.sh vX.Y.Z [--first-install]" >&2
}

die() {
    echo "release-local: $*" >&2
    exit 1
}

while [ "$#" -gt 0 ]; do
    case "$1" in
        --first-install) FIRST_INSTALL=1; shift ;;
        -h|--help) usage; exit 0 ;;
        -*) usage; die "unknown option: $1" ;;
        *)
            [ -z "$TAG" ] || { usage; die "only one release tag may be given"; }
            TAG="$1"
            shift
            ;;
    esac
done

[ -n "$TAG" ] || { usage; exit 1; }

if ! [[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    die "tag '$TAG' is not vX.Y.Z; release-local only releases explicit semantic tags"
fi
VERSION="${TAG#v}"

# ── signing-certificate pin ───────────────────────────────────────────────────
if [ -z "${EXPECTED_CERT_SHA256:-}" ] && [ -f "$ROOT/tools/release-cert.sha256" ]; then
    EXPECTED_CERT_SHA256="$(tr -d '[:space:]:' < "$ROOT/tools/release-cert.sha256")"
fi
if ! [[ "${EXPECTED_CERT_SHA256:-}" =~ ^[0-9a-f]{64}$ ]]; then
    die "EXPECTED_CERT_SHA256 must be exactly 64 lowercase hex characters (set the env pin or tools/release-cert.sha256)"
fi

# ── 1. clean tree at the tag commit ───────────────────────────────────────────
DIRTY="$(git status --porcelain --untracked-files=no)"
if [ -n "$DIRTY" ]; then
    echo "release-local: working tree is dirty; commit or stash before releasing." >&2
    printf '%s\n' "$DIRTY" >&2
    exit 1
fi

if ! TAG_SHA="$(git rev-parse --verify --quiet "refs/tags/${TAG}^{commit}")"; then
    die "tag ${TAG} does not exist (or is not a commit tag); push the tag first, this script never creates tags"
fi
HEAD_SHA="$(git rev-parse HEAD)"
if [ "$HEAD_SHA" != "$TAG_SHA" ]; then
    die "HEAD ${HEAD_SHA} is not the tagged commit ${TAG_SHA}; check out ${TAG} first"
fi
SHA="$HEAD_SHA"

# ── tool resolution ──────────────────────────────────────────────────────────
BUILD_TOOLS=""
if [ -n "${ANDROID_HOME:-}" ]; then
    BUILD_TOOLS="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d -printf '%f\n' 2>/dev/null | sort -V | tail -1 || true)"
    BUILD_TOOLS="${BUILD_TOOLS:+$ANDROID_HOME/build-tools/$BUILD_TOOLS}"
fi
APKSIGNER="${APKSIGNER:-${BUILD_TOOLS:+$BUILD_TOOLS/apksigner}}"
APKSIGNER="${APKSIGNER:-apksigner}"
AAPT2="${AAPT2:-${BUILD_TOOLS:+$BUILD_TOOLS/aapt2}}"
AAPT2="${AAPT2:-aapt2}"

for bin in gh curl ssh scp sha256sum python3 "$APKSIGNER" "$AAPT2"; do
    command -v "$bin" >/dev/null 2>&1 || die "required command not found: $bin"
done
[ -x "$ROOT/android/gradlew" ] || die "android/gradlew is missing or not executable"

# ── 2. the tag's release-gate run must be green for this exact SHA ───────────
MIRROR_REPO="${MIRROR_REPO:-ronrosolada/maxines-world}"
if ! GATE_JSON="$(gh run list -R "$MIRROR_REPO" --workflow release-gate.yml --commit "$SHA" --limit 20 --json databaseId,headSha,status,conclusion,event)"; then
    die "could not query release-gate runs on ${MIRROR_REPO}"
fi
if ! GATE_RUN="$(printf '%s' "$GATE_JSON" | python3 -c 'import json, sys
try:
    runs = json.load(sys.stdin)
except json.JSONDecodeError:
    sys.exit("release-local: gh run list did not return parseable JSON; refusing")
sha = sys.argv[1]
ids = [int(r["databaseId"]) for r in runs if isinstance(r, dict) and r.get("headSha") == sha and r.get("status") == "completed" and r.get("conclusion") == "success" and r.get("event") == "push"]
if not ids:
    sys.exit("release-local: no successful release-gate push run for " + sha + "; refusing")
print(max(ids))' "$SHA")"; then
    exit 1
fi
echo "release-gate run ${GATE_RUN} succeeded for ${SHA}"

# ── 3. build the signed APK from the tagged commit ───────────────────────────
BUILD_DIR="$ROOT/android/app/build/outputs/apk/release"
APK="$BUILD_DIR/app-release.apk"
rm -f "$APK" "$BUILD_DIR/app-release.apk.sha256"
( cd "$ROOT/android" && ./gradlew :app:assembleRelease --no-daemon )
[ -f "$APK" ] || die "build did not produce ${APK}"

# ── 4. exactly one signer with the pinned certificate ────────────────────────
if ! CERTS="$("$APKSIGNER" verify --print-certs "$APK")"; then
    die "apksigner verify failed on the built APK"
fi
SIGNER_DIGESTS="$(printf '%s\n' "$CERTS" | python3 -c '
import re, sys

digests = set()
malformed = []
pattern = re.compile(
    r"^(?:Signer #[0-9]+|V[0-9]+ Signer:) certificate SHA-256 digest: ([0-9A-Fa-f]{64})$"
)
for line in sys.stdin:
    line = line.rstrip("\n")
    match = pattern.match(line)
    if match:
        digests.add(match.group(1).lower())
    elif "certificate SHA-256 digest:" in line:
        malformed.append(line)
if malformed:
    sys.stderr.write("malformed certificate SHA-256 digest line: " + malformed[0] + "\n")
    sys.exit(2)
print("\n".join(sorted(digests)))
')" || die "apksigner returned a malformed certificate SHA-256 digest"
SIGNER_COUNT="$(printf '%s\n' "$SIGNER_DIGESTS" | awk 'NF { count += 1 } END { print count + 0 }')"
[ "$SIGNER_COUNT" = "1" ] || die "the APK must have exactly one signer (found ${SIGNER_COUNT}); refusing a multi-signed or digest-less artifact"
LOCAL_CERT="$(printf '%s\n' "$SIGNER_DIGESTS" | sed -n '1p')"
if [ "$LOCAL_CERT" != "$EXPECTED_CERT_SHA256" ]; then
    die "signer certificate ${LOCAL_CERT} does not match EXPECTED_CERT_SHA256 ${EXPECTED_CERT_SHA256}"
fi

# ── 5. package identity and a monotonic versionCode ──────────────────────────
BADGING="$("$AAPT2" dump badging "$APK")"
PKG_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
VERSION_CODE="$(printf '%s\n' "$BADGING" | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p")"
VERSION_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/^package:.*versionName='\([^']*\)'.*/\1/p")"

[ "$PKG_NAME" = "com.maxinesworld.app" ] || die "built package '${PKG_NAME}' is not com.maxinesworld.app"
[ "$VERSION_NAME" = "$VERSION" ] || die "built versionName '${VERSION_NAME}' does not match tag ${TAG}"
if ! [[ "$VERSION_CODE" =~ ^[0-9]+$ ]]; then
    die "could not read the built versionCode; refusing to compare against the served APK"
fi

: "${CONTENT_HOST:=maxines.home}"
SERVED_APK="$(mktemp)"
trap 'rm -f "$SERVED_APK"' EXIT
SERVED_CODE=""
if curl -fsS --max-time 20 "http://${CONTENT_HOST}/app-release.apk" -o "$SERVED_APK" 2>/dev/null; then
    SERVED_BADGING="$("$AAPT2" dump badging "$SERVED_APK" 2>/dev/null || true)"
    SERVED_CODE="$(printf '%s\n' "$SERVED_BADGING" | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p")"
fi
if ! [[ "${SERVED_CODE:-}" =~ ^[0-9]+$ ]]; then
    if [ "$FIRST_INSTALL" -eq 1 ]; then
        echo "first install: served APK version unreadable; skipping the monotonic comparison"
        SERVED_CODE=""
    else
        die "cannot read the served APK versionCode from http://${CONTENT_HOST}/app-release.apk; refusing to publish (--first-install bypasses this only for a real first install)"
    fi
fi
if [ -n "$SERVED_CODE" ] && [ "$VERSION_CODE" -le "$SERVED_CODE" ]; then
    die "versionCode ${VERSION_CODE} is not newer than the served versionCode ${SERVED_CODE}; refusing to publish"
fi

# ── 6. stage to the NAS, verify the sidecar, repoint the OTA symlinks ────────
SIGNED_SHA="$(sha256sum "$APK" | awk '{print $1}')"
( cd "$BUILD_DIR" && sha256sum app-release.apk > app-release.apk.sha256 )

UNSIGNED_SHA="not built (signed at build)"
if [ -f "$BUILD_DIR/app-release-unsigned.apk" ]; then
    UNSIGNED_SHA="$(sha256sum "$BUILD_DIR/app-release-unsigned.apk" | awk '{print $1}')"
fi

: "${NAS_HOST:=root@10.10.10.5}"
: "${CONTENT_DIR:=/mnt/user/appdata/maxines-world-content/server/content}"
RELEASE_DIR="releases/${TAG}"

echo "staging ${TAG} (${SIGNED_SHA}) to ${NAS_HOST}:${CONTENT_DIR}/${RELEASE_DIR}"
# shellcheck disable=SC2029  # client-side expansion is intended; arguments are single-quoted
if ! ssh "$NAS_HOST" "mkdir -p '${CONTENT_DIR}/${RELEASE_DIR}' '${CONTENT_DIR}/media'"; then
    die "could not create ${CONTENT_DIR}/${RELEASE_DIR} on ${NAS_HOST}"
fi
if ! scp "$APK" "$NAS_HOST:${CONTENT_DIR}/${RELEASE_DIR}/app-release.apk"; then
    die "scp of the signed APK failed; nothing was switched"
fi
if ! scp "$BUILD_DIR/app-release.apk.sha256" "$NAS_HOST:${CONTENT_DIR}/${RELEASE_DIR}/app-release.apk.sha256"; then
    die "scp of the APK sidecar failed; nothing was switched"
fi
# shellcheck disable=SC2029  # client-side expansion is intended; arguments are single-quoted
if ! ssh "$NAS_HOST" "cd '${CONTENT_DIR}/${RELEASE_DIR}' && sha256sum -c app-release.apk.sha256"; then
    die "the staged APK does not match its sidecar on the NAS; nothing was switched"
fi

switch_link() {
    local dir="$1"
    local target="$2"
    local name="$3"
    # shellcheck disable=SC2029  # client-side expansion is intended; arguments are single-quoted
    if ! ssh "$NAS_HOST" "cd '${CONTENT_DIR}/${dir}' && ln -sfn '${target}' '.${name}.tmp' && mv -T '.${name}.tmp' '${name}'"; then
        die "could not repoint ${dir}/${name} to ${target}"
    fi
}

switch_link "." "${RELEASE_DIR}/app-release.apk" "app-release.apk"
switch_link "." "${RELEASE_DIR}/app-release.apk.sha256" "app-release.apk.sha256"
switch_link "media" "../${RELEASE_DIR}/app-release.apk" "app-release.apk"
switch_link "media" "../${RELEASE_DIR}/app-release.apk.sha256" "app-release.apk.sha256"

# ── 7. both served URLs must return the exact signed bytes ───────────────────
for url in "http://${CONTENT_HOST}/app-release.apk" "http://${CONTENT_HOST}/media/app-release.apk"; do
    if ! SERVED_HASH="$(curl -fsS --max-time 60 "$url" | sha256sum | awk '{print $1}')"; then
        die "could not fetch ${url} after publish"
    fi
    if [ "$SERVED_HASH" != "$SIGNED_SHA" ]; then
        die "${url} serves sha256 ${SERVED_HASH}, expected ${SIGNED_SHA}"
    fi
    echo "verified ${url} sha256 ${SIGNED_SHA}"
done
for url in "http://${CONTENT_HOST}/app-release.apk.sha256" "http://${CONTENT_HOST}/media/app-release.apk.sha256"; do
    if ! SERVED_SIDECAR="$(curl -fsS --max-time 20 "$url" | awk '{print $1; exit}')"; then
        die "could not fetch ${url} after publish"
    fi
    if [ "$SERVED_SIDECAR" != "$SIGNED_SHA" ]; then
        die "${url} advertises sha256 ${SERVED_SIDECAR}, expected ${SIGNED_SHA}"
    fi
done

echo
echo "release record"
echo "  tag: ${TAG}"
echo "  source: ${SHA}"
echo "  release-gate run: ${GATE_RUN}"
echo "  unsigned apk sha256: ${UNSIGNED_SHA}"
echo "  signed apk sha256: ${SIGNED_SHA}"
echo "  signer certificate sha256: ${EXPECTED_CERT_SHA256}"
echo "  staged: ${NAS_HOST}:${CONTENT_DIR}/${RELEASE_DIR}"
echo "  served: http://${CONTENT_HOST}/app-release.apk sha256 ${SIGNED_SHA}"
echo "  served: http://${CONTENT_HOST}/media/app-release.apk sha256 ${SIGNED_SHA}"
echo
echo "rollback: re-point the app-release symlinks at the previous releases/<tag>/ dir;"
echo "the previous release directory is untouched."