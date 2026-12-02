> **Provenance:** generated 2026-12-02 by `cx/gpt-6.2-sol` (9router) from the three audit reports in this directory. Findings were produced by three independent Sol passes over the code and spot-verified by Irene against the cited lines. Baseline measured on this machine: 487 unit tests green (0 failures), `lintDebug` 0 errors / 188 warnings, `:app:assembleDebug` OK (57 MB), minSdk 26 / targetSdk 35.

# Daily-use release remediation plan

## Verdict

Do not ship the current build into a daily-use release cycle. The measured baseline is healthy—487 unit tests with no failures, lint with no errors and 188 warnings, and a successful 57 MB debug APK—but it does not cover a pull overwriting a video pass or a caregiver gate that can be reset without caregiver authorization. Fix the pass merge first in a small, independently reversible patch, then replace the caregiver gate and protect journal export. Before installing the daily-use candidate, close or disable untrusted media and OTA paths, then verify learning outcomes and save behavior on an upgrade of the actual tablet.

## Sequencing rationale

- **Separate the two P0s.** The video-pass fix is a database concurrency patch that needs no schema change. Caregiver auth changes persisted credentials and recovery behavior; reverting it could re-enable the shared PIN or strand a caregiver. Do not put these changes in the same phase, PR, or rollback unit.
- **Contain dormant sync without redesigning it.** Make stale pulls safe, then prevent any persisted legacy jobs from transferring records while sync policy is undecided. Do not bundle reward replication or cursor persistence into the pass fix.
- **Put authorization before export, and release identity before OTA.** Journal export must use the new live caregiver session, not a second gate. An OTA handoff needs an independently verifiable release identity; a checksum served beside the APK is not that identity. Keep the build-input pins, release numbering, and OTA runtime changes in separate commits.
- **Bound inputs before trusting or polishing them.** Quick Bits validation must cover catalog acceptance, file operations, and every media request. Share the thumbnail resource-limit fix across `02/F-09` and `03/F-06`. For lesson videos, signed catalogs and digest-aware playback are separate changes with a joint release gate: signing the manifest alone does not fix stale playback.
- **Do not mix data interpretation with UI cleanup.** First-scoring and mastery can change learning outcomes; test them against fixed evidence before changing child-facing interactions. Keep reward finalization separate from visual and semantics changes so result persistence can be validated and reverted independently.

Finding references are `01` data integrity, `02` UI/UX/Compose, and `03` security/content. Paths are repository-relative. Effort and change risk apply to the task as scoped. Rollbacks below describe reverting commits before publication or issuing a new, higher-version signed build after publication; they do not assume an APK downgrade or clearing app data.

## Phase 1 — Protect Recorded Progress

Goal: Preserve a locally recorded first pass even if an old pull is applied, and keep optional sync inactive pending a restore policy.

### P1-T1 — Make the video-watch merge atomic

**Refs:** `01/F-01` · **Effort:** S · **Risk:** med  
**Files:** `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt`, `android/core-database/src/main/java/com/maxinesworld/coredatabase/Daos.kt`  
**Change:** After fetching the pull, run each video row’s lookup, merge, and write in one short Room transaction. Match on `(childId, mediaId)` regardless of the incoming ID. On a match, update the stored row in place rather than using `INSERT OR REPLACE`, preserving the local pass flag, score, and first-pass timestamp when the remote row is unpassed. On a miss, insert with the canonical `id = "${childId}_${mediaId}"`; use that ID for every new ledger row, never the server ID.  
**Tests:** `core-database` Room-backed tests cover update-in-place and canonical insert-if-missing. `feature-progress` covers both serialization orders between a stale unpassed pull and a local first pass, without waiting for a local write while holding the merge transaction. Add a different-ID regression: pull and replay the same `(childId, mediaId)` with a foreign server ID against both an empty ledger and an existing local row; verify one row, one watch-time contribution, and no second first-pass claim.  
**Acceptance:** Both serialization orders preserve the recorded local pass, original score and timestamp, and its contribution to passed watch time. A pull with a different server ID does not create a second row, inflate `SUM(accreditedSeconds)`, or leave a second row eligible for a first-pass claim. Existing rows are updated without delete+insert, network I/O stays outside the transaction, and the Room schema version does not change.  
**Rollback:** Revert only the merge patch before release; if a replacement build must back it out, keep sync disabled and retain all progress rows.

### P1-T2 — Contain optional sync and legacy work

