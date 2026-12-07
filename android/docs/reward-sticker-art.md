# Approved endemic reward sticker art (T10s)

## Provenance and byte-exact approval

Source: Ron's prepared, gitignored `/home/ron/projects/maxines-world/.hermes/stickers-final` batch. Ron approved this exact batch as-is via Conduit on 2026-12-07; approval is recorded in Kanban `t_8347fb67` by the coordinating worker. Scope: stage all 200 WebPs, activate only the 61 exact catalog joins. No re-encoding, substitutions, aliases, catalog expansion or metadata changes. This records the supplied approval, not a new independent licensing assertion. Existing real-photo attribution and credits remain untouched.

- Source manifest: [`reward-sticker-source-manifest.csv`](reward-sticker-source-manifest.csv), SHA-256 `df83f765f9b6608d0e1eab1bd02cf3b2030407206823ed4ebcb53a9efcc2e586`.
- Batch SHA-256: `50956a74d1c0ba4d8f29f4478e3c8abd8cdb7406b465fa94c300a4e1b1fdb980`. Canonicalization: lexically sort the 200 `<sha256>  <stem>.webp` lines, join with LF, **no final LF**.
- Active-ID SHA-256: `abefa5fd2dee1261114b03858cbef72980e9eeb8a755d08b82a5b7cf11968ae1`. Canonicalization: sort the 61 exact IDs, join with LF, **no final LF** (this digest covers IDs, not checksum lines).
- Destination checksums: [`reward-sticker-art.sha256`](reward-sticker-art.sha256). From repository root: `sha256sum -c android/docs/reward-sticker-art.sha256`.
- All 200 decode as 256×256 RGBA WebP, alpha extrema 0/255, unique names/hashes, total **7,818,232 bytes**. Taxa: bird 101, mammal 36, reptile 26, amphibian 17, butterfly 13, fish 7.
- 63 catalog IDs = 61 active + 2 without approved art. 139 prepared-only files remain packaged inventory, not badges or locked slots. Separate `reward_sticker_` prefix avoids overwriting any of the 49 existing `animal_*` stems.

## Behavior and unchanged contracts

`RewardStickerArt.resourceFor` uses static feature-rewards `R.drawable` references only for the approved exact IDs. `BadgeArtwork` precedence: approved resource → existing dynamic `animal_<id>` → existing neutral Pets vector. `reptile_box_turtle` and `milestone_first_steps` retain the legacy/neutral path; unknown and prepared-only IDs do not activate art. Legacy Sanctuary/Home resolvers are untouched.

Shared consumers are the earned and next-silhouette slots in WildlifeFieldGuideScreen, BadgeCard, and BadgeFlipCard front (Collection detail/reveal). Their names, accessibility strings, locked/silhouette treatment, detail photo/back/credits, sort/eligibility and persistence are unchanged. No edits to those consumers are necessary.

Base commit: `d412ed200294f0c2980539247edf6ded7a43f04c`. Both protected JSON files are byte-identical to this base; recheck with `git diff --exit-code d412ed200294f0c2980539247edf6ded7a43f04c -- android/app/src/main/assets/badge_catalog.json android/app/src/main/assets/badge_photos.json`.

## Mapping (exact catalog IDs only)

