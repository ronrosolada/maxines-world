# Sol audit — Maxine's World (2026-12-02)

Three independent review passes by `cx/gpt-6.2-sol` over the Android tree, plus a remediation plan
written from their findings. Each pass was read-only, cited `file:line`, and was told to skip items
already closed in `HANDOFF.md` and `docs/03-combined-audit.md`. Irene spot-verified the two P0s and
three P1s against the cited lines before this was committed.

**Measured baseline (same machine, same day):** `testDebugUnitTest` 487 tests / 0 failures ·
`lintDebug` 0 errors / 188 warnings · `:app:assembleDebug` OK, 57 MB · minSdk 26, targetSdk 35 ·
21 modules, ~45k lines of Kotlin.

## Reports

| File | Scope | P0 | P1 | P2 | P3 |
| --- | --- | --- | --- | --- | --- |
| [01-data-integrity.md](01-data-integrity.md) | Room, model, engine-activity/assessment/mastery/minigame, progress | 1 | 3 | 4 | 0 |
| [02-ui-ux-compose.md](02-ui-ux-compose.md) | app nav/DI, child-home, lesson-player, rewards, ranger-journal, auth UI, games | 0 | 3 | 8 | 1 |
| [03-security-content.md](03-security-content.md) | parent gate, network, content, sync, manifest, build/signing | 1 | 4 | 7 | 2 |

34 findings total. Two are P0:

- **`01/F-01`** — a stale sync pull can replace a just-claimed video pass (`REPLACE` on a
  read-merge-write), erasing the pass, its score and its credited watch time.
- **`03/F-01`** — the caregiver gate ships a shared factory PIN (`421988`) and recovers via an
  on-screen multiplication question, so the dashboard (God Mode, badge revocation, OTA handoff) is
  not actually protected.

## Plan

[PLAN.md](PLAN.md) — 6 phases, 23 tasks, each with refs, files, change, tests, acceptance criteria,
effort, risk and rollback. Phase order: protect recorded progress → caregiver authorization →
release identity → trusted media → learning decisions → daily-tablet interaction verification.

Four findings are deliberately deferred (reward-ledger transfer, incremental pull cursor, dormant ZIP
helper, bundled SVG file access) with the conditions that would reopen them.

## Status

Open. Nothing in this directory changes app code; it is the input to implementation.