**Refs:** `01/F-01`, `01/F-02`, `01/F-08`, `03/F-07` (report 03’s open question about persisted sync jobs, not its dashboard finding); `ProgressSyncWorker.kt:44` (legacy work name and `KEEP` policy) · **Effort:** S · **Risk:** med  
**Files:** `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncWorker.kt`, `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt`, `android/app/src/main/java/com/maxinesworld/app/MainActivity.kt`  
**Change:** Make scheduling and pull/push execution no-ops in daily-use builds. Before wiring startup cancellation, trace `ProgressSyncWorker.schedulePeriodicSync` to its caller and cite the caller and the persistent source of the `childId` it passes. The supplied excerpt verifies the work name, not the caller or its storage source; if the current tree has no caller, check the shipped revision that could have queued the work. At startup, enumerate the stored child IDs from that source, not just the active child, and call `cancelUniqueWork("maxines_progress_periodic_sync:<childId>")` for each. Legacy work has no tag, and WorkManager cannot enumerate unique names by prefix. Add the stable tag `maxines_progress_periodic_sync` to future periodic requests, and keep the execution guard for work that starts before cancellation. With `ExistingPeriodicWorkPolicy.KEEP`, re-enqueueing with new input or a new tag leaves the existing request unchanged.  
**Tests:** `feature-progress` verifies a worker with queued legacy input exits without network calls or local progress changes. An `app` upgrade fixture seeds untagged legacy requests for multiple stored children, including a non-active child, and verifies startup cancels their exact unique names while unrelated work remains scheduled.  
**Acceptance:** Startup cancels the legacy request for each stored child, and a worker that starts before cancellation cannot transfer child records or modify local progress. Unrelated work is unchanged. The implementation cites the scheduling caller and the persisted ID source used for cancellation; it does not rely on tags or re-enqueueing to retire legacy requests.  
**Rollback:** The cancellation hook can be reverted independently; do not remove the execution guard until the deferred sync criteria are met.

## Phase 2 — Establish Caregiver Authorization

Goal: Require caregiver-controlled enrollment and recovery, enforce a live session, and remove child-side journal sharing.

### P2-T1 — Replace shared credentials and arithmetic recovery

**Refs:** `03/F-01`, `03/F-09`, `03/F-10` · **Effort:** L · **Risk:** high  
**Files:** `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthManager.kt`, `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthViewModel.kt`, `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentGateScreen.kt`  
**Change:** Replace shared-PIN provisioning and both arithmetic recovery paths with caregiver-authorized enrollment/recovery, a versioned calibrated PIN KDF, and serialized, saturating attempt accounting owned by the auth service.  
**Tests:** `feature-auth` covers fresh installs, default-credential upgrades, correct and incorrect legacy non-default PINs, atomic verifier migration, concurrent failures, lockout saturation, wall-clock changes, reboot policy, and unauthorized recovery; `feature-parent` verifies neither gate UI offers a bypass during lockout.  
**Acceptance:** Fresh/default installs cannot open parent surfaces without authorized enrollment; a valid non-default PIN migrates only after verification; no recovery path grants access or clears lockout without caregiver proof. Use monotonic time within a boot and test a bounded reboot policy. If a device credential is chosen, confirm the child does not know it before enabling that option. Child progress remains usable without Parent mode.  
**Rollback:** Do not restore the shipped default or math recovery. If enrollment fails after upgrade, repair or temporarily disable Parent mode in a forward build without deleting credentials or child data.

### P2-T2 — Enforce a live caregiver session

**Refs:** `03/F-07` · **Effort:** M · **Risk:** med  
**Files:** `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt`, `android/app/src/main/java/com/maxinesworld/app/MainActivity.kt`, `android/feature-auth/src/main/java/com/maxinesworld/featureauth/ParentAuthManager.kt`, `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt`  
**Change:** Issue an expiring in-memory authorization after verified unlock and enforce it at protected route entry and privileged action boundaries, revoking it on backgrounding or exit from the protected flow.  
**Tests:** `feature-auth` tests expiry and revocation with a fake clock; `app` tests Home/return, protected-flow exit, and process recreation with a restored dashboard route; `feature-parent` verifies expired authorization prevents God Mode changes, badge revocation, and OTA handoff.  
**Acceptance:** Without a live session, restored routes cannot render protected data and stale callbacks cannot mutate it or start an installer; the caregiver must unlock again.  
**Rollback:** If session wiring regresses, disable affected routes and actions rather than reverting to navigation-only authorization.

### P2-T3 — Move journal export behind the session

