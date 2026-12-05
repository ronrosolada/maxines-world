# Android UI, child UX and Compose audit

Static review of `af4bf3c4` on `docs/sol-audit-2026-12-02`, for ages 5–9 on a tablet and a PIN-protected parent area. Read the app manifest, `MainActivity`, application/DI and navigation wiring, mini-game and reward-break routes; design-system theme, colors and window handling; Playroom/Quest and Sanctuary screens; video library, Quick Bits and offline player; Treat Shop; Ranger Journal and camera; parent auth screens/state; and Cat Cafe, Kitten Match, Pawprint Parkour and Tarsier Canopy screens and state. Cross-checked `HANDOFF.md`, `docs/audits/MAXINES_ADVERSARIAL_AUDIT.md`, `docs/sol-ui-design-review-2026-08-30.md`, `android/docs/design.md`, `android/docs/visual-accessibility.md` and `android/docs/child-home-ux-contract.md`. The prior audit owns the existing parent-PIN findings; the closed WebView networking issue and the previous visual-hierarchy critiques are not re-filed here. No Gradle, build, emulator or device checks were run; effects below are inferred from the cited code paths, not presented as runtime reproductions.

### F-01 [P1] A child can hand off the entire Ranger Journal without parent authorization

- **Evidence:** `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt:258–267` renders `RangerJournalScreen(childId = childId, ...)` directly. `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalScreen.kt:117–130,226–231` uses `TextButton(onClick = onShare)`, exports `entries = state.entries`, then calls `putExtra(Intent.EXTRA_TEXT, markdown)` and `context.startActivity(Intent.createChooser(send, shareTitle))`. `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalExporter.kt:29–37` includes the date and `entry.caption` for each entry.
- **Impact:** The child's Share button opens system share targets outside the app and can pass every journal note and timestamp to the selected app. It is an explicit handoff, not automatic upload; no parent authorization or entry selection precedes it.
- **Fix:** Put export in authenticated Parent mode. Preview the payload there, default to selected entries, and make inclusion of captions explicit. Leave viewing and capture available to the child.
- **Effort:** M. **Change risk:** medium.

### F-02 [P1] Reward expiry removes native gameplay before the finish-and-save flow

- **Evidence:** `android/app/src/main/java/com/maxinesworld/app/RewardBreakViewModel.kt:354–358` handles expiry with `consumeIfOwned(...)` and `unavailable("This reward break has finished.")`. `android/app/src/main/java/com/maxinesworld/app/RewardHubScreen.kt:82–95` replaces game `content(current.remainingMillis)` with `RewardBreakUnavailable` in that state. `android/game-pawprint-parkour/src/main/java/com/maxinesworld/gamepawprintparkour/PawprintParkourScreen.kt:41,65` waits for `ui.breakExpired&&ui.game.phase!=ParkourPhase.RUNNING` and then `delay(1200);onExit(viewModel.result())`, while promising “Finish this trail, then Milo will return to the village.” The route saves only inside `onExit` (`android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt:622–636`: `scope.launch { sessionViewModel.saveResult(...) }`).
- **Impact:** If the route's deadline arrives during a trail or its delayed exit, the route can replace the game, cancel the screen's exit effect and skip its result save. With a round still running, the advertised finish-the-trail behavior cannot occur once the guard removes the screen.
- **Fix:** Give the route one deadline and an explicit finalizing state. On expiry, either finalize the current score immediately or implement a bounded finish-current-round grace period; persist once before replacing the game. Test expiry in play, during the delayed exit, and while backgrounded.
- **Effort:** M. **Change risk:** high.

### F-03 [P1] The camera exits before its journal save completes

- **Evidence:** `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/PolaroidCameraScreen.kt:210–222` calls `viewModel.addEntry(...)` and then `onBack()` for both Save and Skip. `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/RangerJournalViewModel.kt:42–59` writes `store.add(entry)` inside `viewModelScope.launch`; `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/JournalStore.kt:42–48` uses the suspending `rangerJournalDataStore.edit`. The camera uses the default ViewModel owner (`RangerJournalScreen.kt:76–80`, `return viewModel(factory = ...)` in `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/`), and `android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt:280–287` supplies `onBack = { navController.popBackStack() }`.
- **Impact:** The camera returns regardless of whether the entry was committed. If the write is still pending when the destination ViewModel clears, its coroutine can be cancelled and the new entry never appears; the child is not shown a save error. This is an unconfirmed write of a new entry, not evidence of deletion of saved entries.
- **Fix:** Expose saving/saved/error state. Disable repeat submits while saving, pop only after the store acknowledges success, and keep the caption available for retry on failure. Test with a deliberately suspended store.
- **Effort:** S. **Change risk:** low.

