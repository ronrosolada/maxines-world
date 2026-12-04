# Maxine's World — Gamification Review & Sticker Plan

- **Repo:** `https://github.com/ronrosolada/maxines-world`
- **Reviewed commit:** `cd47e2e316633f3b3d7ca673e255d9ded82844c8` (2026-12-04)
- **Get the code:** `git clone https://github.com/ronrosolada/maxines-world.git && cd maxines-world && git checkout -b work cd47e2e316633f3b3d7ca673e255d9ded82844c8`. All paths are relative to the repo root.
- **Audience:** an implementing LLM working one task at a time. Each task lists the files, steps, tests, and acceptance criteria.
- **Companion plan:** `maxines-world-review-plan-2026-12-04.md`, the general code review. It is referenced below as **CR-Tx.y**. Some tasks here depend on it, and those dependencies are marked.

---

## 0. Goal and design principles

**App goal** (README): learning comes first, facts must be trustworthy, and delight should help Maxine (8, loves animals) stay curious, *rather than distract from understanding*.

So the rewards must follow these rules. They are based on Self-Determination Theory (autonomy, competence, relatedness) and on the evidence about the overjustification effect in children.

1. **Reward evidence of understanding, never time or taps.** Today stickers are paid per 30 minutes watched. That rewards screen time, not learning.
2. **Make rewards informational.** Every reward says *what she did well* ("You remembered how tarsiers hunt!"), not just "+5".
3. **Give choice (autonomy).** She chooses which animal joins her next. A fixed catalog order removes all agency.
4. **Make progress visible (competence).** She can always see how close the next animal is.
5. **Stickers are kept, never spent.** An 8-year-old experiences spending a collected animal as a loss. Stickers get *used* (placed, fed, photographed, studied) but never consumed.
6. **Using a sticker should itself be learning.** The animal cards are real Philippine wildlife. That is Grade 3 Science (living things, habitats, food, endangered animals), plus Filipino and English reading.
7. **No dark patterns:**
   - No loot boxes or randomness she can farm.
   - No streak that punishes a missed day.
   - No countdown FOMO, no leaderboards, no "you lost".
   - No reward for replaying content she has already passed.
8. **Bring the family in (relatedness).** Caregiver-given stickers, printable stickers, and conversation prompts.
9. **Keep it simple.** An 8-year-old should be able to explain every currency in one sentence.

---

## 1. Ground rules for the implementer

These are the same rules as the companion plan (§1 there). The most important:

- One task per branch and PR. Commit message: `feat(rewards): <what> (<TASK-ID>)` or `fix(...)`.
- Read the whole file before editing. Line numbers are approximate (commit `cd47e2e3`), so search for the symbol.
- Every reward write goes in `withTransaction`, uses deterministic ids, and uses `insertIgnoring` or the existing idempotent DAO methods. Never use random UUIDs for rewards.
- **Room:** the current DB version is 13 (check `MaxinesDatabase`).
  - Any new table or column means: bump the version, add a `Migration` to `MaxinesMigrations.ALL_MIGRATIONS`, export the new schema JSON, and add a migration test seeded with data.
  - Never edit a shipped schema JSON. Never use destructive migration.
- No new network hosts, permissions, telemetry or cloud calls.
- Content edits (`badge_catalog.json`, species facts) need owner or educator approval (decision GD7).
- Respect reduced motion (`LocalAnimationsDisabled`). Keep reveals at 420 ms or less with no stacked sparkles, as the design review (`docs/sol-ui-design-review-v2-taste-impeccable-2026-08-30.md`) requires.
- Child-facing copy comes in **English and Filipino** pairs, at Grade 3 reading level.
- Verify with:
  ```bash
  cd android
  ./gradlew testDebugUnitTest lintDebug assembleDebug
  ./gradlew :core-database:connectedDebugAndroidTest   # when the DB changes
  ```
- Stop and report rather than guess if a §3 decision does not cover your situation or a rule would be broken.

---

## 2. Review: how the reward system actually works today

The app is video-first. The old text-lesson path (`LessonPlayerViewModel`, `LessonCompletionRepository`) is unrouted, so everything wired only through it is dead. `docs/gamification-mechanics.md` still describes that dead loop.

### 2.1 Live reward map

| Item | Live sources | What it's used for | Verdict |
|---|---|---|---|
| **Stars** | Video quiz first pass +5 (`feature-lesson-player/.../VideoLibraryViewModel.kt` ~440). Arena pack pass +10, or +15 for 10/10 (`AssessmentArenaViewModel.kt` ~185–227). Home phrase tap +1 per day (`DailyQuestManager.markHomePhrasePracticed`). | Header chip and parent total **only** | **No purpose.** A number that just goes up. |
| **Tokens** (`COIN` in DB) | Arena pack pass +2, once per pack (18 packs, so **36 lifetime max**). Mini-games mint none. | Treat Shop: 3 items, 25 tokens total (`feature-rewards/.../TreatShop.kt`) | Runs out in about a week. Purchases **never appear in the sanctuary**, even though the copy says they are "for Milo's sanctuary". |
| **Stickers** (`collected_badges`) | 1 per 1,800 "accredited seconds" of passed videos (`VideoWatchRewardPolicy.kt`, `VideoLibraryViewModel.kt` ~451–476), in **fixed catalog order**. The caregiver can award or revoke. | Field Guide (look and flip a card), home preview, sanctuary residents | Several gaps; see 2.2. |
| **Sanctuary pieces** | Daily quest complete, 1 per day, 12 total (`DailyQuestRewardWriter.kt`, `SanctuaryCatalog.kt`) | Unlock habitats in the Living Sanctuary | Stop after 12 days with nothing to replace them. |
| **Mini-game collectibles** | Cat Café, Tarsier Canopy, Kitten Match → inventory (`RewardBreakViewModel.kt` ~216) | **Never displayed** (home filters inventory to Treat Shop ids) | Invisible reward. |
| **Activity paws** | Only the unrouted lesson player | — | Dead. |
| **Streak** | Computed from `progress_events`, which nothing live writes | `LearningStreakCard` | **Always 0.** Discouraging. |
| **Weekly expedition and "First Steps" sticker** | `BadgeAwarder.recordLessonCompletion` / `recordFirstLessonCompletion`, only called from the unrouted path | — | Dead. |
| **Playground day pass** | Daily quest complete | Unlimited 5-minute sessions until midnight | Not bounded (CR-T3.7). |
| **Milo celebration** | `MiloCelebration` only inside `BadgeRevealScreen`, which has no caller | — | Dead. The best delight moment never plays. |
| **God mode** | Caregiver toggle (`GodModeManager`, `ParentDashboardScreen` ~377) | Shows everything as owned on Home, and unlimited playground | **Never expires.** Home and Field Guide disagree about what is owned. |

### 2.2 Sticker-specific findings

**S1 (H): Stickers pay for minutes, not understanding.** About 1.4 passed videos make one sticker.

- All 62 animals are earned after about 85 videos.
- The remaining **152 videos (64%) earn no sticker** at all, so the incentive disappears exactly when the habit should be forming.
- Arena packs, where quizzes are longest, earn no stickers.

**S2 (H): She never knows she earned one.**

- `newlyAwardedStickerName` is set (`VideoLibraryViewModel.kt` ~483) but **no screen reads it**.
- `BadgeRevealScreen` (`feature-rewards/.../WildlifeFieldGuideScreen.kt` ~281) has no caller.
- `Routes.wildlifeFieldGuide(childId, badgeId)` is never called with a `badgeId`, so the "scroll to new sticker" logic is dead.