**Refs:** `02/F-01` · **Effort:** M · **Risk:** med  
**Files:** `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt`, `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt`, `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalScreen.kt`, `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalExporter.kt`  
**Change:** Remove child-side sharing and allow a caregiver with a live session to preview and share explicitly selected entries, with captions off by default.  
**Tests:** `feature-ranger-journal` asserts the export contains only selected entries and omits captions unless requested; `app` asserts the child can view and capture but cannot launch sharing, and an expired session cannot dispatch the chooser from a preview.  
**Acceptance:** No entries are preselected, the chooser payload matches the preview, and the live session is checked immediately before the external handoff.  
**Rollback:** Remove the parent export action if necessary; never restore the child-side chooser.

## Phase 3 — Make Signed Releases Identifiable

Goal: Give CI and the signing workstation the same release identity, and make the app refuse OTA candidates it cannot authenticate.

### P3-T1 — Assign a monotonic release code

**Refs:** `03/F-12` · **Effort:** M · **Risk:** med  
**Files:** `android/app/build.gradle.kts`, `.github/workflows/release-gate.yml`, `scripts/check-local.sh`  
**Change:** Replace release-time Git-derived version codes with explicit checked-in release metadata in the app build configuration, using the same values for the gate build and the locally signed build. Run the release identity check through `scripts/check-local.sh` on the workstation’s `runs-on: [self-hosted, fleet-local]` runner, with direct workstation execution as the fallback; do not rely on `ubuntu-latest`. Once P3-T2 lands, the gate consumes the reviewed, committed verification metadata and lockfiles without regenerating them.  
**Tests:** The workstation gate compares packaged application ID, version code, and version name from shallow and full checkouts of the same release commit and verifies missing or invalid release metadata fails the release build.  
**Acceptance:** The check runs on the workstation without GitHub-hosted Actions. Both builds have identical release identity; the published code exceeds the installed and last published codes; the gate runs without signing credentials.  
**Rollback:** Hold publication if metadata is wrong; correct it in a new candidate without reusing a published version code or returning to Git-derived numbering.

### P3-T2 — Verify and lock build inputs

**Refs:** `03/F-11` · **Effort:** M · **Risk:** med  
**Files:** `android/gradle/wrapper/gradle-wrapper.properties`, `android/settings.gradle.kts`, `android/gradle/libs.versions.toml`, `android/gradle/verification-metadata.xml` (new), `.github/workflows/release-gate.yml`, `scripts/check-local.sh`; Gradle-generated dependency lockfiles for the release and gate configurations.  
**Change:** Pin the official Gradle distribution checksum and reviewed CI action commits, and enable strict dependency verification and transitive locking. Generate the initial verification metadata and lockfiles once on the workstation, review them, and commit them. Run strict checks through `scripts/check-local.sh` on `runs-on: [self-hosted, fleet-local]` or directly on the workstation; do not rely on `ubuntu-latest`. CI only consumes the checked-in files and never generates or regenerates them.  
**Tests:** From a clean checkout on the workstation runner or via the local script, run debug tests, lint, and release assembly with strict verification. In a disposable checkout, confirm unapproved artifact bytes and dependency drift fail resolution.  
**Acceptance:** A clean checkout on the workstation runner and the local signing build both resolve the reviewed inputs with strict checks enabled. Verification metadata and lockfiles are present in version control; subsequent changes are reviewed and committed, never generated by CI.  
**Rollback:** Revert a problematic pin to its last reviewed value; if no verified set builds, hold the release rather than disabling checks on the signing workstation.

### P3-T3 — Authenticate OTA or keep it disabled

**Refs:** `03/F-05`, OTA portion of `03/F-06` · **Effort:** M · **Risk:** med  
**Files:** `android/core-network/src/main/java/com/maxinesworld/corenetwork/AppUpdateManager.kt`, `android/feature-parent/src/main/java/com/maxinesworld/featureparent/ParentDashboardScreen.kt`, `android/app/src/main/res/xml/file_paths.xml`  
**Change:** Disable in-app OTA until it can verify bounded, signed HTTPS release metadata and the exact APK’s length, digest, application ID, higher version, and verified signer or approved lineage before both readiness and installer handoff.  
**Tests:** `core-network` rejects malformed or untrusted metadata, oversized responses, wrong package or signer, non-increasing version, and candidate changes after validation; `app` checks that only the dedicated private update directory is shareable for OTA and that an approved candidate reaches the installer only from a live caregiver session.  
**Acceptance:** Either no in-app installer handoff is reachable, or all identity checks pass on the same file immediately before sharing; an HTTP sidecar is never an authority. Verify the narrowed FileProvider does not break any other legitimate sharing that uses it. A manually installed, locally signed APK remains the supported fallback.  
**Rollback:** Disable OTA and remove pending installer artifacts; continue with verified manual installs, not the legacy HTTP path.

