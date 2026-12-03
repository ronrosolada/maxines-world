# Content Runtime Architecture

Maxine's World uses a decoupled architecture where the Android application is a stable learning runtime and educational content is authored in a dedicated repo, converted, and **bundled inside the APK** (no external content server).

## Two Systems

```
Content repo (ronrosolada/maxines-world-content)     Android Learning Runtime
        ↓ converted into the pack                            ↓ reads bundled assets
  Weekly packages, catalog v2                        Generic player + progress
  DepEd SLM source, assets                           Room persistence + rewards
```

Content pipeline (offline, deterministic):

```
maxines-world-content (authoring: 62 weekly packages)
        ↓ SLM source mirrored in app assets
ph-matatag/grade-3 (assets)
        ↓ tools/convert_slm_to_pack.py
content-pack/month-01/lessons/ (playable Month1Lesson format)
        ↓ APK build
Bundled assets → ActiveContentIndex (catalog v2) → LessonLoader
```

## Schema Version 1 (Frozen 2026-07-13)

| Property | Value |
|---|---|
| schemaVersion | 1 |
| Minimum app version | v0.9.x |
| Capabilities | ANIMATED_EXPLANATION_V1, MULTIPLE_CHOICE_V1, SORT_AND_CLASSIFY_V1, HOTSPOT_IMAGE_V1, MATCHING_PAIRS_V1, SEQUENCE_BUILDER_V1, INTERACTIVE_SPEC_V1, VIDEO_V1 |
| Assessment model | 5 items, 4/5 pass threshold |
| Activity model | Stable IDs; optional VIDEO steps are supplementary and never required for completion |
| Badge model | 5 subjects/day → 1 badge, 50 badges total |

## Package Lifecycle (bundled)

```
Author/review SLM source → convert to Month1Lesson → commit to assets →
APK build bundles the pack → release signed APK → install/upgrade replaces content atomically
```

## Content Updates

| Change type | What's needed |
|---|---|
| Fix a typo in a lesson | Regenerate pack + APK release |
| Add an illustration | APK release (asset bundled) |
| Change an assessment | APK release |
| New activity type | Android release first (add capability), then content in the pack |
| Database schema change | Android release with migration |
| Reward rule change | Android release only |

## Lesson server — RETIRED; optional media endpoint

The lesson content server remains retired. DreamNAS (maxines.home) is used only
as a read-only source for optional `VIDEO_V1` media assets. Core lessons never
require the network: the APK bundles the playable lesson pack, while the child
can skip a video if the media endpoint is unavailable. Media files are verified
against `media/catalog.json` before local playback.

Authoring lives in `ronrosolada/maxines-world-content`; lesson changes still
require an APK release. See `optional-video-media.md` for the media deployment
and integrity contract.
