#!/usr/bin/env bash
set -euo pipefail

# ─────────────────────────────────────────────────────────────────────────────
# bump_and_release.sh — signed release + OTA publish
#
# Order matters: verify the signer and versionCode BEFORE creating the tag, so a
# bad build never becomes an immutable ref. The only artifact published is the
# signed release APK plus its .sha256 sidecar; the debug APK is never published.
#
# Usage:
#   ./tools/bump_and_release.sh v0.84.0 ["Release title"] [--dry-run]
#
# Required env (or tools/release-cert.sha256 for the fingerprint):
#   ANDROID_HOME          — SDK root (aapt2/apksigner live under build-tools/)
#   EXPECTED_CERT_SHA256  — signing-cert SHA-256, lowercase hex, no colons
# Optional:
#   PUBLISH_GITHUB=1      — also create the GitHub release (GitHub is a mirror;
#                           Gitea at :2222 is canonical). Off by default.
# ─────────────────────────────────────────────────────────────────────────────

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DRY_RUN=0
ARGS=()
for arg in "$@"; do
    case "$arg" in
        --dry-run) DRY_RUN=1 ;;
        *) ARGS+=("$arg") ;;
    esac
done

run() {
    if [ "$DRY_RUN" -eq 1 ]; then
        echo "  [dry-run] $*"
    else
        "$@"
    fi
}

if [ "${#ARGS[@]}" -lt 1 ]; then
    echo "Usage: ./tools/bump_and_release.sh <new_version_tag> [release_title] [--dry-run]"
    echo "Example: ./tools/bump_and_release.sh v0.84.0 \"Maxine's World v0.84.0\""
    exit 1
fi
NEW_TAG="${ARGS[0]}"
if [ "${#ARGS[@]}" -ge 2 ]; then
    TITLE="${ARGS[1]}"
else
    TITLE="Maxine's World ${NEW_TAG}"
fi

: "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK root}"
: "${JAVA_HOME:?set JAVA_HOME to the JDK 17 used for the build}"

EXPECTED_CERT_SHA256="${EXPECTED_CERT_SHA256:-$(tr -d '[:space:]:' < "$ROOT/tools/release-cert.sha256" 2>/dev/null || true)}"
if [ -z "${EXPECTED_CERT_SHA256}" ]; then
    echo "❌ EXPECTED_CERT_SHA256 is unset and tools/release-cert.sha256 is missing."
    echo "   Write the signing certificate's SHA-256 digest (public, not a secret)."
    exit 1
fi

BUILD_TOOLS="$(ls -d "$ANDROID_HOME"/build-tools/* 2>/dev/null | sort -V | tail -1 || true)"
if [ -z "$BUILD_TOOLS" ]; then
    echo "❌ No build-tools directory under ANDROID_HOME=$ANDROID_HOME"
    exit 1
fi
APKSIGNER="$BUILD_TOOLS/apksigner"
AAPT2="$BUILD_TOOLS/aapt2"

echo "🔍 Checking the working tree and fast-forwarding main..."
if [ -n "$(git -C "$ROOT" status --porcelain --untracked-files=no)" ]; then
    echo "❌ Working tree has uncommitted changes. Commit or stash before releasing."
    git -C "$ROOT" status --short --untracked-files=no
    exit 1
fi
UNTRACKED="$(git -C "$ROOT" ls-files --others --exclude-standard | wc -l | tr -d ' ')"
if [ "$UNTRACKED" != "0" ]; then
    echo "⚠️  ${UNTRACKED} untracked file(s) present; they are not part of the release build."
fi
BRANCH="$(git -C "$ROOT" rev-parse --abbrev-ref HEAD)"
if [ "${ALLOW_NON_MAIN:-0}" != "1" ] && [ "$BRANCH" != "main" ]; then
    echo "❌ Releases are built from main (currently on ${BRANCH}). Set ALLOW_NON_MAIN=1 only for a dry run."
    exit 1
fi
run git -C "$ROOT" fetch --tags origin
run git -C "$ROOT" merge --ff-only origin/main

echo "🔢 Deriving versionCode from the full clone..."
cd "$ROOT/android"
COMMIT_COUNT="$(git -C "$ROOT" rev-list --count HEAD)"
echo "  versionCode = ${COMMIT_COUNT}"

echo "🚀 Building the signed release APK..."
run ./gradlew assembleRelease --no-daemon

RELEASE_APK="$ROOT/android/app/build/outputs/apk/release/app-release.apk"
if [ "$DRY_RUN" -eq 0 ] && [ ! -f "$RELEASE_APK" ]; then
    echo "❌ $RELEASE_APK not found."
    exit 1
fi