**S3 (H): She can't see progress toward the next sticker.**

- `WatchToEarnQuestCard` (`feature-child-home/.../SecondaryCards.kt` ~236) has no caller.
- `calculateProgressTowardNextSticker` / `remainingSecondsToNextSticker` are never used.

**S4 (H): Sanctuary residents never appear.**

- Species ids are `badge_mammal_tarsier`, while earned ids are `mammal_tarsier`.
- Fixed by CR-T3.1.

**S5 (M): No choice.** Stickers arrive in catalog order: 10 forest, 10 sky, 10 songbird, and so on. That means:

- Biome pages stay incomplete until about sticker 51.
- Animals she can't house yet (no habitat unlocked) arrive first.

**S6 (M): A sticker can only be looked at.** The Field Guide shows a silhouette, then a flip card with a fun fact. Nothing happens when she completes a biome, and there is no further thing to do with it.

**S7 (M): The Field Guide copy is wrong.** It says "complete lessons to earn" (`WildlifeFieldGuideScreen.kt` ~182), but lessons are retired.

**S8 (M): The facts are not all trustworthy.**

- About 20 English fun facts are exaggerated or false. Examples: "tawilis is the only freshwater sardine in the world" (false), "Samar cobra found only on Samar" (false), tarsier "eyeball bigger than its brain" (exaggerated).
- 51 of 63 Filipino facts are one boilerplate sentence ("…mahalagang bahagi ng kalikasan…", roughly "…an important part of nature…").
- 41 Filipino names just copy the English name.
- One species is duplicated: `mammal_naked_backed_bat` and `mammal_negros_fruit_bat` are both *Dobsonia chapmani*.
- The full table is in G-B1.

**S9 (M): Sanctuary feeding teaches wrong diets.**

- `SanctuarySceneEngine.preferredTreat` (`feature-rewards/.../SanctuarySceneEngine.kt` ~27–32) guesses the diet by matching the asset name.
- Results: the tarsier (insects) and the cobra get figs, the pangolin (ants) gets leaves, and the eagle-owl gets fish.

**S10 (M): 13 stickers have no art.**

- Missing: `milestone_first_steps`, `palawan_stink_badger`, `dinagat_gymnure`, `negros_fruit_bat`, `panay_cloudrunner`, `tube_nosed_fruit_bat`, `sulu_hornbill`, `apo_myna`, `luzon_water_redstart`, `palawan_flycatcher`, `polillo_forest_dragon`, `cebu_small_worm_skink`, `palawan_horned_frog`.
- In the sanctuary they render as **a crocodile** (`LivingSanctuaryScreen.kt` ~139 fallback).
- In the Field Guide they render as a generic paw icon.

**S11 (L): Photo labels are misleading.** "Real-life photo of X" is used on AI storybook art (13 entries in `badge_photos.json`). `badgePhotoKindLabel` has no case for `field_or_captive_photo` or the AI kinds.

**S12 (L): Caregiver awards are weak.**

- `earnedDate = "parent_awarded"` is not a date.
- No reason is recorded.
- Revoke silently returns the sticker to the pool.

**S13 (L): Stale earned set.** `VideoLibraryViewModel` reads the earned set *outside* the claim transaction (~386). A concurrent caregiver award makes the app report a sticker name whose insert was ignored.

### 2.3 Economy-wide findings

- **E1 (H): Quiz retries replay the same items in the same order,** so first-pass rewards can be won from memory. This is fixed by **CR-T2.1** and **must land before** any new reward that pays per quiz pass (Phase C).
- **E2 (M): The Arena retake screen says "+15 Stars · +2 Tokens" but awards nothing** (CR-T2.3). Similarly, 8/10 then 10/10 says +15 but stays at 10.
- **E3 (M): The home phrase is honour-system** (one child tap) and counts as a quest target (CR-T3.9).
- **E4 (M): Arena stars and tokens are two inserts outside a transaction** (`AssessmentArenaViewModel.kt` ~217–243).
- **E5 (M): Tokens have a 36-lifetime cap and a 25-token sink.** Treat Shop items don't render anywhere meaningful.
- **E6 (L): The streak card always shows 0.** A streak is also the wrong mechanic for an 8-year-old: it punishes missed days.
- **E7 (L): The sanctuary stops growing after 12 quest days.**
- **E8 (L): `docs/gamification-mechanics.md` describes the dead lesson loop,** and its key names differ from the code (`…:sanctuary-piece` vs `…:piece`).

### 2.4 What is good (keep)

