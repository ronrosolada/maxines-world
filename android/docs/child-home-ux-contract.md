# Child-home UX contract

This contract defines the child-facing information hierarchy and the stable
semantics hooks for the Playroom home. It is intentionally independent of
visual styling so layout and illustration work can evolve without breaking
child navigation, accessibility, or UI regression coverage.

## Information hierarchy

The home presents information in this order:

1. **Today action** — Today’s Quest is the single primary action. It tells the
   child what to do now and exposes one Start/Continue action.
2. **Concrete progress** — Quest progress is shown as a count (for example,
   `2 of 3`) and the reward preview remains visible before completion. The
   child-visible learning-day streak pill in the fixed header explains
   `N days learning` (or its zero state) separately from the Quest paw-row
   count and opens the Ranger days explanation dialog on tap.
3. **Subject destinations** — The six canonical subject cards are stable
   destinations. Each card has a formal label, a playful label, a progress
   state, and an availability/lock state.
4. **Collection** — Wildlife Stickers / the Field Guide is a child-facing
   destination for earned collection progress.
5. **Parent gate** — Parents is a separate protected destination and must remain
   clearly announced as the parent entry point; the destination itself owns the
   PIN or other gate.

Home navigation is a bottom bar at Compact/Medium widths and a left rail at Wide
width. At Wide width it exposes Home (selected), Collection, Sanctuary and
Parents; at Compact/Medium the bottom bar keeps Home, Collection and Parents and
the Sanctuary is reached from the quest card and Collection screen. Tags:
`home_collection`, `home_sanctuary`, `home_parents`, `home_nav_selected`.

## Stable semantics tags

These tags are an interaction contract. Keep the values unchanged when
refactoring the home layout:

| Tag | Required target |
| --- | --- |
| `home_today_quest` | Today’s Quest card and its primary action region |
| `home_streak` | Learning-day streak header pill (`N days learning`, or its zero-state copy; omitted on Loading/Error) |
| `home_subject_<id>` | Subject card, where `<id>` is the stable subject ID (for example `home_subject_mathematics`) |
| `home_collection` | Collection item in home navigation |
| `home_sanctuary` | Sanctuary item in home navigation (Wide rail) |
| `home_parents` | Parent-gate item in home navigation |
| `home_nav_selected` | The currently selected home-navigation destination |

Subject IDs are the canonical IDs: `mathematics`, `english`, `science`,
`filipino`, `makabansa`, and `gmrc`.

## Semantics requirements

- Today’s Quest exposes exactly one primary Start/Continue action for the
  current quest state.
- Every subject card announces its stable formal/playful label and exposes a
  `stateDescription` for `Not started`, percentage progress, or `Complete`.
- The selected navigation destination exposes `selected = true` and announces
  its label (currently `Home`).
- Collection and Parents retain click actions and stable tags at compact,
  medium, and wide width classes.
- The contract is exercised at font scales `1.0` and `1.3`; increased text must
  not remove or hide the essential navigation targets.

## Responsive coverage

The connected contract test exercises the home at representative widths for
all three required classes:

- Compact: `360dp`
- Medium: `840dp`
- Wide: `1100dp`

The test uses a fixed-width composition so the width-class logic is exercised
without changing production behavior or device configuration.

### Responsive layout thresholds (DESIGN.md §9)

For non-wide layouts (width `< 1100dp`, or Wide with `fontScale >= 1.3`):

- **Fixed header & body-only scroll:** `PlayroomHeader` (brand, `home_streak`
  pill on Content state, balance chips, greeting, optional keepsakes/offline
  chip) stays fixed above the vertically scrolling body (Today’s Quest through
  Wildlife Stickers and Sanctuary preview), with `PlayroomBottomNav` fixed
  below.
- **Assessment Arena + Quick Bits row:**
  - **Medium (`840–1099dp`) and `fontScale < 1.3`:** Equal-width 2-column row
    with `16dp` gap below Today’s Quest. At `840dp` minus `64dp` outer padding
    (`32dp × 2`) and `16dp` gap, each card is `380dp` wide (`348dp` inner
    width; `~208dp` text column after the `48dp` icon tile, `14dp` spacing, and
    `~78dp` trailing action), fitting `"Assessment Arena"` (`~145dp`) and
    `"Quick Bits" + "60 videos"` (`~161dp`) without clipping while subtitles
    wrap naturally.
  - **Narrow (`600–839dp`), Compact (`< 600dp`), or `fontScale >= 1.3`:**
    Stacked full-width (`12dp` gap). At `fontScale = 1.3`, 17sp titles expand
    to `~188–205dp` and trailing actions grow to `~80dp`, leaving `< 190dp` in
    a two-up split at `840dp`; stacking prevents clipping or cramped wrapping.
- **Subject grid columns:**
  - `fontScale < 1.3`: 3 columns at Medium (`840–1099dp`; `~250.7dp` per card
    at `840dp` with compact `68dp` illustration), 2 columns at Narrow
    (`600–839dp`; `262dp` per card at `600dp`, `322dp` at `720dp`), 1 column at
    Compact (`< 600dp`).
  - `fontScale >= 1.3`: 2 columns at `>= 720dp`, 1 column below `720dp` (so
    `600dp` at `1.3×` never splits `"Mathematics"` mid-word).
  - `fontScale >= 1.8`: 1 column at all widths.
- **Text wrapping:** All non-wide text containers wrap with `heightIn(min = …)`
  and no fixed heights or ellipsis on full-copy labels.