## Phase 4 — Trust and Bound Downloadable Media

Goal: Keep child-facing playback offline-capable without accepting untrusted catalogs, arbitrary destinations, or unbounded downloads.

### P4-T1 — Validate Quick Bits IDs and confine storage

**Refs:** `03/F-02` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt`  
**Change:** Require unique, length-bounded ASCII single-segment IDs at catalog acceptance and storage entry points, and enforce canonical containment for final and partial files.  
**Tests:** `feature-lesson-player` rejects invalid and duplicate IDs and checks containment on lookup, write, delete, and promotion, including invalid inputs supplied without going through catalog parsing.  
**Acceptance:** Invalid catalogs do not replace the accepted catalog; all file operations stay within the Quick Bits cache; valid existing entries still resolve by ID where their bytes pass the applicable trust checks.  
**Rollback:** Disable Quick Bits cache reads and writes rather than restoring unchecked paths.

### P4-T2 — Restrict Quick Bits to trusted sources

**Refs:** `03/F-03` · **Effort:** M · **Risk:** med  
**Files:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt`, `android/core-model/src/main/java/com/maxinesworld/coremodel/QuickBitsModels.kt`  
**Change:** Use the bundled catalog until publisher-signed replacement is available, route downloads, playback and thumbnails through fixed HTTPS origins without redirects, and expose persisted media only when it matches a trusted length and digest.  
**Tests:** `feature-lesson-player` verifies remote catalog changes cannot override bundled metadata and that stream, download, and thumbnail clients reject unexpected origins and redirects; downloaded and existing cached files must pass verification before becoming playable offline.  
**Acceptance:** A URL in catalog data cannot override the approved origin; approved streaming uses an authenticated endpoint; legacy cache files that cannot be verified are not played. If the approved service or trusted metadata is unavailable, show verified local items only or disable the affected Quick Bits actions.  
**Rollback:** Return to bundled metadata and verified local playback only; do not re-enable the cleartext remote catalog.

### P4-T3 — Bound media transfers and thumbnail decode

**Refs:** media portion of `03/F-06`, `02/F-09` · **Effort:** M · **Risk:** med  
**Files:** `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaCatalogClient.kt`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaCatalogParser.kt`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaDownloader.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsRepository.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt`  
**Change:** Apply independent catalog and media limits before allocation or writes, reserve aggregate disk space including partials, and replace page-local thumbnail fetching with a shared bounded loader using P4-T2’s origin policy.  
**Tests:** `core-network` covers missing or inaccurate response lengths, entry-count caps, streamed byte caps and concurrent reservations; `feature-lesson-player` covers timeout, cancellation on pager disposal, decoded dimension limits, cache reuse and offline placeholder behavior.  
**Acceptance:** The review identifies explicit byte, entry, pixel, timeout, and disk limits independent of remote metadata; crossing a limit stops work and removes incomplete artifacts; concurrent downloads cannot exceed the shared budget. Set the limits using the supported tablet and approved asset inventory, not server declarations alone.  
**Rollback:** Adjust reviewed limits or disable affected transfers; if the loader fails, use a bundled placeholder, not the previous unbounded fetch.

### P4-T4 — Authenticate lesson-video manifests and prevent rollback