- Idempotent, deterministic reward ids everywhere. `claimFirstPassingAssessment` is the single gate for video rewards.
- Watching is enforced (seeks don't count), and duplicate stickers are impossible.
- The sanctuary concept itself is excellent:
  - Day and night activity cycles.
  - Tap an animal to hear an English or Filipino fact read aloud.
  - Feeding, and petting Milo.
- Treat Shop items are cosmetic only; perks were turned into no-ops.
- All 62 animals are real Philippine wildlife, mostly endemic. That's a strong learning theme.
- Mini-game screens honestly say they don't award stickers or tokens.

---

## 3. Owner decisions (approved 2026-12-04)

The owner approved every recommended default below on 2026-12-04. Treat each one as decided and implement it as written. The companion plan's decisions D1–D7 are approved too.

| ID | Question | Decision (approved) |
|---|---|---|
| **GD1** | Replace "1 sticker per 30 minutes watched" with the **Star Trail**: every 15 first-pass quiz stars, she picks a new animal? | **Yes.** Stars get a purpose, quiz understanding is rewarded, and pacing spreads over the whole library (math in §4). |
| **GD2** | Stars needed per sticker | **15** (3 videos or about 1 Arena pack). It is a constant, `STARS_PER_STICKER`, so it's easy to tune. |
| **GD3** | Does she choose from 3 offered animals, or get a surprise? | **Choose from 3.** An optional "Surprise me" button picks one of the 3. |
| **GD4** | When the new system ships, what happens to stickers and stars she already has? | **Keep every sticker.** Start the trail from her current star total as the baseline, and give one welcome pick. Nothing is taken away. |
| **GD5** | Printable sticker sheet for a caregiver to print on sticker paper? | **Yes**, behind the caregiver PIN, using only art that is licensed for printing (see G-D7). |
| **GD6** | Journal captions as optional writing practice? | **Yes, optional**, with a sentence starter. Never required for a reward. |
| **GD7** | Who approves animal facts and Filipino names? | The owner, or a teacher or naturalist. The implementer drafts and does not self-approve. |
| **GD8** | New art for the 13 missing animals: commission it, generate it, or show an honest placeholder? | Show an honest "drawing coming soon" card now (G-B6). Replace it when art exists. |
| **GD9** | Biome-completion rewards: which cosmetic? | A Milo outfit per biome and a biome banner in the sanctuary. |

---

## 4. Target design: "Ranger Trail"

### 4.1 The loop (as the child sees it)

```
Watch a video / do an Arena pack
        │  pass the quiz (first pass only)
        ▼
  ⭐ Stars fill the Ranger Trail  ──(15 ⭐)──►  "Pick your new animal friend!" (choose 1 of 3)
        │                                                   │
        │                                                   ▼
        │                                  Sticker card + Milo celebration
        │                                                   │
        ▼                                                   ▼
 Daily quest (3 targets) ──► sanctuary piece / tokens    Use the animal (learning):
                                                          • Read its card (EN/FIL, read-aloud)
                                                          • Fact Check (1 question)      ─┐
                                                          • Feed it the right food        ├─► 3 Field Notes = ⭐ Expert card (gold frame)
                                                          • Photograph it in its habitat ─┘
                                                          • Complete a biome page → Milo outfit + banner
                                                          • Ranger Rank goes up
```

### 4.2 Currencies after the change: each has one sentence and one job

| Currency | One sentence for Maxine | Earned by | Used for |
|---|---|---|---|
| **Stars ⭐** | "Stars show what you learned. 15 stars bring a new animal friend." | First pass of a video quiz (+5), Arena pack (+10, +15 if perfect), home phrase (+1, confirmed by a caregiver per CR-T3.9) | The Ranger Trail. They are not spent: the trail is cumulative, with a sticker at every multiple of 15. |
| **Animal stickers** | "Your animal friends. Collect all 62 Philippine animals!" | Ranger Trail picks, milestones, caregiver gifts | Sanctuary residents, Field Notes, journal photos, biome pages, Ranger Rank, printable sheet |
| **Tokens** | "Tokens buy decorations for Milo's sanctuary." | Daily quest complete (+3), Arena first pass (+2) | Treat Shop decorations that **appear in the sanctuary** |
| **Sanctuary pieces** | "Finish today's quest to build Milo's sanctuary." | Daily quest complete | Unlock habitats. After all 12: a "Ranger Day" count and +2 bonus tokens |

Retired from child view: activity paws, the streak counter, and invisible mini-game collectibles (these move to Milo's shelf; see G-E4).

### 4.3 Pacing math (why 15 stars)

- **Videos:** 237 × 5 ⭐ = 1,185 ⭐, enough for **79 stickers**.
- **Arena:** 18 packs × 10–15 ⭐ = 180–270 ⭐, enough for **12–18 stickers**.
- **Total available:** about 1,365–1,455 ⭐ = **91–97 stickers' worth**, for 62 stickers. So she can collect everything without exhausting the library. Collection completes after roughly 2/3 of the content, versus 1/3 today.
- **Daily quest** = 1 video plus 2 Arena packs. That is about 25–35 ⭐ per day, or about 2 stickers per day *while Arena packs last* (about 9 days). After that it is video-only, about 1 sticker per 3 videos.
- **Front-loading is intentional:** early wins build the habit. To slow it down, raise `STARS_PER_STICKER` to 20, which gives 68–72 stickers' worth.
- **After all 62:** Field Notes (62 × 3 = 186 learning actions), Expert cards, Ranger Rank and the Animal Review pack keep the stickers meaningful with no new animals needed.

### 4.4 Ranger Rank (a prestige title, not a currency)

Ranks are computed from **Expert cards** (all 3 Field Notes done) and **biomes completed**. Collecting alone does not count, so the rank rewards learning about the animals.

| Rank (EN / FIL) | Requirement |
|---|---|
| Junior Ranger / Batang Ranger | Start |
| Trail Ranger / Ranger ng Landas | 5 Expert cards |
| Habitat Ranger / Ranger ng Tirahan | 15 Expert cards + 1 biome complete |
| Senior Ranger / Punong Ranger | 35 Expert cards + 3 biomes |
| Guardian of the Islands / Tagapag-alaga ng Kapuluan | All 62 Expert cards |

The rank shows on the home header and the Field Guide cover. Reaching a rank plays the Milo celebration once.

---

## 5. Implementation plan

**Prerequisites from the companion plan (do these first):**

- CR-T3.1: sanctuary id fix.
- CR-T2.1 and CR-T2.2: quiz shuffle and the shared pass rule.
- CR-T2.3: Arena practice-mode copy.
- CR-T3.9: home phrase confirmed by a caregiver.

Phases A and B can start right away. **Phase C must not start until CR-T2.1 is merged.**

---

### Phase A: Make the existing rewards work and tell the truth

#### G-A1: Show the sticker reveal when a sticker is earned
- **Files:**
  - `feature-lesson-player/.../VideoLibraryViewModel.kt` (`newlyAwardedStickerName` ~52, ~483)
  - `VideoLibraryScreen.kt`
  - `feature-rewards/.../WildlifeFieldGuideScreen.kt` (`BadgeRevealScreen` ~281)
  - `MiloCelebration.kt`
  - `app/.../MaxinesNavGraph.kt`
- **Steps:**
  1. Change `newlyAwardedStickerName: String?` to `newlyAwardedBadgeIds: List<String>`, the ids actually inserted (see G-A6).
  2. In `VideoLibraryScreen`, when the list is non-empty after the quiz result dialog closes, show `BadgeRevealScreen` for the first id. Then call `viewModel.onStickerRevealShown(id)`, which removes it from the list.
  3. The reveal's primary button, "See it in my Field Guide", navigates to `Routes.wildlifeFieldGuide(childId, badgeId)`, so the existing scroll-to-new logic runs. The secondary button is "Back to videos".
  4. Respect reduced motion; `MiloCelebration` already does.
- **Tests:**
  - A VM test where a pass that crosses the threshold gives `newlyAwardedBadgeIds == [id]`, and `onStickerRevealShown` clears it.
  - A Compose test where the reveal shows the animal name and the button navigates with the `badgeId`.

#### G-A2: Show progress toward the next sticker
- **Files:** `feature-child-home/.../SecondaryCards.kt` (`WatchToEarnQuestCard` ~236), `PlayroomHomeScreen.kt`, `PlayroomHomeViewModel.kt`, `VideoLibraryScreen.kt` (quiz result dialog)
- **Steps:**
  1. Before Phase C, wire the existing card using `VideoWatchRewardPolicy.calculateProgressTowardNextSticker(totalAccreditedSeconds)`. In Phase C, G-C2 replaces this with the Star Trail.
  2. Rename the card's UI to "Ranger Trail" now, so the name doesn't change twice.
  3. Show it on Home under the quest card. Also show a one-line progress note in the quiz-result dialog, for example "2 more videos to your next animal".
- **Test:** a Compose test where 900 s gives 50% progress and the text mentions the next animal.

#### G-A3: Correct the Field Guide copy and empty states
- **File:** `WildlifeFieldGuideScreen.kt` (~182)
- **Steps:**
  1. Replace "complete lessons to earn" with "Pass video quizzes and Arena packs to meet new animals!" / "Pumasa sa mga pagsusulit para makakilala ng bagong hayop!" (Pass the quizzes to meet a new animal!)
  2. After Phase C, change it to the Star Trail wording.
  3. Search the whole codebase for any other "lesson" reward copy and fix each one.

#### G-A4: Treat Shop purchases appear in the sanctuary
- **Files:** `feature-child-home/.../LivingSanctuaryViewModel.kt`, `LivingSanctuaryScreen.kt`, `feature-rewards/.../TreatShop.kt`
- **Steps:**
  1. Have `LivingSanctuaryViewModel` read the owned inventory (the same DAO `PlayroomHomeViewModel` uses ~303).
  2. Add a fixed `decorAnchor: Pair<Float, Float>` per `TreatShopItem` (the basket near Milo, the cushion bottom-left, and so on).
  3. Render owned items in the sanctuary scene above the ground and below the residents.
  4. Use the existing `iconKey` art. If none exists, draw a simple Canvas shape. Never use emoji (the design review bans it).
- **Test:** owning `cozy-milo-cushion` puts the cushion node in the sanctuary composition.

#### G-A5: Replace the always-zero streak with a non-punishing "Ranger Days" count
- **Files:** `PlayroomHomeViewModel.kt` (~144–160), `PlayroomHomeScreen.kt` (`LearningStreakCard` ~311)
- **Steps:**
  1. Count distinct `dayKey`s in `daily_quest_completions` (or the quest-complete receipts) for this child, for this week and for all time.
  2. Show "Ranger days this week: 3" plus 7 small paw prints for Mon–Sun, filled for done days.
  3. **Never** show "streak lost" or a reset message. Missed days are simply unfilled.
- **Test:** completions on Mon and Wed give 2 filled paws, and nothing negative is shown.

#### G-A6: Award stickers inside the transaction, with a fresh earned set
- **File:** `VideoLibraryViewModel.kt` (~386 and ~451–476)
- **Steps:**
  1. Move the `earnedBadges` read **inside** the claim transaction.
  2. Use the DAO insert's return value (change the DAO to return `Long` rowId, or `-1` when ignored) to build the list of ids actually inserted.
  3. When all 62 are collected, show a one-time "You found every animal!" message instead of silently continuing.
- **Test:** pre-insert the next badge as a concurrent caregiver award, then a pass. The reported ids must not include it, and the next free badge is awarded.

#### G-A7: Arena reward writes in one transaction
- **File:** `AssessmentArenaViewModel.kt` (~217–243)
- **Steps:** wrap the star and token inserts in `database.withTransaction { }`, keeping the deterministic ids. This builds on CR-T2.3, which also stops the false "+15" copy.
- **Test:** a failure-injecting DAO on the token insert means no star row is committed.

#### G-A8: God mode expires and is consistent
- **Files:** `core-database/.../GodModeManager.kt`, `ParentDashboardScreen.kt` (~377), `WildlifeFieldGuideScreen.kt`, `PlayroomHomeViewModel.kt` (~264–310)
- **Steps:**
  1. Store `enabledUntilEpochMillis` (now + 30 minutes) instead of a plain boolean. `isEnabledNow()` compares it against the clock.
  2. The Field Guide uses the same `isEnabledNow` so all screens agree.
  3. Show a visible "Preview mode — ends in N min" banner on child screens while it is active.
  4. God mode must **never** write reward rows; confirm that by reading the code.
- **Test:** enabled at T, `isEnabledNow` is false at T+31 minutes.

#### G-A9: Show mini-game collectibles on "Milo's shelf"
- **Files:** `RewardBreakViewModel.kt` (~216), `LivingSanctuaryScreen.kt` or `SanctuaryPreviewCard.kt`
- **Steps:**
  1. Add `MiniGameCollectibleCatalog` (id → name and art), with ids taken from each game (`CatCafeViewModel.kt` ~74, `TarsierCanopyViewModel.kt` ~116, `KittenMatchViewModel.kt` ~77).
  2. Render owned collectibles on a small shelf in the sanctuary, labelled "Playground keepsakes".
  3. Change the mini-game screen copy to: "Games don't give stickers or tokens, but you might find a keepsake for Milo's shelf!"
- **Test:** inserting an inventory row for a known collectible id shows it on the shelf.

#### G-A10: Rewrite `docs/gamification-mechanics.md`
- Describe only the **live** loop: the state after Phase A, then update it again after Phase C.
- Use the real key names from the code.
- Mark the lesson-path rules as retired.
- Add the principles from §0 of this plan.

---

### Phase B: Make the animal content trustworthy (per GD7: owner approves content)

#### G-B1: Fix the fun facts
- **Files:** `android/app/src/main/assets/badge_catalog.json` (`fun_fact`), `feature-rewards/.../WildlifeHabitatAffinity.kt` (the English facts there are identical, so change both). Better still is G-B4.
- Apply these corrections. Each one is a draft for the approver.

| id | Problem | Draft replacement |
|---|---|---|
| `mammal_tarsier` | "eyeball bigger than its brain" is exaggerated; the emoji is a monkey | "Each of its eyes is about as big as its whole brain! Its eyes can't move, so it turns its head almost all the way around." |
| `mammal_tamaraw` | "about 500 left" is outdated | "Only a few hundred tamaraws live in the wild, all on Mindoro." |
| `mammal_spotted_deer` | Says only babies are spotted | "Even grown-ups keep their golden spots! It lives only on Negros and Panay." |
| `mammal_calamian_deer` | The swimmer claim is unsupported; the title "Low-Dash" is unclear | "It runs with its head low through tall grass on the Calamian Islands." Title: "Grass Runner". |
| `mammal_pangolin` | "even tigers can't open" (no tigers in Palawan); marked DIURNAL | "Its tough scales roll into a ball that hungry predators can't open." Set the activity period to NOCTURNAL. |
| `bird_duck` | "rainbow" wings is overstated; wrong biome zone | "A shiny green patch flashes on its wings." Move it to the freshwater zone. |
| `bird_eagle_owl` | The "football field" claim is invented | "It's the biggest owl in the Philippines, with orange eyes and floppy ear tufts." |
| `bird_visayan_hornbill` | "heard from 100 m" is unverified | "Its big wings make a loud whoosh when it flies." |
| `bird_negros_bleeding_heart` | The nickname is invented | "A shy dove with a red 'heart' patch on its chest. It lives only on Negros and Panay." |
| `bird_cebu_black_shama` | "copies car alarms" is invented | "One of the best singers in the forest, found only on Cebu." |
| `bird_philippine_trogon` | The "forest flame" quote is invented | "The male has a bright pinkish-red belly." |
| `bird_palawan_tit` | The yellow cap is wrong | "Bright yellow belly and a black head." |
| `reptile_philippine_crocodile` | "sparkles in the sun" | "One of the most endangered crocodiles in the world. It lives only in Philippine rivers and marshes." |
| `reptile_forest_turtle` | The marking is on the head, not the shell | "A pale stripe on the back of its head looks like a bow tie. It lives only in Palawan." |
| `reptile_philippine_cobra` | Exaggerated; no safety message | "It can spit venom, so never go near one! It would rather slither away from people." |
| `reptile_samar_cobra` | "only on Samar" is false | "It lives in the southern islands: Samar, Leyte, Bohol and Mindanao." |
| `reptile_box_turtle` | "Philippine box turtle" is not its name | Rename to "Southeast Asian box turtle" (FIL "Pagong na kahon"). Note that it is native, not endemic. |
| `fish_tawilis` | "only freshwater sardine in the world" is false | "A sardine that lives in fresh water, found only in Taal Lake!" |
| `fish_sinarapan` | "10 on your thumb" is exaggerated | "Only about 1 to 1.5 cm long, about the size of your fingernail! It's from Lake Buhi." |
| `butterfly_golden_birdwing` | "gold-tipped" | "Its back wings shine bright gold." |
| `mammal_tube_nosed_fruit_bat` | A hypothesis stated as fact | "Scientists think its tube nose helps it breathe while it eats fruit." |
| `reptile_cebu_small_worm_skink` | "legless" may be wrong | Verify. If unsure, use "It has tiny legs and burrows like a worm." |
| `amphibian_mindoro_tree_frog` | Species not confirmed | Verify the species and its name. If it can't be confirmed, replace it (see G-B2). |
| `milestone_first_steps` | It appears in the species catalog | Remove it from the species catalog (`WildlifeHabitatAffinity`); it is a milestone, not an animal. |

- **Done when:** the approver signs off in the PR, and `ContentPackIntegrityTest` or a new `BadgeCatalogTest` passes (G-B4).

#### G-B2: Replace the duplicate bat species
- `mammal_naked_backed_bat` and `mammal_negros_fruit_bat` are the same species (*Dobsonia chapmani*).
- Keep `mammal_negros_fruit_bat`.
- Replace `mammal_naked_backed_bat` with the **Philippine flying lemur / Kagwang** (*Cynocephalus volans*), with id `mammal_flying_lemur`.
- **If a child already owns `mammal_naked_backed_bat`:** add a migration step (SQL `UPDATE collected_badges SET badgeId='mammal_flying_lemur', id=childId||'_mammal_flying_lemur' WHERE badgeId='mammal_naked_backed_bat'`) inside the next DB migration (G-C1). Never delete an owned sticker.
- Kagwang fact draft: "It glides from tree to tree on a furry 'cape' of skin, up to 100 meters!" (to be verified by GD7).

#### G-B3: Real Filipino names and real Filipino facts
- **Files:** `WildlifeHabitatAffinity.kt` (the Filipino name and Filipino fact columns), or the new data file from G-B4
- **Steps:**
  1. Replace the copied English names. Drafts to verify:
     - Philippine eagle → Haribon / Agila ng Pilipinas
     - Cockatoo → Katala
     - Rufous hornbill → Kalaw
     - Philippine duck → Papan
     - Mouse-deer → Pilandok
     - Pangolin → Balintong
     - Flying fox → Kabog
     - Philippine cobra → Ulupong
     - Gray's monitor → Butaan
     - Sailfin lizard → Ibid / Layagan
     - Monitor lizards → Bayawak
     - Peacock-pheasant → Tandikan
     - Apo myna → Martines ng Apo (**not** "Maya", which means sparrow)
     - Frogs → "Palaka ng …"
     - Turtles → "Pagong ng …"
     - Golden birdwing → Ginintuang Paruparo
  2. Write a **specific** Filipino fact for each of the 51 boilerplate entries. It should translate the corrected English fact at Grade 3 level, not be a generic sentence.
  3. Replace the template `signatureBehavior` ("Shows its signature … behavior") with one real behaviour per animal.
- **Test:** `BadgeCatalogTest` fails if any Filipino fact contains "mahalagang bahagi ng kalikasan" or if any two facts are identical.

#### G-B4: One structured animal data file
- **Why:** facts currently live in two places: the JSON and a Kotlin file with long positional constructor calls. That causes drift and makes review hard.
- **Steps:**
  1. Extend each entry in `badge_catalog.json` with:
     ```json
     {
       "id": "mammal_tarsier",
       "biome": "forest_friends",
       "name_en": "Philippine tarsier", "name_fil": "Mawmag",
       "title_en": "Moon-Eyed Jumper", "title_fil": "Malaking Mata",
       "fact_en": "...", "fact_fil": "...",
       "behavior_en": "...", "behavior_fil": "...",
       "diet": "INSECTS",
       "activity": "NOCTURNAL",
       "habitat_zone": "EMERALD_FOREST_MEADOW",
       "where_en": "Bohol, Samar, Leyte, Mindanao", "where_fil": "...",
       "iucn": "NT",
       "endemic": true,
       "fact_check": { "prompt_en": "...", "prompt_fil": "...", "options": [...], "correct": "b", "explain_en": "...", "explain_fil": "..." }
     }
     ```
  2. Make `WildlifeHabitatAffinity`, `SanctuarySpeciesCatalog` and `BadgeLoader` read from this file and delete the hardcoded Kotlin rows. Keep the existing ids.
  3. Add `BadgeCatalogTest` (unit test) that checks:
     - Every field is present and non-blank.
     - Ids are unique, and scientific names are unique if you add them.
     - `diet`, `activity` and `iucn` are valid enum values.
     - Every animal has art or is in the "coming soon" list.
     - The `fact_check` has exactly one correct option, and its answer is stated in `fact_en`, so she can learn it from the card.
     - No Filipino boilerplate.
- `fact_check` items need GD7 approval. Write them from the card fact only, so nothing is tested that the card doesn't teach.

#### G-B5: Correct diets in the sanctuary feeding game
- **Files:** `SanctuarySceneEngine.kt` (`preferredTreat` ~27–32), `SanctuaryTreat` enum
- **Steps:**
  1. Replace the string matching with `species.diet` from G-B4.
  2. Change the treats to diet groups an 8-year-old can learn:
     - `INSECTS` (Kulisap)
     - `FRUIT` (Prutas)
     - `NECTAR` (Nektar)
     - `LEAVES_GRASS` (Dahon at damo)
     - `FISH` (Isda)
     - `SMALL_ANIMALS` (Maliliit na hayop)
  3. Map each species. For example:
     - Tarsier → INSECTS
     - Pangolin → INSECTS (ants and termites)
     - Flying fox → FRUIT
     - Eagle → SMALL_ANIMALS
     - Eagle-owl → SMALL_ANIMALS
     - Cobras → SMALL_ANIMALS
     - Frogs → INSECTS
     - Tamaraw and deer → LEAVES_GRASS
     - Crocodile → FISH
     - Flowerpecker → NECTAR
  4. A wrong choice gives a hint from the data: "Tarsiers eat insects like crickets. Try again!"
  5. For SMALL_ANIMALS, show a gentle picture (a mouse or lizard silhouette), not graphic art.
- **Test:** for every species, `feed(species, species.diet)` is accepted and every other diet is rejected.

#### G-B6: Honest art labels and a placeholder for missing art
- **Files:** `BadgeArtwork.kt`, `BadgePhotoArtwork.kt`, `badge_photos.json`, `LivingSanctuaryScreen.kt` (~139)
- **Steps:**
  1. Fix `badgePhotoKindLabel`:
     - `field_or_captive_photo` → "Real photo"
     - `ai_storybook_sticker` / `ai_vector_storybook_asset` → "Storybook drawing"
     - Never say "Real-life photo" on a drawing.
  2. For the 13 animals with no art, show a "Drawing coming soon" card with the animal's silhouette or initials and its name. Do not show the paw icon, and **never a crocodile**. In the sanctuary, render a neutral "footprints" marker with the name label.
  3. Add these 13 ids to a `ART_PENDING` list checked by `BadgeCatalogTest`, so that new art removes them from the list.
- **Optional (GD8):** commission or generate consistent storybook art for the 13 and add it to `feature-rewards/src/main/res/drawable-nodpi/animal_<id>.png`.

#### G-B7: Show conservation status on the card
- **Files:** `BadgeFlipCard.kt`, `BadgeComponents.kt`
- **Steps:** on the card back, show the IUCN status from G-B4 as a kid-friendly chip:
  - CR: "Critically endangered — very few left" / "Lubhang nanganganib"
  - EN: "Endangered" / "Nanganganib"
  - VU: "Vulnerable" / "Bulnerable"
  - NT/LC: "Doing OK" / "Ligtas pa"

  Also show "Only found in the Philippines!" / "Sa Pilipinas lang matatagpuan!" when `endemic` is true. Each chip has a TalkBack description.

---

### Phase C: New earning model, the Ranger Trail (per GD1–GD4; requires CR-T2.1 merged)

#### G-C1: Database v14 for the Ranger Trail
- **Files:** `core-database/.../Entities.kt`, `Daos.kt`, `MaxinesDatabase.kt`, `Migrations.kt`, `src/androidTest/.../MigrationTest.kt`, and the new schema `14.json` (exported by the build)
- **New tables:**
  - `ranger_trail_state(childId TEXT PK, baselineStars INTEGER NOT NULL, picksGranted INTEGER NOT NULL, updatedAt INTEGER NOT NULL)`
  - `sticker_offers(id TEXT PK /* "$childId:$offerIndex" */, childId TEXT NOT NULL, offerIndex INTEGER NOT NULL, candidateIds TEXT NOT NULL /* "a|b|c" */, chosenBadgeId TEXT, createdAt INTEGER NOT NULL, chosenAt INTEGER)`, with an index on `(childId, chosenBadgeId)`
  - `sticker_field_notes(id TEXT PK /* "$childId:$badgeId:$note" */, childId TEXT NOT NULL, badgeId TEXT NOT NULL, note TEXT NOT NULL /* FACT_CHECK|FED|PHOTO */, completedAt INTEGER NOT NULL)`, with an index on `(childId, badgeId)`
- **New nullable columns** on `collected_badges`:
  - `source TEXT` (`TRAIL`, `MILESTONE`, `CAREGIVER`, `LEGACY_VIDEO_TIME`)
  - `caregiverNote TEXT`
- **Migration 13→14:**
  1. Create the tables.
  2. `ALTER TABLE collected_badges ADD COLUMN source TEXT`, then `ADD COLUMN caregiverNote TEXT`.
  3. `UPDATE collected_badges SET source = CASE WHEN earnedDate='parent_awarded' THEN 'CAREGIVER' ELSE 'LEGACY_VIDEO_TIME' END`.
  4. `UPDATE collected_badges SET earnedDate = date(earnedAtEpochMillis/1000,'unixepoch','localtime') WHERE earnedDate='parent_awarded'`. Guard against `earnedAtEpochMillis = 0` by falling back to the date of the migration.
  5. Apply the G-B2 id rename if it is shipping.
  6. **Do not** create `ranger_trail_state` rows in SQL. G-C2 creates them lazily, so the baseline is the star total at first use.
- **Tests:** a migration test from 13 to 14 seeded with a caregiver-awarded and a video-earned sticker. Assert the `source` values, that the date is ISO, and that no rows were lost.

#### G-C2: Ranger Trail policy and writer
- **Files:**
  - new `feature-rewards/.../RangerTrailPolicy.kt` (pure functions)
  - new `RangerTrailWriter.kt`
  - `VideoLibraryViewModel.kt`
  - `AssessmentArenaViewModel.kt`
  - `DailyQuestManager.kt` (home phrase)
  - `VideoWatchRewardPolicy.kt` (to retire)
- **Policy (pure, unit-tested):**
  ```kotlin
  object RangerTrailPolicy {
      const val STARS_PER_STICKER = 15
      fun picksEarned(totalStars: Int, baselineStars: Int): Int =
          ((totalStars - baselineStars).coerceAtLeast(0)) / STARS_PER_STICKER
      fun progress(totalStars: Int, baselineStars: Int): Float =
          ((totalStars - baselineStars).coerceAtLeast(0) % STARS_PER_STICKER) / STARS_PER_STICKER.toFloat()
      fun starsToNext(totalStars: Int, baselineStars: Int): Int =
          STARS_PER_STICKER - ((totalStars - baselineStars).coerceAtLeast(0) % STARS_PER_STICKER)
  }
  ```
- **Writer:** `suspend fun afterStarsGranted(childId)` is called **inside the same transaction** as every star grant (video pass, Arena pass, home phrase). It:
  1. Loads or creates `ranger_trail_state`. On create, `baselineStars = currentTotalStars - (stars granted in this transaction)`, which means the welcome pick from GD4 is handled separately in G-C6.
  2. Computes `picksEarned`. While `picksGranted < picksEarned`, it creates the next `sticker_offers` row with `offerIndex = picksGranted` (G-C3 picks the candidates) and increments `picksGranted`.
  3. Never creates an offer when no unearned animals remain. It sets a "collection complete" flag instead.
- **Remove** the 30-minute sticker logic from `VideoLibraryViewModel` (~451–476). Keep `VideoWatchRewardPolicy` only if the parent dashboard still shows watch time, renamed `WatchTimeStats`.
- **Tests:**
  - Policy: (0,0) gives 0 picks; (15,0) gives 1; (44,14) gives 2; the baseline is respected; negative values clamp.
  - Writer: a video pass from 10★ to 15★ creates exactly 1 offer. Replaying the same pass creates none (`claimFirstPassingAssessment` already blocks it). Two quick passes create 2 offers with distinct indexes.

#### G-C3: Choosing the 3 offered animals
- **File:** a new `StickerOfferPicker.kt` (pure)
- **Rules:**
  1. Candidates are unearned, non-milestone animals that are not already in an open (unchosen) offer.
  2. Prefer animals whose habitat is already unlocked in the sanctuary, so they appear right away. Use the sanctuary piece → habitat mapping.
  3. At least 1 of the 3 should come from the biome she is closest to completing, to support biome goals.
  4. The rest should come from different biomes, for variety.
  5. It is deterministic: seed with `sha256("$childId:$offerIndex")`, so restarting the app or reopening the offer shows the **same 3** (no reroll farming).
  6. If fewer than 3 are available, offer what's left. If only 1 is left, skip the choice screen and reveal it.
- **Tests:**
  - Same inputs give the same output.
  - No candidate is ever an earned sticker.
  - The biome-completion rule holds.
  - Fewer than 3 available is handled.

#### G-C4: The "Pick your new animal friend" screen
- **Files:** new `feature-rewards/.../StickerPickScreen.kt` and its ViewModel, `MaxinesNavGraph.kt` (new route `stickerPick/{childId}`), the Home entry point
- **UX:**
  1. Milo says: "Your Ranger Trail is full! Who should join the sanctuary?" / "Puno na ang iyong Ranger Trail! Sino ang sasali sa santuwaryo?"
  2. Show 3 large cards (at least 48dp targets; the card itself is about 200dp tall). Each card shows the art (or the placeholder), the Filipino and English names, a one-line teaser (`where_en`), and a 🔊 read-aloud button.
  3. Tap a card to see a confirmation, "Choose Tamaraw?". On Yes, the choice is written in a transaction: set `chosenBadgeId` and `chosenAt`, insert `collected_badges` with `source='TRAIL'`, and use a deterministic id.
  4. Then `BadgeRevealScreen` (G-A1) plays, then the Field Guide opens on that card.
  5. The "Surprise me!" link picks one of the 3 using the same seed.
  6. There is no timer. She can leave and come back later. An open offer shows as a glowing "New friend waiting!" badge on the Home Trail card.
- **Tests:**
  - A VM test: choosing writes exactly one sticker, and choosing twice has no extra effect.
  - The offer persists across a ViewModel rebuild.
  - A Compose test: the 3 cards display and are tappable.

#### G-C5: Ranger Trail card on Home and in the quiz result
- **Files:** `SecondaryCards.kt` (replace the G-A2 card), `PlayroomHomeViewModel.kt`, `VideoLibraryScreen.kt`, `AssessmentArenaScreen.kt`
- **Content:**
  - A trail of 15 star slots, filled to `progress × 15`, with the text "3 more ⭐ to your next animal friend!"
  - If an offer is open: the button "Pick your animal!"
  - In the quiz-result dialogs: "+5 ⭐ — your trail is now 12/15".
  - Copy is informational, naming what she did: "You passed *Paghahambing ng Bilang* (comparing numbers)!"
- **Test:** a Compose test at 12/15 shows the text and 12 filled slots.

#### G-C6: Welcome pick and milestone stickers
- **Files:** `RangerTrailWriter.kt`, `BadgeAwarder.kt` (reuse `recordFirstLessonCompletion` logic, renamed `recordMilestone`)
- **Steps:**
  1. **Welcome pick (GD4):** on first creation of `ranger_trail_state` for an existing child, create one free offer (`offerIndex = 0`, picks granted 1) with Milo's line "Welcome to the Ranger Trail! Here's a friend to start."
  2. Wire `milestone_first_steps` to the **first-ever quiz pass**, video or Arena. It is idempotent: `source='MILESTONE'`.
  3. *(Optional, GD9)* Add 3 more milestone entries to the catalog: "First Arena pack", "First Filipino video passed", and "10 Ranger Days". They need art, or the G-B6 placeholder. These are badges in the `milestone` biome and never go into the animal pool.
- **Tests:** the first pass awards First Steps exactly once, and the welcome offer is created exactly once.

#### G-C7: Caregiver gifts with a reason
- **Files:** `ParentDashboardScreen.kt` (`awardSticker` ~344–371)
- **Steps:**
  1. The award dialog asks for a short reason, with presets: "Helped at home", "Read a book", "Was kind", plus free text up to 60 characters.
  2. Save `source='CAREGIVER'`, `caregiverNote`, and an ISO `earnedDate`.
  3. The child's card back shows "A gift from your family: 'Read a book' 💛". Use a drawn heart icon, not the emoji.
  4. Revoke asks for confirmation, and is only allowed for `source='CAREGIVER'`. Trail stickers she chose herself can't be revoked from the UI; to correct a mistake, the caregiver uses a separate "undo last change" within 10 minutes.
- **Test:** an award stores the note and source, and revoking a TRAIL sticker is refused.

#### G-C8: Biome completion celebration (GD9)
- **Files:** `WildlifeFieldGuideScreen.kt` (biome headers ~145), `LivingSanctuaryScreen.kt`, a new `BiomeRewards.kt`
- **Steps:**
  1. When the last animal in a biome is collected (checked in the same transaction as the sticker insert), insert a `collected_badges` row for a hidden `biome_complete_<biome>` milestone. This gives idempotency without a new table.
  2. Play one celebration: "You completed River Guardians!"
  3. Unlock a cosmetic **Milo outfit** for that biome: a ranger hat for forest, binoculars for sky, a snorkel for coral, and so on. Show it on Milo in the sanctuary and on the home header. She can pick which outfit Milo wears.
  4. Show a biome banner in the sanctuary.
- **Tests:** completing a biome creates the milestone exactly once, and the outfit appears as selectable.

---

### Phase D: Using earned stickers (learning-based uses)

Each use below turns a sticker into a reason to learn something real about the animal. None of them consume the sticker.

#### G-D1: Field Notes and Expert cards
- **Files:** `BadgeFlipCard.kt`, `BadgeComponents.kt`, new `FieldNotesRepository.kt` (writes `sticker_field_notes`), `WildlifeFieldGuideScreen.kt`
- **The 3 Field Notes per animal:**
  1. **Fact Check 🔍:** after the card has been open for at least 5 seconds (so she has seen it), a "Fact Check" button asks the single `fact_check` question from G-B4.
     - A correct answer writes `FACT_CHECK`.
     - A wrong answer shows the explanation and points back to the card ("Look at the card again!"). She can try again after re-reading, with the options shuffled.
     - There is no penalty, and no stars (this keeps understanding the goal instead of farming).
  2. **Fed right 🍃:** the first correct feeding in the sanctuary (G-B5) writes `FED`.
  3. **Photographed 📷:** saving a journal photo of this animal (G-D3) writes `PHOTO`.
- **Expert card:** when all 3 notes are done, the card gets a gold frame and "Expert" ribbon, plus a one-time small celebration. Expert count feeds Ranger Rank (G-D2).
- **The card front** shows 3 small icons (empty or filled) so she can see what's left.
- **Tests:**
  - The repository is idempotent: two FACT_CHECK writes give 1 row.
  - The Expert state appears only with all 3.
  - The Fact Check appears only for owned stickers.

#### G-D2: Ranger Rank
- **Files:** new `RangerRankPolicy.kt` (pure), `HomeHeader.kt`, `WildlifeFieldGuideScreen.kt`
- **Steps:**
  1. Compute the rank from the Expert count and completed biomes using the §4.4 table.
  2. Show the rank title and a small badge in the home header and at the top of the Field Guide.
  3. When the rank goes up, play a one-time celebration. Store "last celebrated rank" in DataStore so it only plays once.
- **Tests:** a policy table test for each threshold, and the celebration flag is idempotent.

#### G-D3: Ranger Journal photographs her own animals
- **Files:** `feature-ranger-journal/.../PolaroidCameraScreen.kt`, `JournalModels.kt`, `JournalArtwork.kt`, `RangerJournalViewModel.kt`, `JournalStore.kt`
- **Steps:**
  1. Replace the 4 fixed scenes (tarsier, eagle, tamaraw, pawikan) with a picker of **her collected animals**, grouped by biome. Keep the 4 scenes as "Practice shots" if she has no stickers yet.
  2. The polaroid composes the animal's art over its habitat background, from the sanctuary scene assets.
  3. **Optional caption (GD6):** a sentence starter in the current UI language, for example:
     - "Ang ___ ay nakatira sa ___." (The ___ lives in ___.)
     - "My favorite thing about the ___ is ___."

     Both blanks are pre-filled with chips she can tap, such as habitat and diet from the data, or she can type. This gives writing practice and addresses the "production objectives never assessed" gap (issue #77). A caption is **never required**.
  4. Saving a photo writes the `PHOTO` field note (G-D1).
  5. The journal entry stores `badgeId` (add a nullable field to the JSON model and keep old entries readable). **Requires CR-T3.6** (journal corruption safety) first.
- **Tests:**
  - The picker lists only owned animals.
  - Saving creates an entry with `badgeId` plus the field note.
  - Old entries without `badgeId` still decode.

#### G-D4: Habitat matching when a new animal moves in
- **Files:** `LivingSanctuaryScreen.kt`, `LivingSanctuaryViewModel.kt`, `SanctuarySceneEngine.kt`
- **Steps:**
  1. A newly collected animal appears at the sanctuary gate with "Where does the Tamaraw live?". She drags or taps it onto one of 2–3 unlocked habitat zones.
  2. The correct zone (`habitat_zone` from G-B4) settles it there with a short fact line. A wrong zone gets a gentle hint ("Tamaraws like grassy mountain meadows!") and she tries again.
  3. Placement is stored so it only happens once per animal. Reuse `sticker_field_notes` with note `HOMED`, which is not part of Expert, so you avoid a new table.
  4. If the right habitat isn't unlocked yet, the animal waits at the gate with "Finish a daily quest to build its home!". This links quests to animals.
- **Tests:** correct placement writes `HOMED` once, wrong placement writes nothing, and the locked-habitat message shows.

#### G-D5: Animal Review pack (retrieval practice from her own collection)
- **Files:** `AssessmentArenaViewModel.kt` and its pack loading, a new `AnimalReviewPackBuilder.kt`
- **Steps:**
  1. Once she owns at least 10 animals, an "Animal Review" card appears in the Arena. It builds a 5-question pack from the `fact_check` items of animals she owns **and has already Fact-Checked**, so she has seen every answer before.
  2. Options are shuffled per attempt (CR-T2.1).
  3. Rewards: +5 ⭐ the first time per 7-day window. This is spaced retrieval, but it can't be farmed. Use a deterministic id `animal-review:$childId:$isoWeek`.
  4. Science-tag it, so it counts as Science on the parent dashboard (CR-T7.1).
- **Tests:** the builder uses only owned and fact-checked animals, the reward is idempotent per week, and the card is hidden under 10 animals.

#### G-D6: Bilingual reading with the cards
- **Files:** `BadgeFlipCard.kt`
- **Steps:**
  1. Add an EN/FIL toggle on every card (the sanctuary dialog already has one).
  2. Add read-aloud with TTS, following the companion plan's rules: never use an English voice for Filipino text, and show a message when no voice is available (CR-T6.2).
  3. The **Filipino side is the default** when the child's `filipinoProficiency` is at least DEVELOPING. Otherwise the default is English with a "Basahin sa Filipino" (read in Filipino) button.

#### G-D7: Printable sticker sheet for the caregiver (GD5)
- **Files:** a new `feature-parent/.../StickerSheetExporter.kt`, and a parent dashboard button
- **Steps:**
  1. Behind the caregiver PIN, generate an A4 PDF with `android.graphics.pdf.PdfDocument`: a 4×5 grid of her earned stickers (art, Filipino and English names, a short fact) and her name. The name is optional and defaults to off.
  2. Include only art whose licence allows printing. Add `printable: true|false` to `badge_photos.json` / G-B4, and default to the app's own storybook art. Photo credits go on the footer.
  3. Share through the existing caregiver-gated share flow (CR-T4.2), and save to the cache `exports/` directory.
  4. Add a parent tip: "Print on sticker paper and let Maxine add them to a real notebook when she earns them!" This brings the reward into family life, away from the screen.
- **Tests:** generating a PDF for 3 stickers gives a file with 1 page and no crash, and non-printable art is skipped.

#### G-D8: Conversation cards (relatedness, optional)
- **Steps:**
  1. On each Expert card, a "Talk with your family" prompt: "Ask a grown-up: have you ever seen a ___?" / "Tanungin ang nakatatanda: nakakita ka na ba ng ___?" (Ask an adult: have you ever seen a ___?)
  2. The parent dashboard shows "Maxine recently learned about: Tamaraw, Kagwang" so the caregiver can start the conversation.
- **Test:** the dashboard list shows the last 3 Expert or new animals.

#### G-D9: Her animals visit the playground (later, optional)
- After the mini-game clock fix (CR-T3.4), let native games use a collected animal as a cosmetic character. For example, in Tarsier Canopy she can play as any collected forest animal.
- This is purely cosmetic and gives no extra rewards.
- It is a nice use of stickers but lower priority. Do it only after Phases A–D are done.

---

### Phase E: Economy hygiene

#### G-E1: Tokens have a steady source and a real sink
- **Files:** `DailyQuestRewardWriter.kt`, `TreatShop.kt`
- **Steps:**
  1. Grant +3 tokens on daily quest completion, in the existing transaction with the deterministic id `daily-quest:$childId:$dayKey:tokens`.
  2. Grow `TreatShopCatalog` from 3 to about 12 cosmetic decorations (6–20 tokens), each with a sanctuary anchor (G-A4).
  3. Show the price, what she owns, and "You can buy this in 2 more quest days".
  4. Keep everything cosmetic, with no perks.
- **Test:** a quest completion gives +3 once, and the shop shows the new items.

#### G-E2: After the 12th sanctuary piece
- **File:** `DailyQuestRewardWriter.kt` (`nextPieceId` null branch ~110–130)
- **Steps:** when no piece is left, give +2 bonus tokens and show "Your sanctuary is complete! Ranger Day bonus" instead of nothing.
- **Test:** the 13th quest completion grants the bonus once.

#### G-E3: Cap the playground
- This is CR-T3.7 (D3 in the companion plan). It is listed here because the reward loop's balance depends on it.

#### G-E4: Remove dead reward code and copy
- Remove from the code:
  - `ACTIVITY_PAW` writers and readers outside the unrouted lesson code (`ActivityRewardWriter.kt` if unused)
  - `LessonRewardPolicy.kt` if unused
  - the weekly-expedition UI copy
- Delete `RewardsViewModel` / `RewardsScreen` (`RewardsManager.kt` ~63–150), which shows hardcoded "3 badges" and uses random UUIDs.
- Coordinate with CR-T8.1.

#### G-E5: Parent view of motivation
- **File:** `ParentDashboardScreen.kt`
- **Steps:** add a "Rewards" section showing:
  - stickers this week, and how they came (trail, gift, milestone)
  - open offers waiting
  - Expert cards
  - first-try pass rate, from CR-T7.1
  - tokens earned and spent
- **Why:** the caregiver can see whether rewards follow real learning.

---

## 6. Suggested PR order

| PR | Tasks | Depends on |
|---|---|---|
| 1 | G-A1, G-A3, G-A6 | — (shows rewards that are already earned) |
| 2 | G-A4, G-A9, G-A5 | — |
| 3 | G-A7, G-A8, G-A10 | CR-T2.3 |
| 4 | G-B1, G-B2 (text only), G-B6, G-B7 | GD7 approval |
| 5 | G-B4, G-B3, G-B5 | PR 4, GD7 |
| 6 | G-C1 (DB v14, incl. the G-B2 rename) | CR Phase 5 migration work, if in flight |
| 7 | G-C2, G-C3, G-C5, G-A2 replaced | CR-T2.1, CR-T2.2, GD1–GD3 |
| 8 | G-C4, G-C6 | PR 7, GD4 |
| 9 | G-C7, G-C8 | PR 8, GD9 |
| 10 | G-D1, G-D2, G-D6 | PR 5, PR 8 |
| 11 | G-D3, G-D4 | CR-T3.6, PR 10, GD6 |
| 12 | G-D5, G-D7, G-D8 | PR 10, GD5 |
| 13 | G-E1, G-E2, G-E4, G-E5 | — |
| later | G-D9 | CR-T3.4 |

After PR 8, run a real session on the tablet with Maxine:

- She passes 3 quizzes and sees the trail fill.
- She picks an animal and the reveal plays.
- She finds it in the Field Guide and in the sanctuary.

Note what she says and where she hesitates. Adjust `STARS_PER_STICKER` and the copy before Phase D.

---

## 7. How to know it's working (observe, don't maximise engagement)

Success means more *learning*, not more screen time. A caregiver checks these monthly on the parent dashboard and in conversation:

- **First-try quiz pass rate is stable or rising.** If it falls while stickers rise, rewards are being gamed. Tighten CR-T2.1, or raise `STARS_PER_STICKER`.
- **Fact Checks passed** and **Expert cards** grow, which means she is reading the animal cards.
- **Daily time stays within the family's limit.** The day-pass cap is in place (G-E3).
- **She can tell a grown-up a fact** about a recently collected animal (G-D8). This is the real test.
- **She chooses learning without being prompted** sometimes. Ask her: "What do you like doing in Maxine's World?"
- **Warning signs:**
  - She rushes videos to fill the trail. Check the quiz pass rate.
  - She is upset when she can't get a sticker. Rewards may be too central, so soften the copy and make sure no loss messages exist.
  - She ignores Field Notes. They may be too hard or hidden, so test the UX.

## 8. Definition of done

- Every live currency has one sentence and one purpose. No reward is invisible, promised without being given, or always zero.
- Stickers come from quiz understanding (the Ranger Trail), with visible progress, a choice of 3, a reveal and a celebration.
- Each sticker can be used for learning:
  - read it in both languages
  - pass its Fact Check
  - feed it correctly
  - place it in its habitat
  - photograph and caption it
  - reach Expert status
- Completing biomes and ranks gives cosmetic rewards. Caregivers can gift stickers with a reason and print a sheet.
- All 62 animal facts, Filipino names, diets and art labels are approved as true. There are no duplicate species, no crocodile stand-ins, and no "real photo" label on drawings.
- `docs/gamification-mechanics.md` matches the code.