### F-04 [P2] Playback is tied to composition disposal, not to the app leaving the foreground

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:78–89,449–459` sets `repeatMode = Player.REPEAT_MODE_ONE`, starts with `player.playWhenReady = true`, and calls `stop()`/`release()` in `onDispose`. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/VideoStep.kt:182–207` similarly sets `playWhenReady = true` and releases on disposal; its player listener only handles `Player.STATE_ENDED`.
- **Impact:** Pressing Android Home does not necessarily dispose Compose content. The app does not explicitly pause retained players on backgrounding, so audible playback can continue while the child is outside the screen, subject to system audio-focus behavior. Quick Bits is configured to repeat.
- **Fix:** Pause on lifecycle stop and release when the destination is destroyed. Resume only if that player was playing before stop and the same item is still active. Verify Home/return and screen lock/unlock separately from navigating Back.
- **Effort:** S. **Change risk:** medium.

### F-05 [P2] One tap permanently spends earned workshop tokens

- **Evidence:** `android/feature-rewards/src/main/java/com/maxinesworld/featurerewards/TreatShopScreen.kt:108–114,208–219` wires `onPurchase = { item -> viewModel.purchase(childId, item) }` directly to `Button(onClick = onPurchase)` labeled `"Get it"`, with cost rendered only as adjacent text. `android/feature-rewards/src/main/java/com/maxinesworld/featurerewards/TreatShop.kt:92–112` inserts inventory and records `amount = -item.cost` in the transaction.
- **Impact:** A child exploring the shop can spend an earned balance on an unintended decoration with one tap. These are in-app tokens, not real money.
- **Fix:** Label the first action “Use N tokens” and show a simple item-and-price confirmation with an obvious Keep my tokens action; retain atomic, duplicate-safe purchase handling.
- **Effort:** S. **Change risk:** low.

### F-06 [P2] Quick Bits and the journal camera place controls in system-bar areas

- **Evidence:** `android/app/src/main/java/com/maxinesworld/app/MainActivity.kt:34–45` calls `enableEdgeToEdge()` and hosts navigation in `Surface(modifier = Modifier.fillMaxSize(), ...)`. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:151–179` places Back at `Alignment.TopCenter` with only `.padding(top = 16.dp, ...)`. `android/feature-ranger-journal/src/main/java/com/maxinesworld/featurerangerjournal/PolaroidCameraScreen.kt:120,139–160,181–189` places the shutter panel at `Alignment.BottomCenter` with `.padding(vertical = 12.dp)` and Back at `Alignment.TopStart` with `.padding(16.dp)`, without applying safe insets to those controls.
- **Impact:** On windows whose status, navigation or cutout insets exceed those fixed margins, part of a touch target can sit in system UI. Back and capture become harder to hit, especially on compact landscape or three-button navigation.
- **Fix:** Preserve full-bleed artwork/video but apply `WindowInsets.safeDrawing` to interactive overlays, and test the Back and shutter hit bounds in portrait/landscape under both navigation modes.
- **Effort:** S. **Change risk:** low.

### F-07 [P2] Today’s Quest exposes two primary actions for the same destination

- **Evidence:** `android/feature-child-home/src/main/java/com/maxinesworld/featurechildhome/TodayQuestCard.kt:129–141,382–388` applies `.clickable(role = Role.Button, onClickLabel = "Open today's mission", onClick = { onQuestAction(quest.buttonAction) })` to the whole card and renders `MaxinesPrimaryButton(onClick = { onQuestAction(quest.buttonAction) }, text = buttonText, ...)` inside it. The current contract says “exactly one primary Start/Continue action” (`android/docs/child-home-ux-contract.md:50–51`, Semantics requirements).
- **Impact:** The summary surface is an unlabeled-in-visual-UI tap target even outside the Start/Continue button. The parent card and inner CTA advertise the same action as separate accessibility controls. This is an interaction-contract defect, distinct from the prior report about visual prominence.
- **Fix:** Keep the container and progress descriptive rather than clickable; retain one CTA and the intentional per-target actions. Assert one primary action in the unmerged semantics tree and check TalkBack traversal.
- **Effort:** S. **Change risk:** low.

### F-08 [P2] Quick Bits reports network failures as an empty category or provides no playback recovery

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsViewModel.kt:101–107` stores `error = e.message ?: "Failed to load Quick Bits catalog."`. `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:96–125` only checks `state.isLoading` in its empty branch, then shows `"No Quick Bits available in this category."` and `onSelectCategory("all")`. For an uncached clip, `QuickBitsScreen.kt:449–459,478–491` uses `Uri.parse(itemUi.item.videoUrl)`, marks `isPlaying = true` immediately after `prepare()`, and disables the `PlayerView` controller via `useController = false`, without a player error callback in that flow.
- **Impact:** An offline child can be offered a category change that does not retry a failed catalog. A clip whose LAN stream fails has no explicit in-app playback-error message or retry action, even though the UI has already marked it playing.
- **Fix:** Render catalog error and Retry separately from a real empty result. Drive playing/buffering/error UI from actual player callbacks; for unreachable uncached clips, show a short offline explanation and a retry or locally saved alternative.
- **Effort:** M. **Change risk:** medium.

