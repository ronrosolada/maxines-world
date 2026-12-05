# Maxine's World — Current State & Release Handoff

**Document baseline:** 2026-12-04
**Main tip at baseline:** `dd3d0940` (`chore(t8.4b): drop tracked .superpowers scratch reports (#65)`)
**Repository:** Gitea `ronrosolada/maxines-world` (source of truth, port 2222);
GitHub is a mirror.
**App id:** `com.maxinesworld.app` · **minSdk 26 / target 35**
**Versioning:** derived from git tags (`versionCode = major*10000 + minor*100 + patch`).
Latest release tag at baseline: `v0.83.0`. Last APK actually shipped to the
tablet: versionCode `384`.

This file describes how the project is built, tested, and released **now**. The
per-release narrative lives in [`CHANGELOG.md`](CHANGELOG.md); dated review and
audit reports live under `docs/` and are evidence of past sign-off, not
descriptions of current code.

## What the app is

An offline-first K–3 learning app for one child: bundled lesson content, narrated
activities, reward breaks, a living sanctuary, and a caregiver-gated parent
dashboard. Lessons and mini-games are bundled; optional video lessons stream from
the household LAN (`maxines.home`). No accounts, no cloud sync, no telemetry.

Key boundaries:

- **Content pack** — `android/app/src/main/assets/content-pack/` (358 lessons),
  validated by `:app:verifyPlayableContent` and the educator-approval gate. An
  approval binds to the SHA-256 of the exact lesson bytes; editing an approved
  lesson fails the gate until a human re-reviews it (`docs/plans/maxines-world-review-plan-2026-12-04.md`, T7.6).
- **Media** — 237 optional videos with five-question memory checks (4/5 to pass),
  resolved only against configured household hosts (`docs/optional-video-media.md`).
- **Rewards** — stars, coins, badges, village energy, and reward-break entitlements
  with a day-pass cap and midnight credit; entitlement logic lives in
  `engine-minigame`.
- **Parent access** — PIN gate with persisted attempt counting, lockout that
  survives reboot, and session revocation on leaving the dashboard.
- **Database** — Room schema **v14** with additive migrations. Never delete a
  shipped `schemas/N.json` or lower the version.

## Build and test

Requirements: JDK 17, Android SDK (compileSdk 35), Python 3.11+.

The gate is one script — it mirrors `.github/workflows/ci.yml` (content gates,
python tooling tests, assemble + lint, schema immutability, unit tests) and
refuses to run on a dirty tree:

```bash
tools/check-local.sh
```

Paste the last 30 lines of its output in every PR. With an emulator attached:

```bash
WITH_DEVICE=1 tools/check-local.sh
```

`./gradlew check assembleRelease` additionally runs the release gates, including
`verifyPlayableContent` and the offline mini-game isolation gate.

Content tooling tests (no Android SDK needed):

```bash
PYTHONPATH=android:android/tools python3 -m unittest discover -s android/tools -p 'test_*.py'
```

Python content tools live in `android/tools/`; content/media-mutating tools are
dry-run by default and require `--write` (see `archive/legacy-tools/README.md`).

Instrumentation builds need bounded Gradle resources on this workstation:

```bash
./gradlew --stop
./gradlew :app:assembleDebugAndroidTest \
  -Dorg.gradle.jvmargs='-Xmx8192m -XX:MaxMetaspaceSize=1536m -Dfile.encoding=UTF-8' \
  --max-workers=2 --no-parallel
```

## Release

1. Land everything on `main`; confirm the full gate above is green.
2. Tag the release commit `v<major>.<minor>.<patch>` and push the tag. The
   `release-gate.yml` workflow refuses to certify a tag unless every playable
   lesson is approved, tests/lint/content gates pass, CI concluded green on the
   same commit, and versionCode increased over the previous tag.
3. On the workstation with the signing keystore, from a clean checkout at the
   tag commit, run `EXPECTED_CERT_SHA256=<cert> tools/release-local.sh vX.Y.Z`.
   The script refuses a dirty tree, a HEAD that is not the tag commit, a
   missing or failed release-gate run for that exact SHA, a missing or
   mismatched signer certificate, and a versionCode that is not newer than the
   served APK. It builds the signed APK from the tagged commit, stages
   `releases/vX.Y.Z/{app-release.apk,app-release.apk.sha256}` on the content
   server, verifies the staged SHA-256, atomically repoints both OTA symlinks
   (`/app-release.apk` and `/media/app-release.apk`, with their sidecars),
   re-fetches them, and prints the release record.
4. The publish only switches the symlinks; the previous `releases/<tag>/`
   directory stays in place as the rollback. Install on the tablet in place and
   confirm progress survives the upgrade.

Release builds are hard-gated on an exact `v*` tag. The only bypasses are the
`releaseSmoke` build type and `-PallowUntaggedRelease=true` for local smoke only;
`-PallowUntaggedRelease=true` also forces the release signing config off, so a
rehearsal build cannot produce a signed, shippable artifact.

## Known state and open items

- No `v*` tag has been pushed since `v0.83.0`; the review-plan work (Phases 1–8)
  is on `main` but has not been released to the tablet.
- The catalog signing key lives at
  `~/.config/maxines-world/catalog-signing-key.pem`. **Back it up with the other
  household secrets** — losing it means shipping a new app build with a new
  public key.
- 15 of 358 lessons carry `reviewedAt` but no `contentReview.date`. They are
  otherwise complete; treat this as a metadata cleanup, not a content gap.
- English Q4 remains intentionally deferred until source curriculum exists and
  is independently reviewed. A scope boundary, not a placeholder.
- Compose stays on the 1.7 line (BOM 2024.12.01): the 1.8 line changed IME inset
  propagation and broke the PIN keypad UI test under injected insets.
- The app has not yet been exercised on a physical device in a real child
  session; emulator coverage is complete but physical validation remains the
  final product check.
