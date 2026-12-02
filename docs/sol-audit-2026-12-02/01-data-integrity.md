# Data integrity audit — 2026-12-02

Reviewed the data and scoring paths in `core-database`, `core-model`, `engine-activity`, `engine-assessment`, `engine-mastery`, `engine-minigame`, and `feature-progress` on `docs/sol-audit-2026-12-02` (`af4bf3c4`). The production Kotlin review surface was 45 files / 5,132 LOC; review focused on Room entities, migrations, DAOs, transactions, sync, assessment renderers and scoring, mastery, streaks, quests, and reward-break rules. Also inspected relevant tests, 12 exported Room schemas, and the four prerequisite handoff/audit docs. `engine-sync` had no production Kotlin. Findings are source-level unless noted; in-memory SQLite was used to check migration DDL and the stale-write interleaving, not Room runtime validation. No Gradle, device, or app tests ran. The handoff's release baseline is not the audited checkout, whose Room version is 13 (`MaxinesDatabase.kt:33`).

### F-01 [P0] Sync can overwrite a newly recorded video pass

Evidence: `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt:100–124` reads `getEntry(vw.childId, vw.mediaId)`, calculates `existing.quizPassed || vw.quizPassed`, then independently calls `insertOrUpdate(existing.copy(...))`. `android/core-database/src/main/java/com/maxinesworld/coredatabase/Daos.kt:378–379` uses `@Insert(onConflict = OnConflictStrategy.REPLACE)`; `Daos.kt:409–419` independently claims a local pass with `SET quizPassed = 1` and `AND quizPassed = 0`. Executing read → claim → stale replace against the checked-in v13 schema in SQLite reverted the pass to `0` and cleared its score and first-pass timestamp.

Impact: When a pull of an unpassed record overlaps the child's first pass, the child can lose that pass and its credited watch time from the passed-only total (`Daos.kt:393–403`), and the same assessment becomes eligible for another first-pass claim. A subsequent sync cannot recover a pass that was never uploaded.

Fix: Do the read/merge/write in one short Room transaction, or make the merge an atomic DAO operation across both insert and update. Keep the network call outside the transaction. Add an interleaving regression for a local claim during a stale pull and assert the pass, score and first-pass time survive.

Effort: S

Change risk: medium

### F-02 [P1] Progress sync transfers the wrong reward ledger

Evidence: `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt:52–66` reads `rewardLedgerDao.getAllByChild(childId)` and sends `rewardLedgers = rewards.map { it.toDto() }`; `ProgressSyncRepository.kt:141–145` pulls into the same DAO. `android/core-database/src/main/java/com/maxinesworld/coredatabase/Daos.kt:157–158` instead calculates the actual total with `SELECT SUM(amount) FROM rewards`. `docs/04-db-v7-invariants.md:31` distinguishes the two tables: “`rewards` is the real currency ledger”. This finding concerns the sync consequence, not the already documented duplicate-table design.

Impact: This sync path can bring over a child's completions, badges and inventory without the rewards that fund the balance. A device restored through this path can show earned progress but still have no corresponding currency.

Fix: Define the sync/restore contract for authoritative `rewards` rows, including stable IDs for grants and spends. If balances are intended to transfer, round-trip those rows idempotently and verify the resulting total after a repeated pull onto a fresh DB. If intentionally device-local, remove misleading reward-transfer behavior and document that limit.

Effort: M

Change risk: high

### F-03 [P1] Multiple-choice retries count as first-scoring accuracy

Evidence: `HANDOFF.md:222–226` requires “at least 80% of assessment items … correct on first scoring.” `android/engine-activity/src/main/java/com/maxinesworld/engineactivity/renderers/MultipleChoiceRenderer.kt:212–232` does not emit a result for the first or second wrong submission but emits `multipleChoiceResult(step.id, true, attempts, hintsUsed, ...)` on a corrected answer. `MultipleChoiceRenderer.kt:270–274` enables correction after `attempts >= 2`. `android/engine-assessment/src/main/java/com/maxinesworld/engineassessment/Scorer.kt:11–13,32–40` counts `it.correct` and checks the threshold without using `attempts`; `distinctBy { it.activityId }` cannot recover first submissions that were never emitted.

Impact: At the renderer/scorer boundary, a five-item check with three first-try correct answers and two answers corrected after retry yields five correct results, not three. This can clear the passing gate without the documented evidence; a separate whole-assessment retry marker does not fix item-level accuracy.

Fix: Preserve first-submission correctness separately from eventual success for scored items, and base assessment accuracy on that first-submission field. Keep practice retry feedback. Test the renderer-to-scorer contract with correct, wrong-then-correct, and correction-shown cases.

Effort: M

Change risk: medium

### F-04 [P1] Mastery infers activity types from ID suffixes

