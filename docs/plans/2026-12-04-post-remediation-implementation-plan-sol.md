> Reviewer: Sol (`cx/gpt-6.2-sol`), consulted 2026-12-04 from a verified state pack of `main` @ `dd3d0940`.
> The plan below is Sol's output, unedited. It supersedes `docs/plans/2026-12-02-next-steps-sol.md` as the forward plan.

# Implementation plan — post-remediation

| Phase | Goal | Exit criterion | Depends on |
|---|---|---|---|
| 1 · Days 1–14 | **Release the thing that already exists:** put `v0.84.0` on the tablet | The owner signs the gated APK, verifies an in-place upgrade from versionCode `384`, and records a passing physical-device check and ordinary child session. Recovery limits are documented and accepted. | Access to the tablet, the installed build, the APK signing key, and the authoritative release gate |
| 2 · Days 15–35 | **Build the next thing:** make updates recoverable and offline sessions resumable | A recovery rehearsal restores synthetic progress, and the tablet passes the agreed interruption cases without lost work or duplicate rewards. | Phase 1 accepted; physical observations available to prioritize fixes |
| 3 · Days 36–60 | Make LAN video failures harmless and caregiver decisions easier | A child can return to bundled learning when video is unavailable; the owner can choose a next lesson without mistaking missing evidence for poor performance. | Phase 2 recovery and progress checks in place |
| 4 · Days 61–90 | Close curriculum metadata gaps and ship the smallest useful follow-up | All 15 metadata cases have an evidence-backed disposition; any follow-up release passes the gate and a tablet check. English Q4 remains out unless its source and independent review are complete. | Trusted approval records, reviewer availability, and accepted changes from Phases 2–3 |

## Phase 1 — Release `v0.84.0`

**Select and freeze the candidate**
- Fetch authoritative Gitea `main` and tags. Resolve `dd3d0940` to its full SHA and verify that it is on `main`; verify the previous gated release tag and that `v0.84.0` is unused. Do not substitute a newer tip because it happens to be green.
- Set `versionName` to `0.84.0`. Set `versionCode` to `1 + max(384, previous gated tag’s versionCode, highest code already assigned to a different household or release build)`. Use `385` if `384` is the maximum; check APK manifests and release records, not tag names. If the baseline already has the required values, use it. Otherwise use a release-only commit directly on the baseline, merged to `main`, and record its full SHA as the candidate. No feature or opportunistic metadata changes.
- If the strict educator gate exposes a real blocker, stop. Resolve it with evidence or keep the affected content out through the approved catalog process; do not invent dates or bypass the gate. Record any necessary fix and restart candidate verification on the new SHA.

**Gate that exact SHA**
1. In a clean checkout, record the full SHA, resolved version, and toolchain. Run `testDebugUnitTest lintDebug assembleDebug`, the Python content-tooling suite, and the manifest, content, and strict educator checks using the checked-in workflow commands. Run the instrumentation suite on `MwApi34` with the known bounded Gradle invocation; recover the successful settings from the run record rather than guessing at heap or worker limits.
2. Rehearse both install paths with synthetic data before touching the live profile. Use the actual archived versionCode `384` APK and a release-variant candidate signed with the matching key for the upgrade rehearsal. Verify what data survives, not just that the app launches. Keep the rehearsal artifact separate from the deliverable.
3. Require authoritative CI success for the exact full SHA. Then create `v0.84.0` at that SHA, push it to Gitea, and wait for `release-gate.yml` to verify the tag, same-commit CI, versionCode increase, and release checks. Download the verified unsigned APK from that run; record its run ID and SHA-256. Never move the tag. Rerun an unchanged SHA for infrastructure failures; a fix after tagging needs a new version and a full gate.

