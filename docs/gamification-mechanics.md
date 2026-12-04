# Gamification mechanics

Source of truth for the child-facing reward loop **as shipped on `main`**. If this file and the code disagree, the code wins — fix the file in the same PR.

`Learn → get an immediate, specific response → grow Milo's sanctuary → choose what to collect → take a bounded break`

Learning is the purpose. Rewards never gate curriculum, punish mistakes, or change what a child can learn. The old text-lesson loop is **retired** (see the end of this file).

## Currencies and collectibles

| Thing | Granted by | Spendable? | Child-facing meaning |
| --- | --- | --- | --- |
| `STAR` | First pass of a video assessment (+5), Arena pack result, confirmed home-phrase practice (+1) | No | "Learning stars" — a record of passing something |
| `COIN` (compatibility name; UI says **tokens**) | Arena pack result; mini-game results | Yes, Treat Shop only | Sanctuary tokens for cosmetic treats |
| Animal badge / sticker | Each 30 minutes of **passed** video (see below) | No | An animal friend that joins the Field Guide; never spent |
| Sanctuary piece | Daily Quest at 3/3 | No | A permanent piece of Milo's sanctuary |
| Reward-break entitlement | Daily Quest at 3/3 | One 5-minute window | A bounded play session |
| Playground day-pass | Daily Quest at 3/3 | One per child per local day | Re-enterable playground until midnight |
| Cosmetic decoration | Treat Shop purchase (tokens) | No resale | Decorates Milo's home; no gameplay effect |

A star or token is a **receipt**, not a score. Nothing is deducted for a wrong answer, a retry, or a missed day.

## Video assessments: the live learning loop

The app is video-first. A video counts only when its assessment is **passed at 80% or higher** (`VideoWatchRewardPolicy.MINIMUM_PASSING_QUIZ_SCORE = 0.80f`).

On the first pass of a video, one transaction:

1. claims the first-pass flag on `video_watch_ledger` (the sole reward gate);
2. writes a `STAR` grant of **5** with the deterministic id `video-assessment:{childId}:{mediaId}:STAR`;
3. adds the video's official duration to the child's accredited seconds;
4. if the new total crosses one or more 30-minute boundaries, awards one still-locked animal badge per boundary (catalog order, milestones excluded), and returns their ids so the reveal screen shows exactly what was inserted.

Rules that follow from that:

- **Every 30 minutes of passed video = one animal** (`SECONDS_PER_STICKER = 1800`). Partial minutes carry over; nothing is rounded away.
- Watching without passing does not accrue anything and does not award an animal.
- Replaying a passed video does not farm stars, animals, or watch time (`claimFirstPassingAssessment` returns 0 after the first claim).
- The Field Guide shows the next still-locked wildlife animal, the minutes remaining under this exact policy, and a progress bar. Milestones are never proposed as "next animal".
- Badge insertion is `insertIgnoring` with `{childId}_{badgeId}` ids; a duplicate cannot mint a second copy.
- Video cards state the rule inline: pass the quiz at 80% for the watch time to count.

The 30-minute rule rewards *evidence of understanding*; it is not a screen-time timer. The open design tension (fewer, better-earned animals) is tracked in the gamification plan, not silently changed in code.

## Assessment Arena

An Arena pack run produces a pack-defined star and token result. Both rows commit in **one Room transaction** (`RoomTransactionRunner`) with deterministic ids:

```text
assessment-arena:{childId}:{packId}:STAR
assessment-arena:{childId}:{packId}:COIN
```

Retaking a passed pack is reward-free. A crash between the two inserts can no longer leave a star without its token.

## Daily Quest

The quest set has three assigned targets per child per local day. Targets may be video assessments, Arena packs, or a BEGINNER home-phrase card (`home-phrase:{cardId}`).

A target counts only with evidence:

- a passed video (`video_watch_ledger.quizPassed = 1`);
- a passed Arena pack (`assessment_arena_passed:` reward metadata);
- a recorded home-phrase practice row.

At 3/3, one reconciliation transaction creates:

- one `SANCTUARY_PIECE` grant, id `daily-quest:{childId}:{dayKey}:sanctuary-piece`;
- one 5-minute `CREATED` reward-break entitlement, id `reward-break:{childId}:{dayKey}`;
- one playground receipt, id `{childId}:{dayKey}`, valid until local midnight;
- the idempotent `daily_quest_completions` rows.

1/3 and 2/3 grant none of these. The child home reconciles on refresh, so a process death cannot strand a legitimate 3/3.

### Home-phrase practice

Completing a home-phrase card inserts a completion row and **one** `STAR` with id `home-phrase-star:{childId}:{dayKey}:{questId}`. It is idempotent per child/day/card. Completion requires a **grown-up hold-to-confirm** button (1.5 s with a visible fill); a quick tap never records practice. The whole mission card is non-tappable while a home phrase is pending, and TalkBack exposes an explicit Confirm action.

### Ranger days

