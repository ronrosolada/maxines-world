#!/usr/bin/env bash
# Local equivalent of .github/workflows/ci.yml. Exit 0 = gate passed.
#
# Mirrors the GitHub workflow that runs on the read-only mirror; Gitea has
# Actions disabled, so this is the only gate that runs before a PR here.
# Requires JDK 17 and a clean working tree (the build must not touch tracked
# files, especially shipped Room schemas).
#
#   tools/check-local.sh              # default gate
#   WITH_DEVICE=1 tools/check-local.sh  # also run connected Android tests
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

SHA="$(git rev-parse HEAD)"
echo "check-local: $SHA"

test -z "$(git status --porcelain)" || { echo "check-local: dirty tree — commit or stash first"; exit 1; }

REPORTS="$(mktemp -d)"
trap 'rm -rf "$REPORTS"' EXIT

echo "== schema immutability =="
SCHEMA_BASE="${SCHEMA_BASE_REF:-v0.83.0}"
if git rev-parse --verify --quiet "$SCHEMA_BASE^{}" >/dev/null; then
  python3 android/tools/check_schema_immutability.py --base-ref "$SCHEMA_BASE" --require-release-tag
else
  git fetch --tags --force origin
  python3 android/tools/check_schema_immutability.py --base-ref "$SCHEMA_BASE" --require-release-tag
fi

echo "== content schema + assets =="
python3 android/tools/content_pack_validation.py \
  --snapshot android/tools/content_pack_baseline.json \
  --asset-dir android/app/src/main/assets/content-pack/month-01/assets/vectors \
  --report "$REPORTS/content-pack-validation.json"
python3 android/tools/validate_video_checkpoints.py
python3 android/tools/validate_skill_graph.py
python3 android/tools/validate_catalog_parity.py
python3 android/tools/validate_arena_packs.py --max-length-bias 0.56
python3 android/tools/arithmetic_fact_check.py
python3 android/tools/dedupe_lesson_titles.py --check
python3 android/tools/audit_media_assessment_uniqueness.py \
  --max-duplicate-groups 103 \
  --max-template-explanations 408 \
  --max-length-bias 0.72

echo "== content semantic audit =="
python3 android/tools/content_quality_audit.py --check
python3 android/tools/content_similarity_gate.py \
  --json "$REPORTS/content-similarity.json" \
  --top 20
python3 android/tools/assessment_duplicate_gate.py
python3 android/tools/objective_pacing_audit.py \
  --check \
  --json "$REPORTS/objective-pacing.json"

echo "== python tooling tests =="
PYTHONPATH=android:android/tools python3 -m unittest discover -s android/tools -p 'test_*.py' -v

echo "== release tooling tests =="
python3 -m unittest discover -s tools/tests -p 'test_*.py' -v

cd "$ROOT/android"
J='-Dorg.gradle.jvmargs=-Xmx3g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8'

echo "== assemble + lint =="
./gradlew assembleDebug lintDebug --no-daemon "$J" --stacktrace

echo "== schemas untouched by the build =="
test -z "$(git status --porcelain --untracked-files=all -- android/core-database/schemas)"

echo "== unit tests =="
./gradlew testDebugUnitTest --no-daemon --no-parallel --max-workers=1 "$J" --stacktrace

if [[ "${WITH_DEVICE:-0}" == "1" ]]; then
  echo "== connected tests (emulator attached) =="
  ./gradlew connectedDebugAndroidTest --continue --no-daemon "$J" --stacktrace
fi

echo "check-local: PASS $SHA"