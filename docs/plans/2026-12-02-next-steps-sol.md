# Maxine's World — next 6–8 weeks

> Plan authored by **Sol** (`cx/gpt-6.2-sol` via 9router, 2026-12-02) from a verified state pack
> covering release v0.83.0, the risk register, HANDOFF.md and the CI/test surface.
> Kept verbatim below. Verification notes: the Gradle modules named here are
> `:feature-child-home` and `:feature-lesson-player` (Sol wrote them in shorthand);
> everything else matches the repository as of `d4180504`.

## 1. Start here

**Run the shipped, production-signed v0.83.0 APK on the Xiaomi tablet with Maxine and her parent before changing the app.** This is the first evidence of whether she can use it on the hardware that matters. It can expose navigation, audio, or offline failures that green emulator tests cannot. A tooling cleanup or a Compose upgrade would neither answer those questions nor give you an unchanged baseline.

If ADB is unavailable, use the existing LAN OTA with the parent and run the same session manually. If the tablet itself is unavailable, proceed with the viewport fix, but leave physical validation open and keep Compose pinned.

## 2. Horizon 1 — next 2 weeks

*Assumptions: Gradle paths below use the supplied module names; confirm with `./gradlew projects`. New test and tool names are proposed, not existing. Effort is maintainer days; parent and reviewer scheduling is separate.*

### 1. Establish the physical-device baseline — 1–2 days

- **Objective / why now:** Find what blocks a real learning session before deciding what to fix.
- **Tasks:** Verify the shipped APK with `apksigner verify --print-certs "$APK"` against the full pinned certificate fingerprint. Install via OTA or `adb install -r "$APK"`; do not clear app data or uninstall to get around a failed update. Have the parent set the PIN privately if first-run setup appears. Let Maxine choose a lesson from Playroom, complete it, and return home. Observe reading, tapping, back navigation, and whether she needs help. With Wi-Fi off, cold-start and complete a bundled activity; relaunch and check that progress persists. Separately, have the parent exercise the caregiver gate, background the app and verify reauthentication, then reconnect to the trusted LAN and play one video with its authored check.
- **Verification:** Record APK hash, app version, tablet OS, and pass/fail/not-run for each scripted step in `HANDOFF`. Record blockers without PINs, captions, or child recordings. A completed session can still have failures; an adult-only run does not close child validation.
- **If skipped:** R6 stays open, and emulator success can hide a broken home or unusable audio.

### 2. Fix small-viewport Playroom and make CI catch regressions — 2–3 days

- **Objective / why now:** Make all existing home content reachable; this is already a reproduced defect.
- **Tasks:** In `child-home`, inspect `PlayroomHomeScreen` for fixed heights and weighted children. Use one vertically scrollable content container; remove sizing assumptions that collapse below-fold sections. In `PlayroomHomeScreenTest`, test reachability by scrolling and activating existing destinations, not by asserting everything starts on-screen. Keep the tablet regression lane and add a required small-viewport run independent of the tablet pin.
- **Verification:** Run `./gradlew :child-home:connectedDebugAndroidTest` against the test configurations for 667×1067, 411×731, and 320×640 dp. Confirm actual Compose content bounds rather than relying on emulator pixel dimensions. Require zero failures in `PlayroomHomeScreenTest` at all three sizes, with all six learning areas reachable and other existing below-fold entries still actionable.
- **If skipped:** Learning areas can remain effectively missing while the tablet-pinned CI lane stays green.

### 3. Verify Filipino narration and fix only observed blockers — 1–2 days

- **Objective / why now:** Determine whether the Xiaomi's installed TTS voices work offline and are intelligible to Maxine.
- **Tasks:** In `lesson-player` and the existing TTS integration, sample bundled Filipino instructions and one English control on the tablet. Check installed voice availability, network requirements, and pronunciation. If narration is unavailable offline or unintelligible, keep the written lesson usable and make narration unavailability clear. Do not download voices from the app or silently substitute an English voice for Filipino.
- **Verification:** With Wi-Fi off after a cold start, parent and child check the same samples before and after any fix. Add `OfflineNarrationTest` for unavailable and network-required voices, and run `./gradlew :lesson-player:connectedDebugAndroidTest`. Track intelligibility and automated fallback separately; one does not prove the other.
- **If skipped:** Narration may fail silently or teach misleading pronunciation.

## 3. Horizon 2 — weeks 3–6

### 1. Ship and re-test the smallest child-facing patch — 2–3 days

- **Objective / why now:** Put verified fixes in Maxine's hands without coupling them to release-script work.
- **Tasks:** Fix reproducible session blockers first; defer polish. Preserve Room v9 unless a demonstrated fix requires an additive migration. Use the existing manual local signing and Gitea/LAN release path if the revised tooling is not ready.
- **Verification:** Require all eight CI jobs and the tag `release-gate` to pass; verify the locally signed APK against the pinned cert. Run the OTA upgrade over v0.83.0 without clearing data. Compare pre/post progress and confirm the existing caregiver PIN still works, then repeat the fixed flows and a bundled lesson offline with Maxine. If a migration is needed, add a Room migration test from the shipped v9 schema and retain all shipped schema JSONs.
- **If skipped:** Fixed code may never reach the tablet, or an upgrade regression could cost existing progress.