**Sign, verify, and preserve recovery options**
- Before signing, inventory the tablet’s Android version, package, installed versionCode, and signing certificate. Pull and securely archive the installed APK or complete split set, or verify that a retained original matches it. Record hashes and certificate fingerprints. If the archived build or signer cannot be established, stop and resolve that before claiming the upgrade or fallback is viable.
- The owner signs the gated APK locally using the workstation-only Android release key. Check alignment before signing if needed; do not modify the result afterward. Run `apksigner verify --verbose --print-certs`. Verify the signer against the installed app and confirm the package `com.maxinesworld.app`, version name, versionCode, and SDK levels from the signed APK. Record the final APK hash alongside the unsigned hash, SHA, tag, and gate run. A signer mismatch is a stop, not a reason to uninstall.
- An archived APK is **not** a progress backup. Prove any existing export/restore path on synthetic data before relying on it. If no tested restore exists, record that explicitly and get owner approval before touching the live profile; do not assume `adb backup`, Android Auto Backup, or a copied database will recover it. Prefer a higher-version, same-key forward fix that preserves data. Reinstalling the old APK after uninstall is a last resort and loses private app state unless a tested restore is available. Do not force a downgrade.
- Treat the catalog Ed25519 key separately from the APK signing key. Have the owner make an encrypted off-box backup, recover it in a controlled location, and verify its derived public key against the app’s pinned public key. Record the check, not the secret. Complete this in the first window if possible; do not make it an APK release dependency unless the candidate actually requires catalog signing.

**Install and check on the tablet**
- **Clean install:** Use the final signed APK on an empty package slot on a spare device or emulator. Start with networking off and verify first launch, caregiver setup, bundled narration, lesson completion, a reward break, and persisted progress after relaunch. Do not uninstall Maxine’s copy to test this path.
- **In-place upgrade:** Before installation, capture a private baseline of representative lesson progress, reward balance, sanctuary state, and caregiver access. Recheck the final APK hash and install with `adb install -r <signed-apk>` over versionCode `384`; do not clear app data. Confirm the installed version and compare against the baseline after launch and reboot. The owner checks PIN entry with the on-screen keyboard, one bundled lesson in airplane mode, and one available LAN video and memory check. Check the unavailable-LAN fallback separately so it does not interrupt Maxine’s session.
- **Real child session:** Give Maxine one ordinary 10–20 minute turn, with her usual caregiver and a lesson she chooses. Do not read test steps to her, manufacture failures, or require her to finish. Observe whether she can start, hear and follow narration, recover from an ordinary interruption if one occurs, and find her way from a reward break back to learning. Record whether she needed unusual help and where. Afterward, the owner verifies that any completed activity produced the expected progress and reward exactly once.
- **Decision:** Pass when the adult checks pass and the child can follow the normal loop with her usual level of help, without lost work, a stuck screen, or an unexpected caregiver gate. Stop rollout on lost or duplicate progress, blocked caregiver access, or an app problem that prevents normal use. If she chooses to stop before a transition is observed, mark it *not observed* and wait for another ordinary turn. Keep a short local note with build, device/OS, network state, observations, and verdict; no recording or telemetry. A pushed tag alone is not household acceptance.

## Phases 2–4 — Product Work

Take one observable behavior at a time: reproduce it with a synthetic fixture, make the smallest change, run focused checks, then verify it on the tablet when appropriate. Reorder work within a phase based on the physical session; do not carry a release-blocking regression into the next phase.

### Phase 2: Recovery and session continuity

**1. Make household recovery repeatable**
- **Work:** Turn the release baseline into a synthetic upgrade fixture covering progress, reward evidence and balance, sanctuary state, and caregiver access. Determine which progress can be restored with current tooling. If there is no viable path, build a minimal caregiver-gated, local progress export/import: version the format, validate before writing, make restore atomic, and use a protection mechanism the owner can actually recover off-device. Do not export PIN verifiers or signing keys.
- **Accept:** Restore a representative synthetic snapshot into a clean install, compare caregiver-visible totals and history, and show that corrupt or unsupported input leaves existing state untouched. Have the owner run the rehearsal without engineer intervention.
- **Risk / not doing:** A backup that cannot be decrypted or imported gives false confidence. Do not build sync, cloud backup, multi-device merging, or a raw Room database copier.

**2. Preserve learning and rewards across interruptions**
- **Work:** Start with friction seen on the tablet. Cover Home/resume, process death, and leaving a lesson for a reward break. Define which state resumes and which returns to a safe checkpoint. Give the child a clear way back to the lesson and ensure repeated completion or reopening does not repeat a reward or mastery write.
- **Accept:** On the tablet, a bundled lesson works with connectivity disabled; after interruption, the child returns to the expected place or an obvious checkpoint. Automated tests cover process recreation at completion and show one progress record and one reward outcome.
- **Risk / not doing:** Saving presentation state as learning evidence can inflate progress. Do not redesign the sanctuary, rebalance rewards, or add mini-games unless observation identifies a specific barrier.

### Phase 3: LAN fallback and caregiver decisions