**Refs:** `03/F-04` · **Effort:** L · **Risk:** med  
**Files:** `android/app/src/main/java/com/maxinesworld/app/di/MediaModule.kt`, `android/app/src/main/res/xml/network_security_config.xml`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaLibrary.kt`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaCatalogParser.kt`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaStorage.kt`, `android/core-model/src/main/java/com/maxinesworld/coremodel/MediaModels.kt`  
**Change:** Accept lesson-video manifests only from HTTPS distribution after publisher-signature validation, and persist the verified manifest and monotonic publication revision together.  
**Tests:** `core-network` rejects unsigned or altered manifests, including altered quiz data, stale revisions from either mirror, and conflicting content at the same revision; it retains the last trusted manifest across rejection, restart and interrupted publication.  
**Acceptance:** Media digests, lengths, and assessment data are covered by the signature; an identical revision can replay without changing state, and an intentional content rollback requires a new signed revision. Until the trust root and publication path are ready, disable remote refresh and use only trusted local content; unsigned legacy caches are not promoted to trusted.  
**Rollback:** Freeze refresh and retain the last verified manifest; do not reset the revision floor or restore HTTP catalog acceptance.

### P4-T5 — Bind cached lesson video to active metadata

**Refs:** `03/F-08` · **Effort:** M · **Risk:** med  
**Files:** `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaLibrary.kt`, `android/core-network/src/main/java/com/maxinesworld/corenetwork/MediaStorage.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/VideoLibraryViewModel.kt`  
**Change:** Resolve local playback and downloaded state only for files verified against the active trusted asset’s size and digest, invalidating stale hits on manifest refresh.  
**Tests:** `core-network` covers unchanged assets, same ID with new bytes, same-size corruption and offline lookup; `feature-lesson-player` verifies a stale local path neither launches playback nor suppresses re-download.  
**Acceptance:** Old bytes cannot play beside a new quiz for the same asset ID; verification runs off the main thread; a verified file matching the active manifest remains playable offline.  
**Rollback:** Treat uncertain hits as unavailable and retain verified files; never fall back to nonempty-file checks.

## Phase 5 — Correct Learning Decisions

Goal: Make assessment, mastery and quest decisions depend on the recorded evidence and policy rather than retries, IDs or input ordering.

### P5-T1 — Score first submissions, not eventual corrections

**Refs:** `01/F-03` · **Effort:** M · **Risk:** med  
**Files:** `android/engine-assessment/src/main/java/com/maxinesworld/engineassessment/Scorer.kt`; `engine-activity` and `engine-assessment` test sources.  
**Change:** In `Scorer.computeAccuracy`, count an item as first-try correct only when the existing `ActivityResult` has `correct == true` and `attempts == 1`. Keep retried and failed items in the denominator. Leave the renderer, result contract, and `core-model/Models.kt` unchanged; the scorer fix needs no stored-history distinction.  
**Tests:** `engine-activity` covers correct first try, wrong then correct, and correction shown using the existing `attempts` field. At a `0.8` threshold, `engine-assessment` verifies that three first-try successes out of five fail even if the other two are corrected, and that four out of five pass.  
**Acceptance:** Feedback and practice retries remain available, eventual corrections do not count as first-try successes, and recorded historical passes are not rewritten.  
**Rollback:** Keep historical passes intact and withhold the candidate if the new scorer misclassifies items; do not silently return to counting corrections.

### P5-T2 — Make mastery evidence explicit and deterministic

**Refs:** `01/F-04`, `01/F-05`, `01/F-06` · **Effort:** L · **Risk:** high  
**Files:** `android/engine-mastery/src/main/java/com/maxinesworld/enginemastery/MasteryEngine.kt`, `android/core-model/src/main/java/com/maxinesworld/coremodel/Models.kt`, `android/core-model/src/main/java/com/maxinesworld/coremodel/LearningStreak.kt`; if persistence is required, `android/core-database/src/main/java/com/maxinesworld/coredatabase/MaxinesDatabase.kt` and `android/core-database/src/main/java/com/maxinesworld/coredatabase/Daos.kt`.  
**Change:** Evaluate the newest five events in timestamp order with a stable ID tie-break, use authored activity types resolved from matching content versions where possible, and compute learning days under the owner-approved zone policy.  
**Tests:** `engine-mastery` tests ascending, descending and shuffled inputs, tied timestamps, same type with different IDs, distinct types with matching suffixes, unknown historical types, local and UTC midnight, and a DST zone; `core-database` adds upgrade coverage if evidence fields require a migration.  
**Acceptance:** Identical evidence produces identical results independent of input order; unknown historical types cannot satisfy diversity; the day conversion agrees with the streak calendar under the chosen policy. Prefer a reliable versioned mapping over a schema change; if evidence must be persisted, keep migration and evaluation in separate commits and do not infer old types from suffixes.  
**Rollback:** Hold the candidate if mastery regresses; if a schema change has shipped, retain readable evidence fields and repair evaluation forward without destructive migration or bulk revocation.

### P5-T3 — Find feasible video quests

**Refs:** `01/F-07` · **Effort:** S · **Risk:** low  
**Files:** `android/core-model/src/main/java/com/maxinesworld/coremodel/VideoQuestPlanner.kt`  
**Change:** Search valid two- and three-subject combinations and choose the first feasible result in deterministic rotated order.  
**Tests:** `core-model` covers the `2800, 1700, 400` counterexample, exact duration bounds, deterministic ties, and a frontier with no valid combination.  
**Acceptance:** The counterexample returns the `1700 + 400` quest, every returned quest satisfies the existing bounds, and identical inputs and rotation return the same result.  
**Rollback:** Revert the planner alone; it does not change persisted progress.

## Phase 6 — Verify Daily Tablet Interactions

Goal: Confirm saves before leaving screens, make playback and recovery predictable, and keep primary actions reachable on the tablet.

### P6-T1 — Finalize native reward results before navigation

**Refs:** `02/F-02` · **Effort:** M · **Risk:** high  
**Files:** `android/app/src/main/java/com/maxinesworld/app/RewardBreakViewModel.kt`, `android/app/src/main/java/com/maxinesworld/app/RewardHubScreen.kt`, `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt`, `android/game-pawprint-parkour/src/main/java/com/maxinesworld/gamepawprintparkour/PawprintParkourScreen.kt`  
**Change:** Make the route own one deadline and a finalizing state that saves once before teardown, using immediate finalization or a bounded finish-current-round grace period per owner policy.  
**Tests:** `app` covers expiry mid-play, expiry during delayed exit, background expiry and repeat callbacks; `game-pawprint-parkour` verifies no new round or misleading finish prompt once the deadline policy takes effect.  
**Acceptance:** Each covered expiry path produces one durable result before the game is replaced; save failure is not reported as success; prompts match the chosen rule for both break types.  
**Rollback:** If grace handling regresses, fall back to route-owned immediate finalization with the same save guarantee; do not restore expiry-driven composition removal before save.

### P6-T2 — Acknowledge journal saves before leaving capture

**Refs:** `02/F-03` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/PolaroidCameraScreen.kt`, `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalViewModel.kt`, `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/JournalStore.kt`  
**Change:** Expose saving, saved and error states for both Save and Skip, suppress duplicate submissions, and navigate only after the store confirms success.  
**Tests:** `feature-ranger-journal` uses a suspended and failing store to verify no early pop, no duplicate record, and retry with the original caption.  
**Acceptance:** Destination and draft remain available while saving or after an error; successful completion causes one pop and the entry is present on return to the journal.  
**Rollback:** If acknowledgement is broken, temporarily disable affected submissions rather than closing the screen on an unconfirmed write.