The home header shows **Ranger days**, not a streak: the set of distinct weekdays (Monday → today) with a Daily Quest completion. Seven paws; a missed day simply stays unfilled, and no copy says "lost" or "broken". It reads `daily_quest_completions.dayKey`, the table the live loop actually writes.

## Sanctuary

`SanctuaryCatalog` is a deterministic list of **13** pieces. Each 3/3 Daily Quest awards the next piece in catalog order. The Playroom shows the earned count, the next piece, and collected pieces.

The Sanctuary Workshop sells **cosmetics only**. Owning a decoration cannot change lesson, video, or quest rewards. Owned decorations appear on a shelf in Milo's sanctuary, and newly acquired ones are named once in Milo's message.

## Playground day-pass

At 3/3 the playground unlocks for the rest of the local calendar day.

- Entry calls `RewardBreakDao.reactivateForDayPass(...)`: `ACTIVE`, `startedAt = now`, `remaining = 5 min`, `consumedAt` cleared.
- `RewardBreakViewModel.consume()` keeps the entitlement `ACTIVE` while the day-pass holds.
- `saveResult()` accepts results through the day-pass path and relies on the idempotency key to stop farming.
- `PlayroomHomeViewModel` observes `playground_unlock_receipts`, so the quest card flips to “Open Playground” without a restart.
- Midnight (`LocalDate.now(ZoneId.systemDefault())`) expires the pass.

A day pass buys at most **three 5-minute sessions** (`MAX_DAY_PASS_SESSIONS`). The count is claimed atomically on the per-day entitlement row, and a still-running window resumes without spending another session. A fourth entry shows the child-facing message “Tapos na ang laro ngayon — balik bukas!” (that's all the play for today).

## Mini-games and keepsakes

A valid mini-game result is persisted once by idempotency key. In the same transaction:

- `pawTokensEarned` becomes a `COIN` grant with a stable source key;
- `collectibleId` becomes an idempotent inventory item.

Duplicate results cannot mint duplicate tokens or collectibles. Known keepsake ids are resolved by `MiniGameCollectibles`; an unrecognised id still renders with a readable, title-cased name so a new mini-game's prize never vanishes from the keepsake shelf.

## Treat Shop

Prices are in tokens (`COIN`). Purchases are inventory rows and cosmetics only. There is no randomness, no limited-time pressure, and no way to convert a treat back into currency.

## God mode (parent preview)

Parent Dashboard → God mode opens a **30-minute preview**, stored as `enabled_until_<childId>` (epoch millis). It expires automatically; a legacy permanent boolean is ignored and cleared.

While active:

- Playground, all stickers, and sanctuary rewards are **projected** in the UI;
- the Playroom shows “Preview mode — ends in N min”;
- no reward row, completion, badge, inventory item, currency, or entitlement is written.

`GodModeManager` is the only switch, and all screens derive from the same `GodModeState`, so they cannot disagree.

## Retired rules (do not implement, do not document as live)

The old text-lesson path is unrouted. These rules remain only in the compatibility repository and are not part of the child loop:

- “1 star + 1 token for every first lesson completion, regardless of accuracy”;
- accuracy bonuses of +1 star at 80% and +1 star at 95%;
- +1 token at 80% accuracy;
- `ACTIVITY_PAW` grants per activity step;
- weekly expedition stickers.

Retries still cannot farm anything in the retired path because its grants were deterministic; that property does not make the rules live.

## Principles this loop follows

1. Reward evidence of understanding, never taps or raw screen time.
2. Say what she did (“You passed the tarsier video!”), not only “+5”.
3. Keep progress visible: the next animal and the exact minutes remaining.
4. Stickers are kept, never spent; collecting is the reward.
5. No streak that punishes a missed day; Ranger days only fill.
6. No loot boxes, countdown FOMO, leaderboards, or “you lost”.
7. Replaying passed content earns nothing.
8. Cosmetics never alter learning rewards.
9. Every durable grant has a deterministic id and is safe to retry.

## Verification invariants

Automated tests cover:

- first-pass video grant (+5 stars) at low and high scores, and no grant on replay;
- one animal per 30-minute boundary, including multiple boundaries in one pass;
- badge-insert races (`insertIgnoring` returning -1) never report a sticker that was not inserted;
- next-animal selection, policy remainder, milestone exclusion, all-collected;
- Arena star+token atomicity and retake idempotency;
- Daily Quest at 1/3, 2/3, 3/3, including evidence filtering;
- home-phrase star idempotency;
- day-pass activation, re-entry, midnight expiry, and result idempotency;
- Ranger-day counting across a missed day;
- Treat Shop cosmetics and keepsake fallback names;
- god-mode expiry at the deadline and T+31 minutes, and that it writes no rewards;
- offline/restart reconciliation;
- TalkBack labels, large text, and reduced-motion behaviour.

A video watched and passed just after midnight still credits **yesterday's** unfinished quest set: the pass must be timestamped today, the quest must belong to yesterday's incomplete set, and the normal reconciler pays that day's rewards.