### F-09 [P2] Pager thumbnail loads have no explicit I/O or bitmap bounds

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:493–507` creates one page-local `remember(itemUi.item.thumbnailUrl)` value and calls `withContext(Dispatchers.IO) { ... java.net.URL(url).openStream().use(BitmapFactory::decodeStream) ... }` for inactive pages. This path specifies no timeout, response-size cap, decode sampling or screen-level bitmap cache.
- **Impact:** Returning to an inactive page after its composition was disposed can fetch and decode the same thumbnail again. A slow connection can tie up an I/O worker, and bitmap allocation follows the source dimensions rather than the display size. No frame-time or memory regression was measured.
- **Fix:** Use a shared image loader with a timeout-bearing client, request cancellation, byte/pixel bounds, display-sized decode and bounded memory cache. Show a bundled placeholder when offline.
- **Effort:** M. **Change risk:** low.

### F-10 [P2] Quick Bits category labels fail normal-text contrast

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:585–603` pairs `"animals" -> Coral`, `"science" -> SkyBlue`, `"math" -> SuccessGreen` and the `SunshineGold` fallback with `color = White` at `fontSize = 11.sp`. `android/core-design-system/src/main/java/com/maxinesworld/coredesignsystem/theme/Color.kt:7–17` defines Coral `0xFFF47C6B`, SkyBlue `0xFF3C9DDB`, SuccessGreen `0xFF2F9E62`, SunshineGold `0xFFF5B82E` and White `0xFFFFFFFF`. Calculated contrast is 2.64:1, 2.98:1, 3.39:1 and 1.78:1, respectively, below 4.5:1 for normal text.
- **Impact:** Category labels are harder for early readers and children with low vision to identify; bright ambient light on a tablet makes weak contrast more noticeable.
- **Fix:** Use verified dark text tokens on these category fills and add a palette-pair contrast assertion for every category, including the fallback.
- **Effort:** S. **Change risk:** low.

### F-11 [P2] Sanctuary petting is gesture-only despite spoken instructions

- **Evidence:** `android/feature-child-home/src/main/java/com/maxinesworld/featurechildhome/LivingSanctuaryScreen.kt:147–151` says “Tap to talk or gently swipe over his head to pet him,” wires `.clickable(onClick = onTap)`, and calls `onPet()` only from `pointerInput(Unit) { detectDragGestures(onDragEnd = { if (drag > 28f) onPet(); ... }) }`.
- **Impact:** TalkBack and switch users get a tap action for talking but no semantic action to pet Milo. TalkBack normally reserves a one-finger swipe for focus traversal rather than passing it through as a drag.
- **Fix:** Add a localized `CustomAccessibilityAction` for “Pet Milo” invoking the same callback, or provide a visible large Pet Milo button. Keep swiping as a shortcut, not the only way to pet.
- **Effort:** S. **Change risk:** low.

### F-12 [P3] Quick Bits hard-codes the displayed count and bulk storage estimate

- **Evidence:** `android/feature-lesson-player/src/main/java/com/maxinesworld/featurelessonplayer/QuickBitsScreen.kt:202–211` displays `"${state.items.size.coerceAtLeast(60)} Shorts"`; `QuickBitsScreen.kt:357–360,416–426` calculates catalog/downloaded storage but labels the action `"Download All (253 MB)"` regardless of remaining bytes.
- **Impact:** The count is at least 60 even for an empty or smaller catalog, and the CTA can overstate or understate the space needed when some clips are already downloaded or the catalog changes.
- **Fix:** Display the loaded count and format the size of only the pending items using the same state shown in the manager.
- **Effort:** S. **Change risk:** low.

## Open questions

1. Should a five-minute break save immediately on expiry, or may a child finish the current round within a bounded grace period? Is that rule the same for day-pass and one-shot sessions?
2. Should journal export be disabled by default, and should an authorized parent be able to omit captions and dates independently?
3. Which compact-landscape, large-text, TalkBack and switch-access configurations are release gates beyond the existing Playroom width tests?