### P6-T3 — Make playback lifecycle and failure states explicit

**Refs:** `02/F-04`, `02/F-08` · **Effort:** M · **Risk:** med  
**Files:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsViewModel.kt`, `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/VideoStep.kt`  
**Change:** Pause retained players on lifecycle stop, resume only a previously playing unchanged item, and drive Quick Bits loading, playback and retry UI from catalog results and player callbacks.  
**Tests:** `feature-lesson-player` distinguishes failed catalog load from a valid empty category, asserts retry reissues the failed operation, and covers buffering, player failure and a local alternative; `app` verifies Home, lock, return, and Back separately.  
**Acceptance:** No playback audio continues after stop; an item the child paused does not auto-resume; an unreachable uncached clip has an offline explanation and retry or local alternative rather than a false playing state.  
**Rollback:** Keep pause-on-stop and disable automatic resume or uncached playback if the new recovery flow regresses.

### P6-T4 — Confirm workshop token spending

**Refs:** `02/F-05` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-rewards/src/main/java/com/maxinesworld/featurerewards/TreatShopScreen.kt`, `android/feature-rewards/src/main/java/com/maxinesworld/featurerewards/TreatShop.kt`  
**Change:** Label the first action `Use N tokens`, show the item and price with a clear `Keep my tokens` exit, and retain the atomic purchase path.  
**Tests:** `feature-rewards` verifies opening and cancelling confirmation leave inventory and balance unchanged, and repeated confirmation debits only once.  
**Acceptance:** No debit occurs before explicit confirmation; a successful purchase creates one inventory item and one matching debit.  
**Rollback:** Disable purchases if confirmation regresses; do not return to one-tap spending.

### P6-T5 — Keep controls out of system-bar hit areas

**Refs:** `02/F-06` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt`, `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/PolaroidCameraScreen.kt`  
**Change:** Apply `WindowInsets.safeDrawing` to interactive overlays while leaving artwork and video full bleed.  
**Tests:** `app` checks Back and shutter hit bounds in portrait and compact landscape under gesture and three-button navigation.  
**Acceptance:** All affected controls are wholly within the safe area and tappable in each configuration.  
**Rollback:** Use an inset-safe padded foreground layout if an overlay regresses; leave background art full bleed.

### P6-T6 — Expose one quest action and an accessible pet action

**Refs:** `02/F-07`, `02/F-11` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-child-home/src/main/java/com/maxinesworld/featurechildhome/TodayQuestCard.kt`, `android/feature-child-home/src/main/java/com/maxinesworld/featurechildhome/LivingSanctuaryScreen.kt`  
**Change:** Remove the quest container’s duplicate click and provide a localized semantic or visible `Pet Milo` action through the existing pet callback.  
**Tests:** `feature-child-home` checks one primary quest action in the unmerged semantics tree, preserves individual target actions, and invokes the pet callback without dragging.  
**Acceptance:** TalkBack announces one primary Start/Continue control, and TalkBack or Switch Access can pet Milo without a swipe gesture.  
**Rollback:** Back out each surface independently; prefer a visible pet control if a custom action is hard to discover, and retain the sole quest CTA.