Evidence: `android/engine-mastery/src/main/java/com/maxinesworld/enginemastery/MasteryEngine.kt:14–15,33–34,44–48` requires “2 different activity types” but tests `events.map { it.activityId.substringAfterLast("_") }.distinct().size`. `android/core-model/src/main/java/com/maxinesworld/coremodel/Models.kt:56–58,191–198` defines activity `id` and `type` separately; the progress model has `activityId` and `eventType`, not an explicit activity type.

Impact: Two questions of the same type with different ID suffixes are accepted as varied evidence; two genuinely different types with the same suffix are counted as one. The same learning evidence can grant or block mastery based only on identifiers.

Fix: Persist an explicit evidence type sourced from the authored activity, or resolve it from a versioned content mapping before evaluation. Treat unknown historical types as unknown, not as unique types. Test same-type/different-ID and different-type/same-suffix cases.

Effort: M

Change risk: high

### F-05 [P2] Mastery recency depends on caller ordering

Evidence: `android/engine-mastery/src/main/java/com/maxinesworld/enginemastery/MasteryEngine.kt:20–30` takes `events.takeLast(5)` without sorting or specifying an ordering precondition. The in-scope history query in `android/core-database/src/main/java/com/maxinesworld/coredatabase/Daos.kt:51–52` returns `ORDER BY timestamp DESC`; the tail of that list is the oldest history.

Impact: The engine can return different states for the same evidence in a different order. Given DAO order, the newest failures can be ignored while old successes support mastery, or old mistakes can mask recent improvement. This establishes an engine contract mismatch, not that an out-of-scope production caller passes the DAO list unchanged.

Fix: Select the newest five by timestamp in the engine with a deterministic ID tie break, or require and test an explicit order at the boundary. Assert that ascending, descending and shuffled fixtures produce the same state.

Effort: S

Change risk: low

### F-06 [P2] Mastery day boundary disagrees with local learning dates

Evidence: `android/engine-mastery/src/main/java/com/maxinesworld/enginemastery/MasteryEngine.kt:36–46` labels the rule “different calendar days” but uses `TimeUnit.MILLISECONDS.toDays(it.timestamp)`. `android/core-model/src/main/java/com/maxinesworld/coremodel/LearningStreak.kt:52–56` uses `Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()` for learning days.

Impact: At UTC+08:00, practice at 07:59 and 08:01 on the same date counts as two mastery days. Practice at 23:59 and 00:01 across local midnight counts as one. The delayed-review gate can therefore flip without the corresponding change in learning dates.

Fix: Pass an explicit learning zone into mastery evaluation and reuse the same local-date conversion or persist a stable learning day when recording evidence. Test local midnight, UTC midnight, and a zone with DST.

Effort: S

Change risk: medium

### F-07 [P2] Greedy video quest selection can reject a valid frontier

Evidence: `android/core-model/src/main/java/com/maxinesworld/coremodel/VideoQuestPlanner.kt:54–80` commits to `selected += candidate`, skips later candidates if `total + candidate.durationSeconds > MAX_SECONDS`, and returns `emptyList()` when the result fails `MIN_SUBJECTS`. In rotated order `2800, 1700, 400` seconds from three subjects, the planner keeps only `2800`; `1700 + 400` is a valid two-subject quest within the `1800..3000` bounds (`VideoQuestPlanner.kt:14–22`).

Impact: A child can get no video quest for the day even though the unlocked frontier contains a valid quest. The result depends on rotation order, not only on feasibility.

Fix: Search admissible two- and three-subject combinations and choose the first valid one in deterministic rotated order. Add the counterexample as a regression.

Effort: S

Change risk: low

### F-08 [P2] Periodic sync never advances its pull cursor

Evidence: `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncWorker.kt:23–32,53–56` reads `getLong(KEY_LAST_TIMESTAMP, 0L)` but schedules with `.setInputData(workDataOf(KEY_CHILD_ID to childId))`; successful output contains only `pushed` and `pulled`. `android/feature-progress/src/main/java/com/maxinesworld/featureprogress/ProgressSyncRepository.kt:80–84` forwards the unchanged value as `sinceEpochMillis` and returns only counts.

Impact: This scheduled path always requests history since zero. As history grows, sync repeats transfers and local writes for old records instead of fetching only changes; repeated video replacements also increase exposure to F-01.

Fix: Store a per-child server-issued cursor after successfully applying the corresponding pull, and resume from it on future runs. Page initial sync and make replay safe across interruption. Test two successive worker runs and failure before cursor commit.

Effort: M

Change risk: medium

## Open questions

1. Is optional progress sync enabled in deployed builds, and is it meant for cross-device restore or only LAN replication? Worker registration and backend behavior were outside scope.
2. Should historical mastery dates stay fixed at the learning location's zone or be recalculated in the child's current zone after travel?
3. Does product policy intentionally allow corrected item answers to count toward assessment passage, despite the handoff's first-scoring language?
4. Which schema versions were installed on the child's device? The available migration SQL applied in SQLite, but device validation and Room's runtime schema comparison were not run.
