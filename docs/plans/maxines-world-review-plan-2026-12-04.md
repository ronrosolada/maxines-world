# Maxine's World — Code Review & Implementation Plan

- **Reviewed commit:** `cd47e2e316633f3b3d7ca673e255d9ded82844c8` (`main`, 2026-12-04, after audit phases 1–4 and PR #8)
- **Review date:** 2026-12-04
- **Get the code:** `git clone https://github.com/ronrosolada/maxines-world.git && cd maxines-world && git checkout -b work cd47e2e316633f3b3d7ca673e255d9ded82844c8`. All paths below are relative to the repo root.
- **Audience:** an implementing LLM working **one task at a time**. Every task gives the goal, the files, the exact steps, the acceptance criteria, the tests to add, and what *not* to do.

---

## 0. The yardstick: the app's goal

From `README.md` and `HANDOFF.md`:

> Maxine's World is an offline-first Android learning app for Maxine, an animal-loving eight-year-old. It must be **factual, age-appropriate, learning-first, encouraging, privacy-preserving**, and fun **without letting rewards or decoration obscure understanding**.

Every task below is tagged with the part of that goal it protects. Priority order:

1. **G-FACT**: facts and answer keys must be correct.
2. **G-LEARN**: "passed" must mean she understood, not that she remembered, guessed or tapped.
3. **G-SAFE**: privacy, child safety, and the trusted-LAN-only boundary.
4. **G-KEEP**: progress is never lost; in-place OTA upgrades always work.
5. **G-DELIGHT**: rewards and animals work as promised and never mislead her.
6. **G-TRUTH**: the parent sees accurate progress, and the docs and gates tell the truth.
7. **G-MAINT**: one maintainer can keep this healthy.

### Key review insight (read before anything else)

The app is **video-first**. The old text-lesson player is intentionally unrouted, and `android/app/src/test/java/com/maxinesworld/app/VideoFirstRouteAuditTest.kt` enforces this. Maxine actually uses three surfaces:

- **Video Library + post-video quiz**: `feature-lesson-player/.../VideoLibraryViewModel.kt`, `VideoLibraryScreen.kt`, `MediaAssessmentQuiz.kt`
- **Assessment Arena**: `feature-lesson-player/.../AssessmentArenaViewModel.kt`, `AssessmentArenaScreen.kt`
- **Playroom home, daily quest, reward breaks, sanctuary, journal**

Several earlier audit fixes landed in code that is **not reachable**:

- P5-T1 "score first attempts" is in `Scorer` and `LessonPlayerViewModel`.
- Mastery writes are in `LessonCompletionRepository`.

So the live quizzes still have the problems those fixes meant to remove. Also, the parent dashboard reads tables (`mastery_records`, `progress_events`) that **nothing in production writes**.

**Rule for the implementer:** fix behaviour in the live surfaces listed above. Do not "fix" `LessonPlayerViewModel`, `LessonCompletionRepository`, `VideoStep`, or the `engine-activity` renderers unless a task tells you to.

---

## 1. Ground rules for the implementer

1. **One task = one branch = one PR.** Branch name `fix/<task-id>-short-name`. The commit subject is `fix(<area>): <what> (<TASK-ID>)`.
2. **Read the whole file before you edit it.** Line numbers in this plan are approximate (from commit `cd47e2e3`), so search for the named function or symbol.
3. **Do not reformat unrelated code** or rename public APIs a task doesn't mention.
4. **Hard "never" list:**
   - Never add `fallbackToDestructiveMigration` and never delete user data to "recover".
   - Never edit a schema JSON in `android/core-database/schemas/` for a version that already shipped (anything up to the current `version` in `MaxinesDatabase`).
   - If you change a Room entity, bump the DB version, add a `Migration` to `MaxinesMigrations.ALL_MIGRATIONS`, and add a migration test.
   - Never add a new network host, a permission, analytics, telemetry or a cloud call.
   - Never let Filipino text be spoken with an English voice. Fail visibly instead.
   - Every reward write (stars, coins, badges, receipts) must stay inside `withTransaction`, use deterministic ids, and use `insertIgnoring` or the existing idempotent DAO methods.
   - Never run anything against the real home server `maxines.home`. Use `MockWebServer` or fixtures.
5. **Content edits** (`*.json` under `assets/`, `server/content/`): change only the items the task names. Run the content gates (§2) before committing.
6. **Tests first where practical.** Write the failing test, watch it fail, then fix.
7. **Stop and report** if you hit any of these:
   - A test still fails after two honest fix attempts.
   - The task needs a decision listed in §3 and the decision does not cover the situation you hit.
   - You would have to break a rule in item 4.

   Write what you tried and the exact error output. Do not mark a task done when it isn't.
8. Update `CHANGELOG.md` under an `Unreleased` heading with one line per task.

---

## 2. Verification commands

Run from the repo root unless the block says `cd android` first.

```bash
# Kotlin unit tests + lint + assemble (run for every Kotlin task)
cd android
./gradlew testDebugUnitTest lintDebug assembleDebug --stacktrace

# Single module while iterating (example)
./gradlew :feature-lesson-player:testDebugUnitTest --stacktrace

# Instrumented tests (needs emulator; run when the task says "instrumented")
./gradlew :core-database:connectedDebugAndroidTest --stacktrace
./gradlew :app:connectedDebugAndroidTest --stacktrace

# Content gates (run for every content/tooling task)
cd ..   # back to repo root
python3 android/tools/content_pack_validation.py --strict
python3 android/tools/validate_media_assessments.py
python3 android/tools/validate_arena_packs.py
python3 android/tools/validate_catalog_parity.py
python3 android/tools/audit_media_assessment_uniqueness.py
python3 android/tools/content_quality_audit.py --check
python3 android/tools/dedupe_lesson_titles.py --check
PYTHONPATH=android:android/tools python3 -m unittest discover -s android/tools -p 'test_*.py' -v

# Playable-content gate (release semantics: no unreviewed content)
cd android
./gradlew :app:verifyPlayableContent --stacktrace
```

Some gates (`content_quality_audit.py --check`, `validate_arena_packs.py`) may fail at the start. Phase 1 fixes the content and Phase 7 wires the gates into CI. Before you start, record the baseline output of every command in the PR description.

---

## 3. Owner decisions (approved 2026-12-04)

The owner approved every recommended default below on 2026-12-04. Treat each one as decided and implement it as written. Tasks that rely on a decision are tagged **[per D#]** so you can trace the rule back here.

| ID | Question | Decision (approved) |
|---|---|---|
| **D1** | Which quiz file is the source of truth for video quizzes? The app reads quizzes from the downloaded LAN catalog (`server/content/catalog.json` shape, via `MediaCatalogParser`). `android/app/src/main/assets/content-pack/media-assessments.json` has the same 1,185 item ids but **every item differs** in prompt, options or key, and no Kotlin code reads it. | `server/content/catalog.json` is the authored source. Generate `media-assessments.json` from it with the T1.3 script, which keeps the existing validators working. Before deploying content changes to the hub, the owner checks that the hub serves this file (`curl http://maxines.home/catalog.json` diffed against the repo copy). The implementer never contacts the hub. |
| **D2** | Dead code: delete the unrouted text-lesson stack (`LessonPlayerViewModel`, `LessonCompletionRepository`/`Gate`/`Screen`, `VideoStep`, the `engine-activity` renderers, `ContentVerifier`, `SkillGraphRepository`, `VideoCheckpointRepository`, `RuntimeCapabilities`, `RewardsViewModel`/`RewardsScreen`), or keep it for a future text mode? | Delete it in Phase 8. Keep the pure logic that the live paths will reuse (`Scorer`, `MasteryEngine`). The bundled `month-01` JSON stays, because `ContentLessonLoader`/`ModuleCatalog` still read it. |
| **D3** | Playground day pass: after one completed quest, the child currently gets unlimited 5-minute breaks all day. Cap it? | Cap at 3 breaks per day (15 min). The cap is a constant now and can become a caregiver setting later. |
| **D4** | Home-phrase quest card: one tap by the child marks it done and grants a star. Require the caregiver to confirm? | Yes. Use a hold-to-confirm "Grown-up says done" button (no PIN). |
| **D5** | 142 of the 237 catalog videos are not Grade 3 (`gradeLevel` 1: 29, 2: 53, 4: 60). All 142 are `PREVIEW` and all 95 Grade 3 videos are `RELEASED`. The daily quest already filters to Grade 3 (`DailyQuestManager.kt` ~264), but the Video Library shows every video unlabelled. Filter them out, or label them? | Label them in the Video Library: "Review" for G1–2 and "Challenge" for G4. Keep the quest planner on Grade 3, falling back to the others only when no unpassed Grade 3 video remains. Implemented by T1.9. |
| **D6** | Should the media and QuickBits catalogs be signed (Ed25519, public key pinned in the app)? | Yes, but after Phase 4 (task T4.9, optional). |
| **D7** | Which fact-checker will sign off the content fixes in Phase 1? | The owner, or a Grade 3 teacher. The implementer only drafts; the reviewer approves. |

---

## 4. Review findings summary (ranked by goal impact)

Severity: **C** = critical, **H** = high, **M** = medium, **L** = low. The task ID points at the fix.

| # | Sev | Goal | Finding | Task |
|---|---|---|---|---|
| 1 | C | FACT | `yt-inczdfejnyc-q01` (and checkpoint `-cp01`) keys **41** as the even number, and the explanation says 41 ends in 0/2/4/6/8. | T1.1 |
| 2 | C | FACT | Place-value items with more than one correct option, e.g. "value of the 1 in 1,110" keyed 10 while 100 and 1000 are also listed. Affects `yt-lu9kmwqfltq-q02`, `yt-vntljsv2buy-q02`, `yt-syxeghdzm5c-q02`, `yt-iokeoylwto0-q02` and their `-cp02`. | T1.1 |
| 3 | C | FACT | Two video-quiz files disagree on every item. The validators only compare ids. | T1.3 **[per D1]** |
| 4 | H | LEARN | Live quizzes (video and Arena) replay the same items in the same option order after a fail, right after showing the correct answer in green. She passes from memory and earns stars. | T2.1 |
| 5 | H | LEARN | The correct option is the uniquely longest one in 71% of video items and 56% of Arena items; chance would be 25%. | T1.4 + T1.5 |
| 6 | H | LEARN | Answer keys follow a fixed rotation (`adcb…`, and q5 always repeats q1's key; every Arena pack in a curriculum has the same key string). | T1.4 |
| 7 | H | LEARN | Video quizzes are templated: about 100 Filipino items can be answered from the video title, 56% of prompts are reused word for word across videos, and the distractors are jokes. | T1.6 **[per D7]** |
| 8 | H | DELIGHT | The Living Sanctuary **never shows any animal**: species ids are `badge_mammal_tarsier`, earned ids are `mammal_tarsier`. The test uses the wrong id on both sides. | T3.1 |
| 9 | H | DELIGHT | Home never moves to a new day while the process lives (quest and playground stay on yesterday). | T3.2 |
| 10 | H | DELIGHT | Tapping a stale home-phrase card crashes the app (`require(questId in assigned)`). | T3.3 |
| 11 | H | LEARN/DELIGHT | The reward break has two clocks (host and game). The game pauses but the host doesn't, so the limit is overrun and the earned collectible is silently dropped. | T3.4 |
| 12 | H | DELIGHT | The H1 "keep the started game" guard uses `remember`, so it is lost on activity recreate (dark mode, font size, process death). | T3.5 |
| 13 | H | SAFE | QuickBits accepts absolute `http(s)://` URLs to any host and follows redirects, so a spoofed LAN catalog can stream internet video to the child. | T4.1 |
| 14 | H | KEEP | The DB corruption guard treats *any* exception (disk full, lock) as corruption, renames the DB and starts empty. Progress silently vanishes. | T5.1 |
| 15 | M-H | SAFE | The caregiver session stays live up to 10 minutes after leaving the dashboard, which opens journal export and then the Android share sheet (other apps) to the child. | T4.2 |
| 16 | M-H | KEEP | Legacy migration tests use invented shapes. A real historical v5 snake_case shape would crash `MIGRATION_5_7`. | T5.4 |
| 17 | M | KEEP | `versionCode` is the git commit count, so a squash or branch release produces a downgrade. The "fix" (uninstall) wipes progress. | T5.2 |
| 18 | M | KEEP | Shipped schema `11.json` was regenerated after release, and nothing stops that happening again. | T5.3 |
| 19 | M | LEARN | Arena pass rule is hardcoded `>= 8` / `== 10` and ignores `passingCount` / `questionCount`. | T2.2 |
| 20 | M | DELIGHT | Arena retake after a pass shows "+15 Stars / Claim" but awards nothing. | T2.3 |
| 21 | M | LEARN | Video quiz "passed" is computed in both the screen and the ViewModel with different rules. The UI unlocks the next video before the DB write succeeds, and the write has no error handling (crash). | T2.4 |
| 22 | M | LEARN | English GMRC and Makabansa Arena packs (`-us`, `-sg`) get Filipino UI copy and a Filipino voice, because language is guessed from the pack id. | T6.1 |
| 23 | M | LEARN | Read-aloud fails silently when the voice is missing, and Filipino speech includes the English words "Option A". | T6.2 |
| 24 | M | TRUTH | The parent dashboard shows 0 for mastery, subject progress, Filipino Foundations and streak, because those read tables nobody writes. Errors also display as zeros. | T7.1, T7.2 |
| 25 | M | LEARN | `MasteryEngine` uses UTC days (the Philippine "day" flips at 08:00), a broken activity-type parse, and lifetime instead of recent accuracy. | T7.3 |
| 26 | M | DELIGHT | One malformed journal save wipes the whole Ranger Journal. | T3.6 |
| 27 | M | LEARN | Winding the device clock back re-opens the playground without a quest. | T3.8 |
| 28 | M | LEARN | Day pass gives unlimited play. | T3.7 **[per D3]** |
| 29 | M | LEARN | A single tap on the home phrase completes it and grants a star. | T3.9 **[per D4]** |
| 30 | M | DELIGHT | A quest video passed just after midnight never counts. | T3.10 |
| 31 | M | DELIGHT | Sanctuary animals sit under the treat bar on short or landscape screens. | T3.11 |
| 32 | M | FACT | Checkpoint hint 2 always contains the answer, and the checkpoint manifest isn't used by the app. | T1.7 |
| 33 | M | FACT | A stale, different copy of the 18 Arena packs (different keys) ships in `core-content/src/main/assets/assessment-packs/`. | T1.8 |
| 34 | M | FACT | Specific item errors: tadpole item, answer given in the Filipino prompt, Banaue age, duplicated "Agila", ambiguous "Kami/Tayo", the iris/pupil item, and others. | T1.2 |
| 35 | M | TRUTH | The release gate doesn't run tests or content gates. The minified release is never launched. CI runs `verifyPlayableContent` with `-PallowUnreviewedContent=true`. | T7.5, T7.6 |
| 36 | M | TRUTH | Several validators (`validate_arena_packs`, `validate_media_assessments`, `dedupe_lesson_titles`, `content_quality_audit --check`) are not in CI. The tests for the CI gates were moved to `archive/`. | T7.4 |
| 37 | L | SAFE | A failed PIN attempt is counted only after PBKDF2 finishes (a process kill skips it). Reboot plus clock-forward shortens the lockout. | T4.4, T4.5 |
| 38 | L | SAFE | Duplicate, ungated `RangerJournalScreen` in `feature-child-home`. | T4.3 |
| 39 | L | SAFE | The child can "clear all downloads" or "download all" QuickBits without the caregiver gate. | T4.6 |
| 40 | L | SAFE | FileProvider shares the whole `files`/`cache` dirs (PIN hash, journal, voice clips). | T4.7 |
| 41 | L | SAFE | Voice recordings are never deleted. | T4.8 |
| 42 | L | SAFE | OTA staging uses a fixed file name, the download is uncapped, and the guard is cleared before install. | T4.10 |
| 43 | L | MAINT | Dead code, about 20 dead or hardcoded-path content scripts, a stale archive, a stale README/HANDOFF, a 44 MB design dump, stray files. | Phase 8 |
| 44 | L | DELIGHT | Small touch targets (24–36dp), 9–12sp text, and right/wrong shown by colour only. | T6.3 |
| 45 | L | KEEP | Quiz progress is lost on process death. | T6.4 |

### What is already good (do not break it)

- **Atomic, idempotent reward writes.** `withTransaction`, deterministic ids and `insertIgnoring` across video pass (`claimFirstPassingAssessment`), `DailyQuestRewardWriter`, Treat Shop and mini-game results.
- **Room is fail-closed.** There is no destructive fallback, `MaxinesMigrations.ALL_MIGRATIONS` is shared by the app and the tests, and every shipped version has a path to v13.
- **OTA update verification.** The update is staged in the private cache, hash-checked, signer and package pinned against the installed app, and checked for a newer versionCode.
- **PIN handling.** PBKDF2 at 120k iterations, the work factor stored, a constant-time compare, a lockout persisted with a monotonic anchor, and live session re-checks.
- **Bundled game WebViews are locked down.** No JS bridge, `blockNetworkLoads`, no file or content access, CSP `connect-src 'none'`.
- **Backups disabled.** No PII in logs. Only the launcher activity is exported.
- **No silent English voice for Filipino.** This is in `LessonTtsPlayer.speak`.
- **Answer positions are evenly spread** (45/45/45/45). The remaining problem is length and rotation, not position count.
- **Quest planner.** Deterministic, exhaustive search that excludes already-passed media.

---

## 5. Implementation plan

Work the phases in order. Inside a phase, tasks are independent unless a task says otherwise.

---

### Phase 1: Trustworthy facts (G-FACT, G-LEARN). Do first.

#### T1.1: Fix the wrong and ambiguous math answer keys
- **Why:** The app currently teaches "41 is even". Place-value items have several correct options.
- **Files:**
  - `server/content/catalog.json`
  - `android/app/src/main/assets/content-pack/media-assessments.json`
  - `android/app/src/main/assets/content-pack/video-checkpoints.json`
- **Steps:**
  1. Search each of the three files for `yt-inczdfejnyc-q01` and `yt-inczdfejnyc-cp01`.
  2. In each file, set `correctOptionIds` to the id of the option whose text is `42`. Rewrite the explanation to: `"42 ends in 2, so it is even. 41, 43 and 45 end in 1, 3 and 5, so they are odd."`
  3. For each place-value item `yt-lu9kmwqfltq-q02`, `yt-vntljsv2buy-q02`, `yt-syxeghdzm5c-q02`, `yt-iokeoylwto0-q02` and the matching `-cp02` entries:
     - Change the prompt so exactly one option is correct. Name the place, for example "What is the value of the 1 in the **tens** place of 1,110?". Better, use a number whose digits don't repeat, for example "What is the value of the 4 in 1,432?" with options 4 / 40 / 400 / 4000.
     - Make sure only one option is correct and the explanation matches.
  4. Do the same in whichever of the two quiz files exists. Until D1 is decided, keep both in sync by hand.
- **Done when:** the gates pass, and a new unit test (T1.5 adds the checker) finds 0 arithmetic errors.
- **Reviewer:** D7 must approve the new item text.

#### T1.2: Fix the named item-level content errors
- **Files:**
  - `android/app/src/main/assets/content-pack/month-01/lessons/*.json`
  - `android/app/src/main/assets/assessment-packs/*.json`
- **Fix each item below**, keeping the item id and changing only text, options and keys:

| Item | Problem | Fix |
|---|---|---|
| `science-g3-m01-d04-q02` | Asks about a tadpole, but every option is "Fish—…" | Options become "Frog—…" habitat choices. Key: tadpoles live in water (pond). |
| `filipino-g3-q3-w09-d04-q1`, `filipino-g3-q2-w04-d03-q1` | The answer appears in the prompt. "Nagkakanta" is colloquial. | Remove the name from the prompt sentence. Use "kumakanta". |
| `mathematics-g3-m01-d10-q01` | Adult wording ("state the rounding method before judging reasonableness") | Rewrite at Grade 3 level: "Round 47 to the nearest ten. Is 50 a good guess?" |
| `makabansa-g3-ph` item #5 | "mahigit 2,000 taon" (more than 2,000 years) for the Banaue terraces is disputed | Change to "daan-daang taon na" (hundreds of years). |
| `makabansa-g3-ph` item #6 | "Agila ng Pilipinas (Agila ng Pilipinas)" is duplicated | Remove the duplicate parenthetical. |
| `filipino-g3-ph` item #3 | "Sina Lito, Ana, at ako" could be Kami or Tayo | Add context: "…sabi ko sa guro (I tell the teacher)". Key: **Kami**. |
| `math-g3-us` item #1 | "mark is on the 4th interval" is ambiguous | "the mark is at the end of the 4th part" |
| `math-g3-ph` item #2 | The explanation is muddled | "Ang 4,685 ay nagiging 5,000 kapag ni-round sa pinakamalapit na libo, dahil ang 6 sa daanan ay 5 o higit pa." (4,685 becomes 5,000 when rounded to the nearest thousand, because the 6 in the hundreds place is 5 or more.) |
| `science-g3-ph` item #3 | "Pupil at Iris" (pupil and iris): it is the iris that controls the pupil | The key or explanation should say the **iris** controls how much light enters. |
| `science-g3-sg` item #9 | The explanation implies all mammals give live birth | Add: "Most mammals give birth to live young (the platypus and echidna lay eggs)." |
| `feature-rewards/.../WildlifeHabitatAffinity.kt` tarsier fact | "Each of its eyeballs is bigger than its brain" overstates it | "Each of its eyes is about as big as its whole brain!" |

- Also replace absurd distractors in the GMRC and Makabansa Arena packs ("Ginawa ito ng mga higante" (made by giants), "Sigawan sila" (shout at them)). Use plausible wrong answers a child might really choose.
- **Done when:** all content gates pass, and D7 has approved the diff.

#### T1.3: One source of truth for video quizzes **[per D1]**
- **Why:** The validated file and the shipped file differ on every item. Validation is meaningless until there is a single file.
- **Files:**
  - `android/tools/validate_catalog_parity.py`
  - `android/tools/build_media_catalog.py`
  - `server/content/catalog.json`
  - `android/app/src/main/assets/content-pack/media-assessments.json`
- **Steps (with the default D1):**
  1. Write `android/tools/sync_media_assessments.py`:
     - It reads `server/content/catalog.json` and writes `media-assessments.json` with the same items in its existing schema.
     - It is dry-run by default and only writes with `--write`.
     - It writes JSON with `indent=2` and `ensure_ascii=False`, and keys in a stable order.
  2. Change `validate_catalog_parity.py` so that it checks every item, not just the ids:
     - It compares a SHA-256 of `json.dumps({"prompt","options","correctOptionIds","explanation"}, sort_keys=True, ensure_ascii=False)` for each item.
     - It fails, listing the first 20 mismatching item ids, when any hash differs.
  3. Add `test_validate_catalog_parity.py` cases: same ids with a different key must fail, and identical content must pass.
  4. Run the sync with `--write` and commit the regenerated file.
- **Done when:** the parity check fails on a one-character change to any item and passes after the sync.

#### T1.4: Remove answer-key rotation and the longest-answer cue
- **Why:** Children learn "pick the longest" or "the pattern repeats".
- **Files:** a new `android/tools/rebalance_answer_keys.py`, and the quiz files in scope (the T1.3 source file and `assessment-packs/*.json`).
- **Steps:**
  1. Write the script, dry-run by default. For each MCQ item:
     - Shuffle the options with `random.Random(hash_of_item_id)`, using `hashlib.sha256(item_id.encode()).digest()` as the seed, so results are reproducible.
     - Remap `correctOptionIds` to the new option ids. Option ids stay `a`–`d` in order after the shuffle.
     - Never change option *text*.
  2. Print a report:
     - The key distribution for each file.
     - The longest repeating key pattern.
     - The percentage of items where the correct option is the uniquely longest.
  3. Shuffling cannot fix the length cue. For every item where the correct option is the uniquely longest, list its id in a CSV, `tools/out/length-bias-items.csv` (git-ignored). That list goes to T1.6 for rewriting.
- **Done when:**
  - Every file's key counts are within ±5% of uniform.
  - No 4-key pattern repeats for more than 3 consecutive items.
  - The CSV exists.
- **Do not** hand-edit keys. Always use the script.

#### T1.5: Add content-truth gates
- **Files:**
  - `android/tools/validate_media_assessments.py`
  - `android/tools/validate_arena_packs.py`
  - `android/tools/audit_media_assessment_uniqueness.py`
  - new `android/tools/arithmetic_fact_check.py`
  - their `test_*.py` files
  - `android/core-content/src/test/java/com/maxinesworld/corecontent/ContentPackIntegrityTest.kt`
- **Steps:**
  1. `arithmetic_fact_check.py` uses regexes to recognise these prompt types and verify the key:
     - "Which number is even/odd"
     - "rounded to the nearest ten/hundred/thousand"
     - "value of the D in N"
     - "A + B", "A − B", "A × B", "A ÷ B"

     It fails if the key is wrong, or if more than one option is correct (for example, both 100 and 1000 for a repeated digit). Exit code 1 on any failure.
  2. Length-bias gate in both validators:
     - Compute the share of items where the correct option is the uniquely longest by character count.
     - Fail if it is above **35%** for a file.
     - Add a `--max-length-bias` flag (default 0.35).
  3. In `audit_media_assessment_uniqueness.py`:
     - Strip a leading `[...]` prefix from prompts before grouping.
     - Add Filipino tautology patterns, for example `^Ang “.+” ang wastong sagot` ("X is the correct answer").
     - Flag any explanation whose only content is the answer text.
  4. Mirror the length-bias check in `ContentPackIntegrityTest.kt`, so `./gradlew check` also catches it.
- **Tests:** each new rule gets a passing and a failing fixture in its `test_*.py`.
- **Done when:** the gates fail at the current HEAD content (proving they work), pass after T1.1, T1.4 and T1.6, and are added to CI in T7.4.
- **Note:** to keep CI green until T1.6 finishes, the length-bias threshold may be set temporarily to the current measured value (for example 0.72). Leave a `TODO(T1.6)` comment, and lower it to 0.35 when T1.6 is done.

#### T1.6: Rewrite templated video quizzes **[per D7, large]**
- **Why:** A quiz answerable from the title, or the same 5 questions for different videos, does not check understanding.
- **Scope:**
  - About 100 Filipino "anong kasanayan ang pangunahing pinag-aaralan?" ("which skill is mainly studied?") items whose key is the title.
  - Items repeated word for word across videos (for example, Science `yt-qxb4vcsvitw` and `yt-uur2qkrjqw0` share all 5).
  - Joke distractors.
  - Off-topic items (for example, "minutes in an hour" in a coins video).
  - Every item in the T1.4 length-bias CSV.
- **Process for each video:**
  1. Write 5 items from the video's transcript or subtitles (the subtitle files live next to the media on the hub). If you don't have the transcript, **do not invent content**. Mark the video `needs-transcript` in a tracking CSV and skip it.
  2. Each item tests one idea shown in the video.
  3. Exactly one option is correct, and the distractors are plausible and similar in length to it.
  4. The explanation says *why* the answer is right.
  5. Language: English for English, Math and Science; Filipino for Filipino, Makabansa and GMRC.
  6. Remove the "[Subject Qn Epn: title]" prefix from prompts. The title is already on screen.
- **Batches:** about 20 videos per PR. Each PR is reviewed under D7.
- **Done when:** the uniqueness audit reports 0 repeated prompt groups, the length-bias gate is at 35% or below, and the tracking CSV shows every video either done or `needs-transcript`.

#### T1.7: Fix checkpoint hints, or remove the unused manifest **[per D2]**
- **Facts:** No app code reads `video-checkpoints.json` or `skill-graph.json` (`VideoCheckpointRepository` and `SkillGraphRepository` are unreferenced). All 711 `hint2_worked_example` texts contain the answer.
- **Decided (D2 = delete):**
  1. Delete both repositories.
  2. Delete `video-checkpoints.json` and `skill-graph.json`.
  3. Delete `validate_video_checkpoints.py` and `validate_skill_graph.py`, and their CI steps.

#### T1.9: Grade labels in the Video Library **[per D5]**
- **Files:**
  - `feature-lesson-player/.../VideoLibraryScreen.kt` (the video card composable)
  - `VideoLibraryViewModel.kt`
  - `core-model/.../MediaModels.kt` (`gradeLevel` ~62, which already defaults to 3)
  - `feature-child-home/.../DailyQuestManager.kt` (frontier filter ~264)
- **Steps:**
  1. On every video card where `gradeLevel != 3`, show a chip:
     - `gradeLevel < 3`: "Review" / "Balik-aral"
     - `gradeLevel > 3`: "Challenge" / "Hamon"

     Use a neutral colour, a text label (not colour alone), and a TalkBack description.
  2. Sort Grade 3 videos first within each subject and episode group. Keep the existing order otherwise.
  3. In `DailyQuestManager`, keep the `gradeLevel == 3` filter. If the Grade 3 frontier for the day is empty (every Grade 3 video passed), fall back to non-Grade-3 videos, Review first and then Challenge. Leave the existing `RELEASED` handling as it is.
- **Tests:**
  - A Compose test where a `gradeLevel = 2` card shows "Review" and a `gradeLevel = 3` card shows no chip.
  - A `DailyQuestManagerTest` case: with all Grade 3 videos passed, the quest picks a Grade 2 video. With one Grade 3 video unpassed, it picks that one.

#### T1.8: Delete the stale Arena pack copy in core-content
- **Files:** `android/core-content/src/main/assets/assessment-packs/` (18 files whose keys differ from the copies in `app`).
- **Steps:**
  1. `git rm -r` the directory.
  2. Search the code for anything that loads assets from `core-content` by that path. Nothing should break, because app assets win at merge.
  3. Add a test in `ContentPackIntegrityTest.kt` asserting the directory does not exist.
- **Done when:** the build and the Arena instrumented tests pass.

---

### Phase 2: "Passed" must mean understood (G-LEARN)

#### T2.1: Shuffle items and options on every quiz attempt
- **Files:**
  - `feature-lesson-player/.../MediaAssessmentQuiz.kt` (`MediaAssessmentQuizState`, `restartQuiz`)
  - `VideoLibraryViewModel.kt`
  - `VideoLibraryScreen.kt` (the option rendering around lines 469–480)
  - `AssessmentArenaViewModel.kt` (`ActiveAssessmentQuizState`, `startQuiz`, restart around lines 254–257)
  - `AssessmentArenaScreen.kt`
- **Steps:**
  1. Add `attemptNumber: Int` and `optionOrder: Map<String /*itemId*/, List<String /*optionId*/>>` and `itemOrder: List<String>` to both quiz state classes.
  2. On start or restart, build the orders with `kotlin.random.Random(seed)`. The seed is `System.nanoTime()` mixed with `attemptNumber`, so it is **not** fixed. Inject a `RandomSource` interface so tests can pass a fixed seed.
  3. Render options in `optionOrder`, and show the A/B/C/D labels by position, not by original id.
  4. Scoring still compares option **ids**, so the shuffle cannot change what counts as correct.
- **Tests:**
  - A unit test in each ViewModel test class: restart with a fake RandomSource that returns a different permutation, then assert the option order differs for at least one item and scoring is unchanged.
  - A test that submitting the originally-correct id is still correct after the shuffle.
- **Done when:** both tests pass and the screens show the shuffled order.

#### T2.2: One pass rule, shared by every quiz
- **Files:**
  - `android/engine-assessment/src/main/java/com/maxinesworld/engineassessment/Scorer.kt`
  - `AssessmentArenaViewModel.kt` (around lines 185–189: `>= 8`, `== 10`)
  - `AssessmentArenaScreen.kt` (hardcoded `/10`)
  - `VideoLibraryViewModel.kt` (around lines 357–362)
  - `VideoLibraryScreen.kt` (around line 402)
  - `core-model/.../AssessmentModels.kt`
- **Steps:**
  1. Add `object QuizPassRule { fun requiredCorrect(total: Int, authoredPassing: Int?): Int = maxOf(authoredPassing ?: 0, ceil(0.8 * total).toInt()); fun passed(correct: Int, total: Int, authoredPassing: Int?) = total > 0 && correct >= requiredCorrect(total, authoredPassing); fun perfect(correct: Int, total: Int) = total > 0 && correct == total }` in `engine-assessment`.
  2. Make `feature-lesson-player` depend on `:engine-assessment` if it doesn't already. Check its `build.gradle.kts`.
  3. Replace every inline threshold with `QuizPassRule`. Arena: total = `pack.items.size`, authored = `meta.passingCount`. Video: total = item count, authored = `passingCorrectCount`.
  4. Arena star tiers: perfect gives 15 and passed gives 10, as now, but based on `perfect(...)` and `passed(...)`.
  5. Replace `"/10"` in the Arena screen with `/${state.total}`.
  6. The screens must **read** `passed` from ViewModel state and never compute it.
- **Tests:** `QuizPassRuleTest` covering (5 items, authored 4), (10, 8), (12, null gives 10), (0 items gives not passed). Arena VM tests with a 5-item and a 12-item pack.

#### T2.3: Arena retake after a pass is labelled practice and grants nothing
- **File:** `AssessmentArenaViewModel.kt` (around lines 191–204)
- **Steps:**
  1. Before computing rewards, check `packId in state.passedPackIds`. If true, set `starsAwarded = 0` and `tokensAwarded = 0` and set `isPractice = true` in the result state.
  2. In the screen, show "Practice round — great review!" instead of "+15 Stars / Claim". Follow the existing `isReplay` pattern in the video quiz.
- **Test:** pass, restart, pass again, then assert `earnedStars == 0`, `isPractice == true`, and an unchanged star balance (a fake DAO).

#### T2.4: The video quiz decides once, unlocks only after the write, and never crashes
- **Files:** `VideoLibraryViewModel.kt` (the claim around lines 349–490), `VideoLibraryScreen.kt` (around lines 402 and 487–490)
- **Steps:**
  1. In the ViewModel, after the last answer:
     - Compute `passed` with `QuizPassRule` (T2.2).
     - Run the existing transaction inside `runCatching`.
     - Set the quiz state `result = QuizResult(passed, rewardGranted, error)`.
  2. **Remove** the optimistic additions to `passedMediaIds` and the next-video unlock from the screen and ViewModel. The unlock must come only from the existing `observePassedVideos` flow.
  3. On error, show a gentle message ("Hindi na-save. Subukan ulit." / "Couldn't save. Try again.") with a Retry that re-runs only the claim.
  4. Show "5 stars earned" only when `rewardGranted` is true.
- **Do not** change the transaction body or `claimFirstPassingAssessment`. It is correct.
- **Tests:**
  - A fake DAO that throws: the state shows the error, nothing crashes, and the video is not unlocked.
  - A normal pass: unlocked only after the flow emits.

---

### Phase 3: Child-visible bugs in rewards and home (G-DELIGHT, G-LEARN)

#### T3.1: Make the Living Sanctuary show earned animals
- **Files:**
  - `feature-rewards/.../WildlifeHabitatAffinity.kt` (species ids around lines 19–46)
  - `SanctuarySceneEngine.kt` (lines 44 and 55+, the anchor `when`)
  - `feature-rewards/src/test/.../SanctuarySceneEngineTest.kt`
- **Steps:**
  1. Rename every species `badgeId` from `"badge_<x>"` to `"<x>"` so it matches `android/app/src/main/assets/badge_catalog.json` (for example `"mammal_tarsier"`). Update the `when` anchors in `SanctuarySceneEngine.kt` the same way.
  2. Search the whole codebase for any other `"badge_` literal and fix each one consistently.
  3. Fix the test to use real catalog ids.
  4. Add `SanctuaryCatalogConsistencyTest`: load `badge_catalog.json` from the app assets (copy it as a test resource, or read the file path from the project dir), then assert every species `badgeId` exists in the catalog.
- **Done when:** a scene built from `setOf("mammal_tarsier")` plus its habitat has 1 resident. Then check by hand on the emulator: earn or seed a badge and see the animal.

#### T3.2: Home moves to the new day without a restart
- **Files:**
  - `feature-child-home/.../PlayroomHomeViewModel.kt` (`collectState` around lines 207–340, the `dayKey` capture around lines 216–219, `ensureToday` around line 259)
  - `app/.../MaxinesNavGraph.kt` (the `ViewReward` handler around line 221)
- **Steps:**
  1. Wrap the body of `collectState` in `localDateChangeSource.observe(zone).flatMapLatest { day -> /* existing combine using day */ }`. `localDateChangeSource` is already injected and used for the streak.
  2. Pass `day` explicitly to `ensureToday(day)`, `observeByChildAndDay(childId, day)` and `onHomePhrasePracticed(questId, day)`. Remove every `LocalDate.now()` inside this ViewModel.
  3. In `MaxinesNavGraph.kt`, build the playground reward-break id from the quest's own `dayKey` (it is in the UI state) instead of `LocalDate.now()`.
- **Test:** in `PlayroomHomeViewModelTest`, use a fake `LocalDateChangeSource`, emit day 1 then day 2, and assert that a new quest set is created for day 2 and `playgroundUnlocked` resets to false.

#### T3.3: A stale home-phrase tap must not crash
- **Files:** `DailyQuestManager.kt` (around lines 208–210), `PlayroomHomeViewModel.onHomePhrasePracticed`
- **Steps:**
  1. Change `markHomePhrasePracticed` to return `Boolean`: false when the id has no `HOME_PHRASE_PREFIX` or is not in `assigned`. Remove both `require` calls. Log at debug with no child data.
  2. In the ViewModel, wrap the call in `runCatching` and ignore a false result (the UI refreshes from the flow anyway).
- **Test:** call it with an unassigned id, then assert it returns false, nothing throws, and no completion or reward row is written.

#### T3.4: One clock for the reward break
- **Files:**
  - `app/.../RewardBreakViewModel.kt`
  - `app/.../RewardHubScreen.kt`
  - `core-database/.../RewardBreakPolicy.kt`
  - each game's ViewModel: `game-cat-cafe/.../CatCafeViewModel.kt` (around line 60), and the Kitten Match, Pawprint Parkour and Tarsier Canopy equivalents
- **Approach (simplest correct): the host owns time.**
  1. Expose `remainingMillis: StateFlow<Long>` from `RewardBreakViewModel`.
  2. Make the host pause too. On `ON_PAUSE`, persist `remainingMillis` and clear `startedAt`. On `ON_RESUME`, set a new `startedAt`. Use the existing persisted session row; add a field only if one is missing, which needs a DB migration (follow rule 4).
  3. Pass a `remainingMillis: () -> Long` (or the StateFlow) into each game screen and ViewModel instead of a fixed duration. Delete each game's own `RewardBreakClock` pause and resume logic.
  4. Keep `RESULT_GRACE_MILLIS` as it is.
- **Tests:**
  - Unit test the host: start with 5 minutes, pause, advance the fake clock 3 minutes, resume, and assert about 5 minutes remain.
  - Test that a result submitted right after expiry is accepted.
  - Add a test for each game ViewModel covering expiry, then `result()` gating. None exist today.

#### T3.5: Keep a started game across activity recreation
- **File:** `RewardHubScreen.kt` (`contentStarted` and `lastRemaining` around lines 88–89)
- **Steps:**
  1. Move `contentStarted` into `RewardBreakViewModel` as a `SavedStateHandle`-backed boolean that survives `consume`.
  2. Replace `remember` with a read from the ViewModel.
- **Test:** an instrumented test. Start a game, let the break expire, call `activityScenario.recreate()`, then assert the game node is still displayed.

#### T3.6: A corrupt journal must never be overwritten
- **File:** `feature-ranger-journal/.../JournalStore.kt` (decode around lines 68–72, writes from line 45)
- **Steps:**
  1. Make `decode()` return `Result<List<Entry>>`.
  2. On failure:
     - Copy the raw string to the key `journal_corrupt_backup_<epochMillis>` if no backup with that exact raw content exists.
     - Make `add`, `delete` and `setFavorite` return a failure without writing.
     - Surface a "journal needs a grown-up" state to the screen.
- **Test:** seed corrupt JSON, call `add`, then assert the raw value is unchanged and a backup key exists.

#### T3.7: Cap the daily playground **[per D3]**
- **Files:** `RewardBreakViewModel.kt` (`ensurePlaygroundSession`, `reactivateForDayPass`), `RewardBreakPolicy.kt`
- **Steps:**
  1. Add `const val MAX_DAY_PASS_SESSIONS = 3` in `RewardBreakPolicy`.
  2. Count today's day-pass sessions from the existing session or receipt rows. Add a column only if no row records this, with a migration.
  3. Refuse a new session once the count reaches the cap, and show Milo: "Tapos na ang laro ngayon — balik bukas!" (That's all the play for today, come back tomorrow!)
- **Test:** enter 4 times, then assert the 4th entry is refused.

#### T3.8: A clock rolled backwards cannot unlock rewards
- **Files:** `RewardBreakViewModel.kt` (`isPlaygroundUnlockedToday` around line 299), `DailyQuestRewardWriter`, `RewardBreakPolicy.remainingAt` (around line 42)
- **Steps:**
  1. Store a `lastSeenWallClockMillis` high-water mark in DataStore and update it on each app foreground.
  2. If `now < lastSeen - 10 minutes`:
     - Do not grant day passes or new reward breaks.
     - Show the caregiver a notice on the parent dashboard ("The tablet clock moved backwards").
     - Never delete anything.
  3. Compute the break countdown with `SystemClock.elapsedRealtime()` within a boot. Persist the remaining time on pause (this connects to T3.4).
- **Test:** a fake clock that goes backwards, then assert the playground stays locked.

#### T3.9: Caregiver confirms the home phrase **[per D4]**
- **Files:** the home-phrase card composable in `feature-child-home` (search for `HOME_PHRASE` and "Misyong Pantahanan"), `MaxinesNavGraph.kt` (around line 243)
- **Steps:**
  1. Replace the single tap with a hold-to-confirm button (≥1.5 s, with a visible progress ring) labelled "Grown-up: hold to confirm".
  2. Only call `onHomePhrasePracticed` when the hold completes.
- **Test:** a Compose test where a tap does nothing and a long press for 1.5 s calls the callback.

#### T3.10: Credit a quest video passed after midnight
- **File:** `DailyQuestManager.kt` (`creditPassedQuestIds`)
- **Steps:**
  1. When crediting passed ids, check today's set **and** any quest set whose `dayKey` is yesterday and is incomplete.
  2. Credit a passed id to the set that contains it.
  3. Write the completion row with that set's `dayKey`.
- **Test:** a set for day D contains video V, V passes at D+1 00:05, then assert D's set completes.

#### T3.11: Sanctuary animals stay tappable on short or landscape screens
- **File:** `feature-child-home/.../LivingSanctuaryScreen.kt`
- **Steps:**
  1. Measure the `CareBar` and Milo with `onSizeChanged`.
  2. Lay out residents inside `BoxWithConstraints` with height `maxHeight - careBarHeight - padding`.
  3. Scale resident size by `min(maxWidth, maxHeight)`.
- **Test:** a Compose test at 640×360dp (`DeviceConfigurationOverride` or `ForcedSize`), then assert each resident `hasClickAction()` and `isDisplayed()`.

#### T3.12: Small home fixes (low)
- Game seeds use `sessionId` instead of `rewardBreakId.hashCode()`. This is in each game ViewModel, for example `CatCafeViewModel.kt` around line 35.
- After the break expires, Cat Café auto-exits within 20 s even if the round is unfinished (`CatCafeDashScreen.kt` around lines 76–77).
- In `PlayroomHomeScreen.kt` `ContentLayout` (around lines 262 and 270), `railBeside` and `onVideosClick` are unused. Wire `onVideosClick` to the Videos entry, or remove both parameters.
- Add a small-viewport test of `PlayroomHomeScreen` at 360×480dp with fontScale 2.0, asserting that `performScrollTo()` reaches the Sanctuary preview buttons.

---

### Phase 4: Safety and privacy (G-SAFE)

#### T4.1: QuickBits loads only from the trusted host
- **Files:**
  - `core-network/.../ContentEndpoints.kt` (`resolve`, around lines 29–33)
  - `feature-lesson-player/.../QuickBitsRepository.kt` (`followRedirects` at line 49, URL resolution around lines 314–323, downloads around lines 137–175)
  - `app/src/main/res/xml/network_security_config.xml`
- **Steps:**
  1. Add `fun isTrustedUrl(url: String): Boolean` in `ContentEndpoints`. It is true only when `HttpUrl` parses the URL and its host equals the host of `baseUrl` or `fallbackBaseUrl` (exact, case-insensitive).
  2. Change `resolve()` so an absolute URL that is not trusted returns `null` (change the return type to `String?` and fix the callers). Do the same for the media catalog's use of `resolve`.
  3. In `QuickBitsRepository.validateCatalog`, drop any item whose `videoUrl` or `thumbnailUrl` does not resolve to a trusted URL.
  4. Set `followRedirects(false)` and `followSslRedirects(false)`.
  5. If the catalog provides `sha256` and `sizeBytes`, verify them before promoting a download (reuse the `MediaStorage` verification). If the catalog lacks them, keep today's behaviour but log a count.
  6. Add this inside `<network-security-config>`, before the `domain-config`:
     ```xml
     <base-config cleartextTrafficPermitted="false" />
     ```
     This doesn't change today's HTTPS behaviour much, but it documents intent. If the owner confirms the app never uses HTTPS (D6 discussion), also add `<trust-anchors />` to block HTTPS entirely.
- **Tests:**
  - `ContentEndpointsTest`: `resolve("https://evil.example/a.mp4")` returns null, and relative paths resolve to base.
  - A MockWebServer test where a 302 to another host is not followed.
  - A `validateCatalog` test where a foreign-host item is dropped.

#### T4.2: Close the caregiver session when leaving the dashboard
- **Files:**
  - `feature-auth/.../ParentSession.kt` (the comment at line 12 claims this already happens)
  - `app/.../MaxinesNavGraph.kt` (dashboard `onBack` around line 435, journal export gate around lines 302–303)
  - `feature-ranger-journal/.../RangerJournalScreen.kt` (around lines 148–152)
- **Steps:**
  1. Call `parentSession.revoke()` in the dashboard's back handler, and in a `DisposableEffect(Unit) { onDispose { parentSession.revoke() } }` inside the dashboard route.
  2. Journal export no longer relies on an existing session. Tapping Export opens the existing `ParentGate` PIN dialog, and only a correct PIN triggers the share intent.
- **Test:** a Compose or instrumented test: unlock, open the dashboard, press back, open the journal, then assert Export asks for the PIN (no share chooser).

#### T4.3: Delete the ungated duplicate journal screen
- **File:** `feature-child-home/src/main/java/com/maxinesworld/featurechildhome/RangerJournalScreen.kt`
- **Steps:**
  1. Confirm nothing imports it: search for `featurechildhome.RangerJournalScreen`.
  2. Delete it and any helpers only it uses.
  3. Add a test to `app/src/test/.../VideoFirstRouteAuditTest.kt` (or a new `ShareIntentAuditTest`) that scans the production sources and fails if `ACTION_SEND` appears outside `feature-ranger-journal`.

#### T4.4: Count a PIN attempt before verifying it
- **Files:** `feature-parent/.../ParentGateScreen.kt` (around lines 122–135), `feature-auth/.../ParentAuthViewModel.kt` (around lines 208–213)
- **Steps:**
  1. Inside the existing `attemptMutex`, increment and persist the failure counter **before** calling the PBKDF2 verify.
  2. On success, reset it to 0. On failure, leave it incremented and apply the lockout.
- **Test:** a fake verifier that suspends forever. Cancel the coroutine, then assert the persisted counter went up by 1.

#### T4.5: A reboot does not shorten the lockout
- **File:** `feature-auth/.../LockoutPolicy.kt` (around lines 47–48)
- **Steps:** when `nowElapsed < anchorElapsed` (a reboot was detected) and a lock was active:
  1. Re-arm the remaining time as `max(storedRemaining, 0)` against the new `elapsedRealtime`.
  2. Persist the new anchor.
  3. Do not trust wall-clock time to shorten it.
- **Test:** a unit test with `nowElapsed < anchor` and `nowWall > until`, asserting the remaining time is greater than 0.

#### T4.6: Gate "download all" and "clear downloads"
- **File:** `MaxinesNavGraph.kt` (around lines 368–369), plus the QuickBits screen buttons
- **Steps:**
  1. Hide both buttons unless `parentSession.isAuthorized()`, or move them to the parent dashboard's media section.
  2. Keep single-item download for the child if it exists.
- **Test:** a Compose test where the buttons are absent without a session.

#### T4.7: Narrow the FileProvider paths
- **File:** `app/src/main/res/xml/file_paths.xml`
- **Steps:**
  1. Replace the contents with only `<cache-path name="updates" path="updates/" />`.
  2. Search for every `FileProvider.getUriForFile` call and confirm each one uses a file under `cacheDir/updates/`. Fix any that don't, or stop and report.
- **Test:** an instrumented test where `getUriForFile` on a `filesDir` file throws `IllegalArgumentException`.

#### T4.8: Delete voice recordings after use
- **File:** `engine-activity/.../renderers/AudioRecordPlaybackRenderer.kt` (around lines 47 and 58–62)
- **Steps:**
  1. In `onDispose`, delete the `voice-*.m4a` file.
  2. Also, at app start, delete any `cacheDir/voice-*.m4a` older than 1 hour. Put this in `MaxinesWorldApp.onCreate` on an IO coroutine.
- **Note:** this renderer may be dead code (D2). If D2 deletes it, do only the startup cleanup and remove `RECORD_AUDIO` from `engine-activity/src/main/AndroidManifest.xml` if nothing else records.

#### T4.9: Sign the catalogs **[per D6; do after T4.1–T4.8]**
- **Steps:**
  1. Add Ed25519 verification (Tink, or the platform `java.security` on API 33+; check minSdk first) of a `catalog.json.sig` file.
  2. The public key goes in `BuildConfig`.
  3. Verify before `MediaCatalogParser.parse` and `writeCatalog`. On failure, keep the last good catalog.
  4. The hub-side signing script belongs in `tools/` and must read the private key from a path outside the repo.

#### T4.10: Harden the OTA download (low)
- **Files:** `core-network/.../AppUpdateManager.kt` (around lines 222–223), `feature-parent/.../ParentDashboardScreen.kt` (around lines 443–449)
- **Steps:**
  1. Stage each download to a unique file, `File.createTempFile("update-", ".apk", updatesDir)`, and delete older staged files at the start of each download.
  2. Abort if `totalBytes` exceeds 200 MB.
  3. Clear `isUpdatingApp` only after the installer intent is launched.
- **Tests:** two concurrent downloads get different files, and a 201 MB body aborts.

#### T4.11: Release script and CI hygiene (low)
- **`tools/bump_and_release.sh`:**
  - Validate `EXPECTED_CERT_SHA256` against `^[0-9a-f]{64}$`.
  - Parse the exact `Signer #1 certificate SHA-256 digest:` line, and require exactly one signer.
  - Commit `tools/release-cert.sha256`. It holds the public fingerprint only, never a secret.
  - Make the skipped version-monotonicity check fatal unless `--force` is passed.
  - Run `bash -n` on the script.
- **`.github/workflows/*.yml`:**
  - Add `permissions: contents: read` at the top level.
  - Pin actions to commit SHAs, keeping the tag in a comment.
- **`android/gradle/wrapper/gradle-wrapper.properties`:** add `distributionSha256Sum`, using the official checksum for the version in use.

---

### Phase 5: Progress is never lost (G-KEEP)

#### T5.1: The corruption guard must not wipe a healthy database
- **File:** `app/src/main/java/com/maxinesworld/app/di/DatabaseModule.kt` (`quarantineCorruptDatabaseIfNeeded`, around lines 28–47)
- **Steps:**
  1. Separate three outcomes:
     - `OK`: the query returned "ok".
     - `CORRUPT`: the query returned rows other than "ok", or threw `SQLiteDatabaseCorruptException`.
     - `UNKNOWN`: any other exception, such as disk full, locked, or I/O.
  2. Quarantine **only** on `CORRUPT`. On `UNKNOWN`, do nothing and let Room open normally. Room fails loudly if it really can't.
  3. Before renaming on `CORRUPT`, check free space with `dbFile.parentFile.usableSpace`. If it is below 2× the DB size, don't rename.
  4. On quarantine, write a DataStore flag `db_quarantined_at=<stamp>`. The parent dashboard shows "We found a damaged database and kept a copy (name). Contact support to restore." Do not build a restore UI now.
  5. Make sure this function never runs on the main thread. Call it from the `@Provides` method only if that is resolved off-main. Otherwise move it into `MaxinesWorldApp.onCreate` on `Dispatchers.IO` before anything touches the DB, and have the `LaunchedEffect` in `MaxinesNavGraph.kt` (around line 128) wait for it.
- **Tests:**
  - Robolectric or instrumented: open throws a generic `SQLiteException`, then the file is not renamed.
  - A deliberately corrupted file (overwrite the header bytes), then the file is renamed and the flag is set.

#### T5.2: Monotonic versionCode
- **File:** `android/app/build.gradle.kts` (`getGitVersionCode`, around lines 18–32)
- **Steps:**
  1. Derive the code from the latest `v<major>.<minor>.<patch>` tag: `major*10000 + minor*100 + patch`.
  2. **It must be greater than the shipped versionCode.** Look up the current shipped code with `aapt dump badging` on the last release APK, or in `HANDOFF.md`/`CHANGELOG.md`. If the formula gives a smaller number, add a fixed offset, for example `100000 + formula`.
  3. Fail the release build if HEAD has no tag. Debug builds may fall back to 1.
  4. In `release-gate.yml`, add a step comparing the new code against the previous tag's code (build both, or store the codes in a file) and fail if it is not strictly greater.
- **Stop and report** if you can't determine the shipped code. Getting this wrong blocks OTA updates.

#### T5.3: Shipped schemas are immutable
- **Steps:**
  1. Add a CI step to `ci.yml`, after the build:
     - Run `git diff --exit-code android/core-database/schemas`, which catches an entity change made without a version bump.
     - Run a small script, `android/tools/check_schema_immutability.py`, which fails if any `schemas/**/N.json` with N below the current DB version differs from `origin/main`.
  2. Add a note to `docs/04-db-v7-invariants.md` about the v11 incident (11.json was regenerated after it shipped).
  3. Correct the same doc: it says `fallbackToDestructiveMigration` is enabled (it isn't) and that v5 never shipped.

#### T5.4: Real legacy migration fixtures plus every-version coverage
- **Files:**
  - `core-database/.../Migrations.kt` (around lines 61 and 189–207)
  - `core-database/src/androidTest/.../MigrationTest.kt` (around lines 493 and 551–622)
- **Steps:**
  1. Recover the historical schemas into `core-database/src/androidTest/assets/legacy/`:
     - `git show 556edd73:<path to 5.json>` and `git show d9b95d0b:<path>`. Find the paths with `git show --stat 556edd73`.
     - The v11 schema as shipped in v0.71.0: `git show v0.71.0:android/core-database/schemas/.../11.json`.
  2. In `MIGRATION_5_7`, detect snake_case columns with `PRAGMA table_info(reward_ledger)`. If `child_id` exists:
     - Rebuild the table into the canonical camelCase shape (create a new table, `INSERT … SELECT child_id AS childId, …`, drop the old one, rename).
     - Do the same for `inventory`.
  3. Drop every historical index name if it exists: `idx_reward_source`, `idx_dqs_child_day`, `idx_dqc_child_day_quest`, `idx_pur_child_day`.
  4. Call `fixCollectedBadgesIndices(db)` from `MIGRATION_6_7` and every legacy entry point.
  5. Add a parameterized test, `everyShippedVersionReachesV13`. For each start version (1, 3, 4, both 5 variants, 6, 7…12):
     - Create the DB from the fixture.
     - Seed one row in every table, including a `type='STARS'` reward row.
     - Migrate to 13 with `ALL_MIGRATIONS`.
     - Assert the row counts and key values. STARS must become STAR.
- **This is instrumented.** Run `./gradlew :core-database:connectedDebugAndroidTest`.

#### T5.5: Release smoke test of the minified APK
- **Steps:**
  1. Add a CI job that builds `assembleRelease` with a **debug-signed** release variant (a separate `releaseSmoke` build type that `initWith(release)` and uses the debug signing config) and installs it on the existing emulator job.
  2. The job launches the app, creates a profile, opens Videos, opens the Arena and starts a pack, and opens the parent gate.
  3. Use `adb shell am start` and `uiautomator dump` checks, or an androidTest with `testBuildType = "releaseSmoke"`. Fail on any `FATAL EXCEPTION` in logcat.
- **Why:** R8 is enabled, and Room, Hilt and kotlinx-serialization stripping would only show up on the device.

---

### Phase 6: Language, accessibility, resilience (G-LEARN, G-DELIGHT)

#### T6.1: Arena language comes from data, not the pack name
- **Files:**
  - `core-model/.../AssessmentModels.kt`
  - `feature-lesson-player/.../ArenaExperiencePolicy.kt` (around lines 18–21)
  - `AssessmentArenaScreen.kt` (around line 567)
  - every `android/app/src/main/assets/assessment-packs/*.json` plus its catalog/index file
- **Steps:**
  1. Add `language: String` (`"fil"` or `"en"`) to the pack metadata. Make it required in `validate_arena_packs.py`.
  2. Set it in every pack. `gmrc-us`, `gmrc-g3-sg`, `makabansa-us` and `makabansa-g3-sg` are **English**.
  3. `arenaCopy` and the TTS language use `metadata.language`. Delete the `contains("gmrc"…)` guess.
- **Test:** `ArenaCatalogLanguageTest` loads the real catalog and, for each pack, asserts that the copy language equals `metadata.language`. As a heuristic, Filipino packs must contain at least one of "ang", "ng" or "mga" in their item text, and English packs none of the Filipino UI strings.

#### T6.2: Narration fails visibly and speaks one language
- **Files:**
  - `AssessmentArenaScreen.kt` (around lines 673–674 and 983)
  - `VideoLibraryScreen.kt` (any `speak` calls)
  - `LessonTtsPlayer.kt` (around lines 40–53, 78–84, 98–114)
- **Steps:**
  1. Every `speak(...)` call passes `onUnavailable`. Show a snackbar: "Walang boses na naka-install para sa Filipino. Basahin natin nang sabay!" (No Filipino voice is installed. Let's read it together!) or the English equivalent.
  2. Localise the option labels in spoken text: Filipino uses "Sagot A" (Answer A), English uses "Option A".
  3. In `LessonTtsPlayer`:
     - Before speaking, check `voice.features` for `KEY_FEATURE_NOT_INSTALLED` and `isNetworkConnectionRequired`. Treat either as unavailable when offline.
     - Make `pendingRequest` thread-safe: post listener callbacks to the main thread with `Handler(Looper.getMainLooper())`, or guard with `synchronized`.
  4. **Keep** the rule that Filipino never falls back to an English voice.
- **Test:** a fake TTS engine with no `fil` voice, then assert `onUnavailable` is called and nothing is spoken.

#### T6.3: Child-sized touch targets and non-colour feedback
- **Files:** `AssessmentArenaScreen.kt` (the Listen and Hint chips around lines 668–700, "Read Explanation" around line 976, pack Start around line 457, right/wrong colours around lines 840–851), `VideoLibraryScreen.kt` (the equivalent places)
- **Steps:**
  1. Add `Modifier.minimumInteractiveComponentSize()` or `heightIn(min = 48.dp)` to every tappable element.
  2. Make child-facing text at least 14sp.
  3. Add a ✓ or ✗ icon (Material `Icons.Rounded.Check` and `Close`) with a `contentDescription` ("Tama" / "Correct", "Mali" / "Not quite") next to the coloured state.
- **Test:** a Compose test using `assertTouchHeightIsAtLeast(48.dp)` on the chips and buttons.

#### T6.4: Quiz progress survives process death
- **Files:** `AssessmentArenaViewModel.kt` (around line 34), `VideoLibraryViewModel.kt` (`assessmentQuiz`, `watchedMediaIds`)
- **Steps:**
  1. Save `packId`/`mediaId`, `index`, `correctCount`, `selected`, `submitted`, `attemptNumber`, the option-order seed (from T2.1) and `watchedMediaIds` into the existing `SavedStateHandle`.
  2. Restore them in `init`.
- **Test:** build the ViewModel with a pre-filled `SavedStateHandle`, then assert it resumes at the same question.

#### T6.5: A broken pack shows a friendly error
- **File:** `AssessmentArenaViewModel.startQuiz` (around lines 127–129)
- **Steps:**
  1. If the pack is null, set `error = "Hindi ma-load ang pagsusulit."` ("The quiz couldn't be loaded.")
  2. When loading a pack, drop items whose `correctOptionIds` is empty or refers to a missing option, and log the count. If fewer than 5 items remain, show the error.
- **Test:** a pack with one bad item loads with 9 items, and a null pack sets the error.

---

### Phase 7: Truthful progress for the parent, and honest gates (G-TRUTH)

#### T7.1: Parent dashboard numbers come from tables that are written
- **File:** `feature-parent/.../ParentDashboardScreen.kt` (the ViewModel around lines 207–327)
- **Steps:**
  1. Source "lessons/videos completed", "subject progress", "streak" and "Filipino Foundations" from `video_watch_ledger` (passed videos), the Arena pass rows and `lesson_completions`. Do not use `progress_events` or `mastery_records`. Look up the exact DAO names in `core-database`.
  2. Push grouping into SQL (`GROUP BY subject`), or run the mapping with `.flowOn(Dispatchers.Default)`.
  3. Remove the nonexistent `"DEVELOPING"` state.
  4. Show the first-try pass rate where the data exists (`passedOnFirstAttempt`).
  5. The streak's "today" comes from `localDateChangeSource`, not `LocalDate.now()` captured once.
  6. Cancel the previous child's collectors when `load()` runs again (keep a `Job` and cancel it).
- **Test:** a VM test with fake DAOs: 3 passed videos in Math, then assert Math shows 3, and the streak is correct across a fake day change.

#### T7.2: Dashboard errors are shown as errors
- **File:** `ParentDashboardScreen.kt` (around line 260, `.catch { emit(ParentDashboardState(isLoading=false)) }`)
- **Steps:**
  1. Replace the catch with `ParentDashboardState(error = "Couldn't load progress")` and a Retry that restarts collection.
  2. Never show zeros on error.
- **Test:** a DAO flow that throws, then assert the error state and no zero counts.

#### T7.3: Fix MasteryEngine, then write mastery from the live quizzes
- **Files:** `engine-mastery/.../MasteryEngine.kt` (lines 34, 37–39, 59), `VideoLibraryViewModel.kt` (inside the pass transaction), `AssessmentArenaViewModel.kt`
- **Steps:**
  1. In `MasteryEngine`:
     - Group days by `ZoneId.systemDefault()`, passed in as a parameter so tests can use `Asia/Manila`.
     - Take the activity type from an explicit field on `ProgressEvent`, not `substringAfterLast("_")`.
     - Use the accuracy of the last N=5 attempts for NEEDS_REVIEW.
  2. Inside the **existing** video-pass transaction and the Arena reward transaction, also:
     - Write `ProgressEvent` rows (one per item, first-attempt correctness only, `skillId` = the video's subject plus competency tag if present, otherwise the media id).
     - Call `MasteryEngine.computeMastery` to upsert `mastery_records`.
     - Record **failed** attempts too, in a separate small transaction that grants no rewards.
  3. Do not change the reward logic.
- **Tests:**
  - `MasteryEngineTest` with Manila times 07:30 and 08:30 on the same local day, asserting they are not a delayed review.
  - Recent accuracy below 0.6 while lifetime accuracy is 0.7 gives NEEDS_REVIEW.
  - A VM test where a pass writes events and a mastery row.

#### T7.4: Every content gate runs in CI, and the gates have tests
- **Files:** `.github/workflows/ci.yml` (Python steps around lines 67–150), `archive/legacy-tools/test_*.py`
- **Steps:**
  1. Add CI steps:
     - `validate_arena_packs.py`
     - `validate_media_assessments.py`
     - `dedupe_lesson_titles.py --check`
     - `arithmetic_fact_check.py` (from T1.5)
     - `check_schema_immutability.py` (from T5.3)
  2. Change `content_quality_audit.py --summary` to `--check`.
  3. Move back into `android/tools/` the tests for gates that CI runs: `test_content_pack_validation.py`, `test_content_similarity_gate.py`, `test_assessment_duplicate_gate.py`, `test_dedupe_lesson_titles.py`, `test_content_review.py`. Fix their import paths, and make them pass or report the failures.
  4. The CI step `./gradlew :app:verifyPlayableContent -PallowUnreviewedContent=true` should be split in two:
     - Keep this permissive run for PR builds.
     - Add a strict run (no flag) to `release-gate.yml`.

#### T7.5: The release gate gates what ships
- **File:** `.github/workflows/release-gate.yml` (around lines 54–69)
- **Steps:**
  1. On a tag, run `testDebugUnitTest`, `lintDebug`, every content gate (same list as T7.4), the strict `verifyPlayableContent`, and the T5.2 versionCode check.
  2. Add a step that queries the GitHub API with `gh api repos/{owner}/{repo}/commits/$GITHUB_SHA/check-runs` and fails unless every `ci.yml` job succeeded for that SHA.
  3. Document in `README.md` that the locally signed APK must be built from the tagged commit, with its SHA-256 recorded in the release notes.

#### T7.6: Educator approval is tied to content
- **Files:** `android/app/build.gradle.kts` (`verifyPlayableContent`, around lines 191–250), `android/tools/mark_lessons_reviewed.py`, `tools/content_engine/educator_approve.py`
- **Steps:**
  1. When an item is marked reviewed, store `reviewedBy`, `reviewedAt`, and `reviewedHash` (SHA-256 of the item's learner-facing fields).
  2. `verifyPlayableContent` fails if `reviewedHash` doesn't match the current content.
  3. Bulk-marking scripts must take `--reviewer "<name>"` and refuse to run without it.
- **Note:** this will mark everything as unreviewed at first. Coordinate with D7 before turning it on in strict mode.

---

### Phase 8: Cleanup for one maintainer (G-MAINT) **[D2 for code deletion]**

Do these only after Phases 1–7 are merged, so deletions don't conflict with fixes.

#### T8.1: Delete dead Kotlin code **[per D2]**
- **Delete:**
  - `LessonPlayerViewModel` and its screen
  - `LessonCompletionRepository`, `LessonCompletionGate`, `LessonCompletionScreen`
  - `VideoStep.kt`
  - the `engine-activity` renderers: delete the whole module if nothing live uses it, and remove it from `settings.gradle.kts` and the dependents' `build.gradle.kts`
  - `ContentVerifier`, `RuntimeCapabilities`
  - `RewardsViewModel` and `RewardsScreen` in `feature-rewards/.../RewardsManager.kt` (around lines 63–150)
  - the dormant sync worker and repository in `feature-progress` (`ProgressSyncRepository`, `ProgressSyncWorker`), unless the owner plans sync
- **Keep:** `Scorer`/`QuizPassRule`, `MasteryEngine`, `ContentLessonLoader`, `ModuleCatalog`, and the bundled `month-01` JSON.
- **Steps:**
  1. For each file, search for references outside its own test file. Delete the file and its tests together.
  2. Update `VideoFirstRouteAuditTest.kt` so it no longer lists the deleted "compatibility surfaces".
  3. Build after each module change.
- **Done when:** `./gradlew testDebugUnitTest lintDebug assembleDebug` is green and the APK is smaller. Record the before and after size.

#### T8.2: Retire one-off content scripts
- **Steps:**
  1. Move these to `archive/legacy-tools/`:
     - In `tools/content_engine/`: every script that hardcodes `/home/ron/workspace` or mutates content with no dry-run. That includes `educator_fix_*.py`, `educator_gate_fixes.py`, `fix_mcq_position_bias.py`, `clean_catalog.py`, `batch_upgrade_all_curriculum.py`, `educator_audit_and_reauthor.py` and `repackage_v120.py`.
     - In `android/tools/`: `pacing_b1a_simuno.py`, `pacing_b2_generalizer.py`, `pacing_b3_titles.py`.
  2. Find hardcoded paths with `grep -rln "/home/ron" tools android/tools`.
  3. Every script that stays and writes files must default to dry-run and need `--write`.
  4. Add `tools/README.md` listing every remaining script: purpose, read-only or `--write`, and whether it runs in CI.

#### T8.3: Remove the stale content archive
- **Steps:**
  1. `git rm -r archive/legacy-text-lessons/`. The bundled `android/app/src/main/assets/content-pack/month-01/` is the real source, and 5 archive files had already drifted. Git history keeps the archive.
  2. Replace it with `archive/README.md`: "Legacy text lessons were removed on <date>; the live copy is `android/app/src/main/assets/content-pack/month-01/`. See git history before <commit>."
  3. Fix the README "Content Architecture Evolution" section, which currently has the relationship backwards.

#### T8.4: Truthful README and HANDOFF
- **`README.md`:**
  - Fix the gate commands to use `android/tools/…`.
  - Remove the "120 tests" claim.
  - Replace the content-architecture section.
  - List the CI gates exactly as they run after T7.4.
- **`HANDOFF.md`:** replace it with a short current-state page: version, the last verified device session, open owner decisions D1–D7, and links to `CHANGELOG.md` and this plan. Move the old content to `docs/history/HANDOFF-2026-08.md`.
- **Root files:** delete `task-1.3-report.md` and `.superpowers/` (agent scratch reports).

#### T8.5: Shrink the repository (optional, owner's call)
- About 44.6 MB is in `design-options/`, `sketches/` and `android/docs/design/reference/*.png` (up to 3 MB each).
- Move them to Git LFS, or to a separate `maxines-world-design` repo. Do **not** rewrite history without the owner's approval.
- Check the licence of `sources/ph-matatag-g3-filipino-q1-slm-v2.zip` (a DepEd SLM), since the repo is public. Remove it if redistribution isn't allowed.

---

## 6. Suggested PR sequence

| PR | Tasks | Notes |
|---|---|---|
| 1 | T1.1, T1.2 | Content fixes. Reviewer under D7. Small and urgent. |
| 2 | T1.8, T3.1, T3.3 | Quick, high-value, independent. |
| 3 | T1.5 (threshold temporarily relaxed), T7.4 | Gates first, so later content work is measured. |
| 4 | T2.2 → T2.3 → T2.4 | Shared pass rule, then the two consumers. |
| 5 | T2.1 | Per-attempt shuffle. |
| 6 | T4.1, T4.2, T4.3 | Child-safety trio. |
| 7 | T5.1 | Corruption guard. |
| 8 | T3.2, T3.10 | Day rollover. |
| 9 | T3.4, T3.5 | Reward-break clock. |
| 10 | T1.3 **[per D1]**, T1.4, T1.9 **[per D5]** | Then T1.6 in batches of about 20 videos. |
| 11 | T5.2, T5.3, T5.4, T5.5, T7.5 | Release and data durability. |
| 12 | T6.1–T6.5 | Language, accessibility, resilience. |
| 13 | T7.1, T7.2, T7.3 | Parent truth. |
| 14 | T3.6–T3.12, T4.4–T4.11 | Remaining medium and low items. |
| 15 | Phase 8 | Cleanup. |

After PRs 1–9: install the build on the real tablet over the current install, without clearing data. Run one session with Maxine: one video plus its quiz, one Arena pack, the playground, the sanctuary, and the parent dashboard. Record pass or fail for each step in `HANDOFF.md`. This follows the device-first advice in `docs/plans/2026-12-02-next-steps-sol.md`.

## 7. Definition of done (whole plan)

- 0 known-wrong answer keys. The arithmetic checker and the length-bias gate (≤35%) run in CI and pass.
- One video-quiz source, and a parity check that compares content, not just ids.
- A retried quiz shows a new option order, and the pass rule lives in one function.
- The sanctuary shows earned animals. Home rolls over at midnight. No crash from stale quest cards. The reward break has one clock and respects the daily cap.
- No media from hosts other than the configured LAN hosts. The caregiver session ends when leaving the dashboard. Journal export always asks for the PIN.
- The DB is never quarantined on non-corruption errors. The versionCode is monotonic. Shipped schemas are immutable. Every shipped version migrates to v13 in tests with real fixtures.
- The parent dashboard shows real, non-zero numbers sourced from written tables, and shows errors as errors.
- The README and HANDOFF describe what actually runs.