### 2. Start independent curriculum review with material Maxine actually uses — 2–3 days plus reviewer time

- **Objective / why now:** Separate metadata validation from independent confirmation that lessons teach and assess the intended competencies.
- **Tasks:** Request a Grade 3 DepEd reviewer now. Start with the next material the parent expects Maxine to use, including Filipino. Give the reviewer the source references, bundled JSON/SVG pairs, and authored assessments. Record lesson IDs, competency references, verdicts, and required corrections. Check answer-neutral visuals, unscored practice, and the ≥80% threshold on authored assessment only. Do not treat English Q4 as reviewed without an authoritative source.
- **Verification:** Require a dated independent review record for the stated sample. For edits, require the existing schema/assets, semantic audit, educator metadata, integrity, and tooling gates. If no reviewer is available, record the blocked scope and leave R4 open; do not imply corpus-wide approval from a sample.
- **If skipped:** Green gates can coexist with inaccurate instruction or misaligned assessment.

### 3. Align release tooling and reconstruct the changelog — 2–3 days

- **Objective / why now:** Make the next release repeatable for one maintainer.
- **Tasks:** Update `tools/bump_and_release.sh` in place or retire it with a documented replacement. Default to dry-run; validate the target tag/commit, local APK, and pinned cert; require green CI and the tag gate before publication. Publish to canonical Gitea and stage OTA files on the NAS before atomic promotion of the client-visible update. Keep GitHub mirror-only. Reconstruct 0.65.0–0.82.0 entries from tag-to-tag history; note uncertainty rather than inventing changes.
- **Verification:** Run `bash -n tools/bump_and_release.sh` if retained. Test dry-run and rejection of a wrong signer or failed gate; run the publish path twice against a disposable Gitea repo/NAS directory and confirm it does not duplicate releases or expose a partial OTA. Compare OTA and Gitea asset hashes with `sha256sum`. Check changelog headings against `git tag --list 'v0.*' --sort=version:refname` for the gap.
- **If skipped:** The script can publish to the wrong destination, and future regressions are harder to trace.

## 4. Horizon 3 — weeks 7–8 and beyond

### 1. Close child-visible art issues found in use — 1–2 days

- **Objective / why now:** Fix confusing instructional visuals before replacing decorative placeholders.
- **Tasks:** Change only SVGs the session or reviewer identified as misleading, illegible, or answer-revealing. Leave broad character and scene work in R1.
- **Verification:** Pass all content gates; replay the affected lesson on the Xiaomi and check the rendering and answer neutrality against the reported issue.
- **If skipped:** Confirmed visual confusion remains. Decorative placeholders alone do not block release.

### 2. Decide whether Compose 1.8 is worth testing — ½–1 day for the decision

- **Objective / why now:** Keep the stable build pinned unless an upgrade has a concrete benefit.
- **Tasks:** After the physical baseline and patch re-test pass, document the reason to upgrade or explicitly retain 1.7. If justified, evaluate 1.8 in an isolated branch.
- **Verification:** Confirm the release dependency resolution stays on 1.7 unless the candidate clears CI, the viewport matrix, and the Xiaomi offline lesson, navigation, and caregiver-gate checks.
- **If skipped:** Little immediate child risk if 1.7 stays pinned; an unvalidated bump carries regression risk.

## 5. Explicitly not now

- **Cosmetic coin spending:** Coins can stay visible; a purchase flow adds state and testing without fixing a learning blocker.
- **English Q4 authoring:** Wait for the authoritative curriculum source and a review path.
- **Bundled narration or broad art replacement:** Fix demonstrated problems first; the baseline does not yet justify a production-wide asset effort.
- **More games, videos, or assessment packs:** Validate access to the substantial existing library before expanding it.

## 6. Dependency and ordering notes

- Capture the unmodified device baseline first if the tablet is available. The patch must pass viewport tests **and** its Xiaomi upgrade retest before any Compose bump is considered.
- Request educator time immediately. Review logistics, release tooling, and changelog work can proceed while waiting for the tablet. Release tooling and changelog are file-disjoint from child-home and lesson-player changes; coordinate shared CI edits and serialize tagging and OTA promotion.
- Do not make the child-facing patch wait for release automation. Content edits require the content gates; independent review status is tracked separately.

## 7. Definition of done

Maxine has used the production-signed app on the Xiaomi and repeated the repaired flows. Playroom is reachable at all three tested sizes, progress survives an in-place update, and bundled learning works with Wi-Fi off. Filipino narration is verified on-device or has a tested text fallback with the remaining limitation documented. The caregiver gate still works after backgrounding, and no offline, privacy, or child-safety constraint has been relaxed. Gitea and LAN OTA publication are reproducible from one locally signed APK, the changelog gap is closed, and curriculum and art risks have evidence-backed status rather than assumed sign-off.