echo "🔏 Verifying the signer against the pinned certificate..."
if [ "$DRY_RUN" -eq 1 ]; then
    echo "  [dry-run] $APKSIGNER verify --print-certs $RELEASE_APK | grep -qi $EXPECTED_CERT_SHA256"
elif ! "$APKSIGNER" verify --print-certs "$RELEASE_APK" | grep -qi "$EXPECTED_CERT_SHA256"; then
    echo "❌ Signer mismatch: APK is not signed with the pinned certificate."
    exit 1
fi

if [ "$DRY_RUN" -eq 1 ]; then
    BUILT_VERSION_CODE="(dry-run)"
    echo "  [dry-run] versionCode read from $RELEASE_APK"
else
    BUILT_VERSION_CODE="$("$AAPT2" dump badging "$RELEASE_APK" | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p")"
    if [ -z "$BUILT_VERSION_CODE" ]; then
        echo "❌ Could not read versionCode from the built APK."
        exit 1
    fi
    echo "  built versionCode = ${BUILT_VERSION_CODE}"
fi

CONTENT_HOST="${CONTENT_HOST:-maxines.home}"

echo "🌐 Comparing against the currently served APK..."
SERVED_TMP="$(mktemp)"
trap 'rm -f "$SERVED_TMP"' EXIT
if [ "$DRY_RUN" -eq 1 ]; then
    echo "  [dry-run] curl http://${CONTENT_HOST}/app-release.apk and compare versionCode > ${BUILT_VERSION_CODE}"
elif curl -fsS --max-time 20 "http://${CONTENT_HOST}/app-release.apk" -o "$SERVED_TMP"; then
    SERVED_VERSION_CODE="$("$AAPT2" dump badging "$SERVED_TMP" | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p")"
    echo "  served versionCode = ${SERVED_VERSION_CODE:-unknown}"
    if [ -n "$SERVED_VERSION_CODE" ] && [ "$BUILT_VERSION_CODE" -le "$SERVED_VERSION_CODE" ]; then
        echo "❌ Refusing to publish: ${BUILT_VERSION_CODE} is not newer than the served ${SERVED_VERSION_CODE}."
        echo "   Fetch the full history (versionCode is the commit count)."
        exit 1
    fi
else
    echo "⚠️  Could not fetch the served APK; skipping the monotonicity comparison."
fi

echo "🧾 Writing the SHA-256 sidecar..."
APK_NAME="$(basename "$RELEASE_APK")"
if [ "$DRY_RUN" -eq 1 ]; then
    echo "  [dry-run] ( cd $(dirname "$RELEASE_APK") && sha256sum ${APK_NAME} > ${APK_NAME}.sha256 )"
else
    ( cd "$(dirname "$RELEASE_APK")" && sha256sum "$APK_NAME" > "${APK_NAME}.sha256" )
fi

# The NAS answers on 10.10.10.5; DreamNAS also serves OTA content on ${CONTENT_HOST}
# through the content vhost, which is why the echo and the ssh target differ.
echo "🌐 Deploying the APK and sidecar to DreamNAS (ssh 10.10.10.5, served as ${CONTENT_HOST})..."
CONTENT_DIR="/mnt/user/appdata/maxines-world-content/server/content"
run scp "$RELEASE_APK" "root@10.10.10.5:${CONTENT_DIR}/app-release.apk"
run scp "${RELEASE_APK}.sha256" "root@10.10.10.5:${CONTENT_DIR}/app-release.apk.sha256"
run ssh root@10.10.10.5 "cp ${CONTENT_DIR}/app-release.apk ${CONTENT_DIR}/media/app-release.apk && cp ${CONTENT_DIR}/app-release.apk.sha256 ${CONTENT_DIR}/media/app-release.apk.sha256"

echo "🏷️  Creating and pushing the tag ${NEW_TAG} (only after verification)..."
run git -C "$ROOT" tag -a "$NEW_TAG" -m "Release $NEW_TAG"
run git -C "$ROOT" push origin "$NEW_TAG"

if [ "${PUBLISH_GITHUB:-0}" = "1" ]; then
    echo "📦 Publishing the GitHub mirror release..."
    run gh release create "$NEW_TAG" "$RELEASE_APK" "${RELEASE_APK}.sha256" \
        --title "$TITLE" --generate-notes
else
    echo "ℹ️  Skipping the GitHub release (PUBLISH_GITHUB=1 to enable; Gitea is canonical)."
fi

echo "✅ Verifying the served response..."
if [ "$DRY_RUN" -eq 0 ]; then
    curl -fsSI "http://${CONTENT_HOST}/app-release.apk" | head -5
fi

echo "🎉 Release ${NEW_TAG} verified and deployed."