### P6-T7 — Make Quick Bits labels readable and accurate

**Refs:** `02/F-10`, `02/F-12` · **Effort:** S · **Risk:** low  
**Files:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt`, `android/core-design-system/src/main/java/com/maxinesworld/coredesignsystem/theme/Color.kt`  
**Change:** Use tested dark text on category fills and derive the clip count and remaining download estimate from loaded state.  
**Tests:** `core-design-system` checks every category pair including fallback meets 4.5:1; `feature-lesson-player` verifies zero and small catalogs and pending size after a partial download.  
**Acceptance:** No minimum display count or fixed `253 MB` label remains; the estimate describes pending items, not the entire catalog, and category names are readable at large text sizes.  
**Rollback:** Use a verified neutral foreground/background pair and omit the estimate if it cannot be calculated; do not restore hard-coded values.

## Revision log

**Revision 2 — 2026-12-02 (pre-implementation review).** Five tasks revised after checking their assumptions against the tree:
- `P1-T1`: the ledger has a **unique index on (childId, mediaId)** and a primary key of `"{childId}_{mediaId}"`, but pulled rows carry the server's id; with `INSERT OR REPLACE` a conflicting unique index makes SQLite **delete the local row** and insert the server's, which is how a claimed pass disappears. The merge now keys on `(childId, mediaId)`, inserts canonically, and updates in place.
- `P1-T2`: measured fact — `ProgressSyncWorker.schedulePeriodicSync` has **no caller in this tree**, so nothing can have queued work from this revision; startup cancellation stays as defence for shipped builds, and the worker guard is the primary control.
- `P3-T1`/`P3-T2`: GitHub-hosted Actions are unavailable on this account (`ubuntu-latest` never runs); the gate moves to the workstation runner (`self-hosted, fleet-local` / `scripts/check-local.sh`), and verification metadata is generated once, reviewed, and committed.
**Implementation note — P1-T1 (2026-12-02).** Shipped as `INSERT OR IGNORE` plus one `UPDATE … MAX/OR` statement instead of a read-merge-write transaction: the merge is monotonic, each statement is atomic, and the guarantee therefore holds across threads and processes and on replay — a transaction around a read-modify-write would still lose a claim that lands between the read and the write. Covered by the Room-backed `VideoWatchLedgerMergeTest` (5 cases) in PR #2.
- `P5-T1`: `ActivityResult` already carries `attempts` and the renderer already reports it; the defect is `Scorer.computeAccuracy` ignoring it, so no contract change is needed.

## Deferred / Will Not Fix

| Finding | Disposition and condition to reopen |
| --- | --- |
| `01/F-02` | Defer reward-ledger transfer while P1-T2 keeps sync off. If restore is in scope, define stable identities for authoritative `rewards` grants and spends and require repeated pulls into a fresh DB to preserve the expected balance. If rewards are intentionally device-local, remove the misleading transfer behavior before re-enabling sync. |
| `01/F-08` | Defer incremental pulls while sync is off. Before activation, require a per-child server-issued cursor, initial paging, cursor commit only after the corresponding pull is applied, and replay tests covering a second run and failure before commit. |
| `03/F-13` | Defer deletion of the dormant ZIP helper to cleanup; no production importer was identified. Do not reuse it as-is. Any future import requires bounded streaming into a fresh staging area, cleanup on failure, and validation before activation. |
| `03/F-14` | Defer bundled SVG privilege reduction until after this release. No remote SVG ingestion or verified disclosure was found; when tightening access, test bundled relative references with file access and networking disabled, and use an approved-assets loader only if needed. |

P3-T3 and P4-T2/P4-T4 may meet their release gates by disabling the untrusted feature, not by deferring exposure to a later patch. Record which paths are disabled and verify the signed candidate behaves accordingly.

## Verification Gates

Run from the Android project directory after each phase, on the proposed merge commit:

```sh
cd /home/ron/projects/maxines-world/android
./gradlew testDebugUnitTest lintDebug :app:assembleDebug
```

**Pass:** `BUILD SUCCESSFUL`; all unit tests pass, including the phase’s new regressions; lint reports zero errors and no new warnings introduced by the phase; the debug APK assembles. Start from the measured 487 tests and 188 warnings, track intentional test-count changes and warning deltas, and record APK size against the measured 57 MB without treating that value as a size limit. Once P3-T2 lands, add `--dependency-verification=strict` to the Gradle gate. Do not spend this cycle clearing unrelated dependency or resource warnings.

Use the app instrumentation target for the new cross-module and lifecycle cases. Run on an emulator or test tablet, not over the child’s signed production install:

```sh
adb devices -l
./gradlew :app:connectedDebugAndroidTest
```

**Pass:** The intended device is connected, the scheduled phase cases actually run rather than being skipped, and there are zero failures. Keep Room runtime migration/upgrade tests on a device or emulator; the audit’s SQLite checks do not substitute for them.

| After | Required evidence before proceeding |
| --- | --- |
| Phase 1 | Stale pull regression passes on Room; the seeded or historical queued worker makes no network calls. Record the installed schema(s) supported by the actual upgrade and verify a current-data upgrade fixture preserves progress. |
| Phase 2 | Fresh and legacy enrollment fixtures pass. Home/return and process recreation require re-authentication; saved child data is retained; only authorized, previewed journal content reaches the chooser. |
| Phase 3 | Strict verification passes from clean CI and the workstation. Compare release identity across shallow and full checkouts. Inspect the actual release manifest and signer; verify OTA rejects unapproved candidates or is disabled in the release variant. |
| Phase 4 | Invalid, stale and oversized inputs leave the last trusted state intact. On the tablet or representative device, verify approved downloaded media offline, or a clear unavailable state for disabled paths. Confirm disabled paths do not fall back to the legacy endpoints. |
| Phase 5 | First-scoring fixtures, mastery ordering/type/day fixtures, and the quest counterexample pass. If Room changes, upgrade from the supported installed schema(s) with progress retained and no destructive fallback. |
| Phase 6 | On supported tablet configurations, exercise journal Save/Skip, reward expiry in play and in background, offline playback and retry, spend/cancel, portrait and compact landscape with both navigation modes, large text, TalkBack and Switch Access. Observe a single durable reward result and no background audio. |

For the final candidate, build the release variant in CI and on the workstation, then apply the existing local signing process. With `APK` and `PREVIOUS_APK` set to the signed candidate and the previous approved signed APK, run the following with Android SDK tools on `PATH`:

```sh
./gradlew --dependency-verification=strict :app:assembleRelease
apkanalyzer manifest print "$APK"
apkanalyzer manifest application-id "$APK"
apkanalyzer manifest version-code "$APK"
apkanalyzer manifest version-name "$APK"
apkanalyzer manifest version-code "$PREVIOUS_APK"
apksigner verify --print-certs "$APK"
apksigner verify --print-certs "$PREVIOUS_APK"
```

**Pass:** The package ID, version code and version name match the CI candidate metadata; the code is higher than both the installed and last published releases; signature verification succeeds with the approved signer or explicitly approved lineage. Review the packaged manifest for unexpected exported components, permissions or intent filters and confirm backup policy and non-exported FileProvider configuration are retained. An unsigned CI artifact is not a publishable APK.

With `TABLET_SERIAL` and `APP_ID` set, perform an in-place upgrade of a representative copy of the installed release before upgrading the daily tablet. Use the same candidate for the final tablet smoke check, with caregiver approval:

```sh
adb -s "$TABLET_SERIAL" shell dumpsys package "$APP_ID"
adb -s "$TABLET_SERIAL" install -r "$APK"
adb -s "$TABLET_SERIAL" shell dumpsys package "$APP_ID"
```

**Pass:** Installation returns `Success`, the installed version code matches the candidate, and no uninstall or data clear was needed. Confirm existing progress, token balance and journal entries remain; reopen the child surface offline, complete and save one learning activity, and verify the caregiver gate relocks after backgrounding. A failed upgrade, inaccessible caregiver enrollment, or missing saved progress blocks publication.

## Open Questions for the Owner

1. **P2-T1:** What authorizes enrollment and recovery on the tablet: a caregiver-held recovery secret or a device credential the child does not know?
2. **P4-T4:** Who will hold the publisher signing key and operate HTTPS distribution, or should the daily-use candidate ship with remote lesson-video refresh disabled?
3. **P5-T2:** Should historical mastery days stay fixed to the learning location’s zone or be recalculated in the current zone after travel?
4. **P6-T1:** For day-pass and one-shot breaks, should expiry save immediately or allow the current round to finish, and what is the maximum grace period?
5. **P1-T2:** Is cross-device restore a supported product requirement, or should progress sync remain disabled for daily use?