| Catalog ID | Drawable |
|---|---|
| `amphibian_flat_headed_frog` | `reward_sticker_amphibian_flat_headed_frog` |
| `amphibian_luzon_narrow_mouthed_frog` | `reward_sticker_amphibian_luzon_narrow_mouthed_frog` |
| `amphibian_mindanao_fanged_frog` | `reward_sticker_amphibian_mindanao_fanged_frog` |
| `amphibian_mindoro_tree_frog` | `reward_sticker_amphibian_mindoro_tree_frog` |
| `amphibian_palawan_horned_frog` | `reward_sticker_amphibian_palawan_horned_frog` |
| `amphibian_wrinkled_ground_frog` | `reward_sticker_amphibian_wrinkled_ground_frog` |
| `bird_apo_myna` | `reward_sticker_bird_apo_myna` |
| `bird_black_hooded_coucal` | `reward_sticker_bird_black_hooded_coucal` |
| `bird_cebu_black_shama` | `reward_sticker_bird_cebu_black_shama` |
| `bird_cebu_flowerpecker` | `reward_sticker_bird_cebu_flowerpecker` |
| `bird_cockatoo` | `reward_sticker_bird_cockatoo` |
| `bird_duck` | `reward_sticker_bird_duck` |
| `bird_eagle` | `reward_sticker_bird_eagle` |
| `bird_eagle_owl` | `reward_sticker_bird_eagle_owl` |
| `bird_fairy_bluebird` | `reward_sticker_bird_fairy_bluebird` |
| `bird_flame_breasted_fruit_dove` | `reward_sticker_bird_flame_breasted_fruit_dove` |
| `bird_luzon_scops_owl` | `reward_sticker_bird_luzon_scops_owl` |
| `bird_luzon_water_redstart` | `reward_sticker_bird_luzon_water_redstart` |
| `bird_mindoro_bleeding_heart` | `reward_sticker_bird_mindoro_bleeding_heart` |
| `bird_negros_bleeding_heart` | `reward_sticker_bird_negros_bleeding_heart` |
| `bird_palawan_flycatcher` | `reward_sticker_bird_palawan_flycatcher` |
| `bird_palawan_tit` | `reward_sticker_bird_palawan_tit` |
| `bird_peacock_pheasant` | `reward_sticker_bird_peacock_pheasant` |
| `bird_philippine_creeper` | `reward_sticker_bird_philippine_creeper` |
| `bird_philippine_trogon` | `reward_sticker_bird_philippine_trogon` |
| `bird_rufous_hornbill` | `reward_sticker_bird_rufous_hornbill` |
| `bird_scarlet_collared_flowerpecker` | `reward_sticker_bird_scarlet_collared_flowerpecker` |
| `bird_sulu_hornbill` | `reward_sticker_bird_sulu_hornbill` |
| `bird_visayan_hornbill` | `reward_sticker_bird_visayan_hornbill` |
| `bird_whiskered_pitta` | `reward_sticker_bird_whiskered_pitta` |
| `butterfly_golden_birdwing` | `reward_sticker_butterfly_golden_birdwing` |
| `butterfly_luzon_peacock_swallowtail` | `reward_sticker_butterfly_luzon_peacock_swallowtail` |
| `fish_silver_therapon` | `reward_sticker_fish_silver_therapon` |
| `fish_sinarapan` | `reward_sticker_fish_sinarapan` |
| `fish_tawilis` | `reward_sticker_fish_tawilis` |
| `mammal_calamian_deer` | `reward_sticker_mammal_calamian_deer` |
| `mammal_dinagat_gymnure` | `reward_sticker_mammal_dinagat_gymnure` |
| `mammal_flying_fox` | `reward_sticker_mammal_flying_fox` |
| `mammal_mouse_deer` | `reward_sticker_mammal_mouse_deer` |
| `mammal_naked_backed_bat` | `reward_sticker_mammal_naked_backed_bat` |
| `mammal_negros_fruit_bat` | `reward_sticker_mammal_negros_fruit_bat` |
| `mammal_palawan_stink_badger` | `reward_sticker_mammal_palawan_stink_badger` |
| `mammal_panay_cloudrunner` | `reward_sticker_mammal_panay_cloudrunner` |
| `mammal_pangolin` | `reward_sticker_mammal_pangolin` |
| `mammal_philippine_warty_pig` | `reward_sticker_mammal_philippine_warty_pig` |
| `mammal_spotted_deer` | `reward_sticker_mammal_spotted_deer` |
| `mammal_tamaraw` | `reward_sticker_mammal_tamaraw` |
| `mammal_tarsier` | `reward_sticker_mammal_tarsier` |
| `mammal_tube_nosed_fruit_bat` | `reward_sticker_mammal_tube_nosed_fruit_bat` |
| `mammal_visayan_warty_pig` | `reward_sticker_mammal_visayan_warty_pig` |
| `reptile_cebu_small_worm_skink` | `reward_sticker_reptile_cebu_small_worm_skink` |
| `reptile_flying_lizard` | `reward_sticker_reptile_flying_lizard` |
| `reptile_forest_turtle` | `reward_sticker_reptile_forest_turtle` |
| `reptile_grays_monitor` | `reward_sticker_reptile_grays_monitor` |
| `reptile_panay_monitor` | `reward_sticker_reptile_panay_monitor` |
| `reptile_philippine_cobra` | `reward_sticker_reptile_philippine_cobra` |
| `reptile_philippine_crocodile` | `reward_sticker_reptile_philippine_crocodile` |
| `reptile_polillo_forest_dragon` | `reward_sticker_reptile_polillo_forest_dragon` |
| `reptile_sailfin_lizard` | `reward_sticker_reptile_sailfin_lizard` |
| `reptile_samar_cobra` | `reward_sticker_reptile_samar_cobra` |
| `reptile_sierra_madre_monitor` | `reward_sticker_reptile_sierra_madre_monitor` |

## Verification and size

- Red: known tarsier resource-name assertion failed against the original `animal_mammal_tarsier` resolver (2 tests, 1 expected failure).
- Green: default Gradle gate plus release smoke, bounded with `--no-parallel --max-workers=2`; 600 JVM tests, zero failures/errors. Initial unrestricted attempts exposed a transient lesson-player claim test failure and app test-worker OOM; bounded rerun passed without production changes for those failures.
- New `RewardStickerArtworkTest`: 4 instrumentation tests passed (including reduced-motion reveal) on emulator-5556 with airplane-mode setting enabled and Wi-Fi disabled. All 61 resource mappings decode on Android; earned/fallback accessibility and detail front render, locked BadgeCard art remains hidden.
- Both debug and release-smoke merged APK resource tables contain exactly the approved 200 `reward_sticker_*` names (SDK aapt2 dump resources); every source/destination checksum and Pillow decode passed.
- Size comparison against clean base `d412ed20` built with the same commands/toolchain:

| APK | Base bytes | Staged bytes | Delta bytes |
|---|---:|---:|---:|
| Debug | 60,275,341 | 68,176,984 | +7,901,643 |
| Release smoke | 36,060,832 | 43,928,776 | +7,867,944 |

Ron approved staging the full 7,818,232-byte pack (including prepared-only inventory); no active-only repack was substituted. Full app connected suite: **92 tests, 2 failures**, both `HomeWideVerticalBudgetTest` (`classCReference1280x720_allSixCardsClearTheTaskbar`: mathematics bottom 751.3333dp > taskbarTop 660dp; `classCDevice1158x725_allSixCardsClearTheTaskbar`: 755.0476dp > 665.3333dp). These are outside the art diff, but this is NOT an all-green connected gate. Follow-up triage: Kanban `t_93731fae`; merge must wait for baseline disposition or a passing rerun. The Rewards suite is run separately because Gradle stopped at the app failures.

Rollback: revert this one cohesive commit/PR; original animal resources and JSON remain intact. No tagging, signing, publishing, physical tablet operations or GitHub writes.