**3. Keep optional video from blocking learning**
- **Work:** Check delayed startup, unreachable LAN, and a stream that drops mid-playback. Bound the wait, make retry explicit, and provide a clear route to bundled learning. Preserve the appropriate playback or memory-check checkpoint; keep “video unavailable” distinct from an attempted or failed check.
- **Accept:** On the household tablet, exercise reachable, unreachable, and interrupted LAN conditions. Bundled learning stays reachable, and retry neither invents nor duplicates completion.
- **Risk / not doing:** An optional feature can become a dead end on an ordinary Wi-Fi day. Do not add a cloud fallback, bulk downloads, or a new streaming service.

**4. Make the caregiver dashboard answer “what next?”**
- **Work:** Ask the owner to choose the next activity using the current dashboard. Fix the first consequential ambiguity: distinguish not attempted, completed, and needs another try using existing evidence. Make one reasonable next action easy to find without exposing caregiver controls in the child flow.
- **Accept:** Without coaching, the owner can explain a recent result and choose a next activity; fixtures verify that missing or unavailable activity is not reported as low mastery.
- **Risk / not doing:** Sparse evidence can look more authoritative than it is. Do not add predictive scores, peer benchmarks, detailed analytics, or a new mastery model.

### Phase 4: Curriculum integrity and follow-up release

**5. Resolve the 15 metadata cases without weakening approval**
- **Work:** Inventory all 15 by lesson ID, current byte hash, and approval source. Populate `contentReview.date` only from evidence the educator or owner can substantiate; do not assume `reviewedAt` means the same thing. If the date cannot be verified, obtain an independent review or document the unresolved case and its consequence under the existing gate. For any edit that changes lesson bytes, obtain approval for the new hash and regenerate the manifest through the approved tooling.
- **Accept:** All 15 have a recorded disposition. Changed lessons pass strict approval and manifest checks, and a tamper regression confirms that an unapproved byte change is rejected.
- **English Q4:** Keep it out of the release and off the engineering critical path until authoritative curriculum, a scope mapping, and an independent reviewer are available. Those are the entry criteria, not a promised date. If they arrive, start with a small independently approved batch; do not ship placeholders or generated substitutes.
- **Risk / not doing:** Administrative cleanup can invalidate a real approval or create the appearance of one. Do not bulk-copy timestamps, grandfather stale hashes, or weaken the gate to close the count.

## Household Cadence and Early Warnings

- **Cadence:** Run focused checks per increment. Batch a short adult tablet check every one to two weeks when device-sensitive changes are queued. Aim for at most one household release every four to six weeks after `v0.84.0`, and skip it if nothing ready warrants an update. Observe child sessions during normal use, not on a release calendar.
- **Automate:** Produce a release record with SHA, tag, version, CI run, APK hashes, and signing-certificate fingerprint; automate upgrade-fixture comparisons and offline/LAN failure checks where practical. Keep signing, live-device installation, and acceptance with the owner. Retain the current and previous signed artifacts and a tested recovery procedure locally; never collect remote telemetry.
- **Room and offline progress:** The expensive failure is a successful launch with missing progress. Catch it with a populated `384`-to-candidate upgrade, pre/post state assertions, and an offline interruption test. An empty-database launch is not migration evidence.
- **Approval binding and key custody:** Catch stale approval with strict hash checks and a negative tamper test. Catch unusable custody with an actual catalog-key recovery drill and APK signer comparison before each install. A stored file and a working recovery path are different things.
- **Tablet-only regressions:** Keep Compose on the pinned 1.7 line. Retain the PIN/IME instrumentation test and check keypad reachability on the tablet whenever layout, target SDK, or Compose changes. For LAN, run one reachable and one unreachable-stream check on the actual household network before any media change ships.

## Defer and Start

- Defer T8.5 history rewriting and broad asset optimization. Revisit only if measured clone, build, or tablet storage costs justify disruption; prefer targeted asset savings without rewriting history.
- Defer Compose 1.8 until a separate branch passes the PIN/IME regression and physical keypad check. Refuse gate bypasses, fabricated approvals, casual uninstall/downgrade on the live profile, and a fixed English Q4 ship date without sources and review.
- **Next working session:** Run the `v0.84.0` candidate preflight: resolve the full Gitea SHA and previous release version, read the tablet’s installed version and signer, and record the exact candidate SHA/versionCode or the specific blocker before changing anything.
