# Maxine's World

An Android-first educational app for Grade 3 learners.  
Offline-first, curriculum-aligned, animal-village themed.

## Project Goal

Create **Maxine's World** for Maxine, an eight-year-old girl who loves animals.
The app should aid her studies with factual, age-appropriate educational
content while making learning engaging and fun through animal guides, clear
activities, and encouraging feedback.

Every product, content, and design decision should serve that goal: learning
comes first, facts must be trustworthy, and delight should help Maxine stay
curious rather than distract from understanding.

## Tech Stack
- Kotlin + Jetpack Compose + Material 3
- Room + DataStore
- Hilt DI
- Modular architecture (19 Gradle modules)
- Bundled HTML reward-break games with CSP-isolated WebViews

## Content Architecture Evolution
- **Legacy Text Lessons (removed):** The old hand-authored text-lesson archive was removed in 2026-12; the bundled `android/app/src/main/assets/content-pack/month-01/` JSON is the single source and was already drifting from that copy. Git history retains the archive.
- **Active Video-First Lessons:** Video lessons streamed/cached from the homelab Caddy hub with real-time Whisper subtitle sync and post-watch video quizzes (`android/app/src/main/assets/content-pack/media-assessments.json`).
- **Active Assessment Arena:** Multi-curriculum quiz packs (`android/app/src/main/assets/assessment-packs/`) covering Philippine DepEd, Singapore MOE, and US standards.

## Project Structure
```
android/
├── app/                          # Application shell
├── core-model/                   # Domain models
├── core-network/                 # Optional trusted-LAN media catalog/downloads
├── core-database/                # Room database
├── core-design-system/           # Theme and shared composables
├── core-content/                 # JSON lesson loader
├── feature-auth/                 # Parent PIN + child profile
├── feature-child-home/           # Playroom home screen
├── feature-lesson-player/        # Lesson activity player
├── feature-parent/               # Parent dashboard
├── feature-ranger-journal/       # Ranger journal collection
├── feature-rewards/              # Stars, coins, badges
├── engine-assessment/            # Scoring and thresholds
├── engine-mastery/               # Mastery state machine
├── engine-minigame/              # Reward-break entitlement engine
├── game-cat-cafe/                # Native cat-cafe reward game
├── game-pawprint-parkour/        # Native pawprint parkour game
├── game-kitten-match/            # Native kitten-match reward game
└── game-tarsier-canopy/          # Native tarsier canopy reward game
```

## Build
```bash
cd android
./gradlew assembleDebug
```

The release is offline-first: lessons and reward-break games are bundled, with
optional media available from the trusted home LAN. It must pass both the
educator-content gate and the bundled mini-game isolation gate:

```bash
./gradlew check assembleRelease
python3 android/tools/content_quality_audit.py --check
python3 android/tools/dedupe_lesson_titles.py --check
```

The release manifest intentionally includes `android.permission.INTERNET` for
the optional LAN media path. Cleartext traffic is restricted to the configured
home-LAN media host; no cloud content sync or telemetry is included.

Release signing is configured through the user-level
`~/.gradle/maxines-world-signing.properties` file; signing secrets are never
stored in this repository.

Pushing a `v*` tag runs the release gate (`.github/workflows/release-gate.yml`).
It refuses to certify the tag unless every playable lesson is educator-approved,
unit tests and lint pass, every content gate passes, CI already concluded green
on the same commit, and the versionCode is higher than the previous tag. The
gate uploads the verified unsigned APK as an artifact. After that run is green,
`tools/release-local.sh vX.Y.Z` is the only supported sign-and-publish path. It
refuses a dirty tree, a HEAD that is not the tag commit, a missing or failed
gate run, a missing or mismatched signer certificate, and a versionCode that is
not newer than the served APK. It builds the signed APK from the tagged commit,
stages it under `releases/vX.Y.Z/` on the content server, atomically repoints
the OTA symlinks for both served URLs, verifies their SHA-256, and prints the
release record (tag, source SHA, gate run, certificate, APK SHA-256).

## Independent educator review

The bundled Grade 3 lesson pack has a dedicated handoff for independent LLM or
human curriculum review:

- [Educator content review brief](docs/educator-content-review-brief.md)
- [Current state and handoff](HANDOFF.md)

The brief names the exact review baseline, lesson counts, non-destructive audit
commands, educator rubric, high-risk patterns, and required findings format.
Approval metadata and passing structural tests are not substitutes for factual,
pedagogical, language, and safety review.

An approval is bound to the exact bytes a reviewer approved. Each released lesson
has an entry in `android/app/src/main/assets/content-pack/review-manifest.json`
recording the reviewer, the review time, and the SHA-256 of the lesson file.
`tools/mark_lessons_reviewed.py` writes that manifest (dry run by default; `--write`
to apply; `--backfill` records existing approvals without touching lesson content).
Editing an approved lesson invalidates its hash and fails `:app:verifyPlayableContent`
until a human re-reviews the content and re-runs the tool — a passing build is never
evidence that new curriculum was reviewed.

## Optional video lessons

The current personal-use preview catalog contains 237 workbook-selected videos
across Filipino, Makabansa, Mathematics, English, GMRC, and Science. It keeps
core lessons offline-first while offering verified LAN downloads, subject tags,
episode ordering, and five-question memory checks with a 4/5 pass threshold.
See the complete [playlist replacement and release documentation](docs/video-playlist-replacement-2026-08-20.md)
and the [optional media contract](android/docs/optional-video-media.md).

## Architecture
See [docs/01-architecture-decisions.md](docs/01-architecture-decisions.md)  
See [docs/02-milestones-and-risks.md](docs/02-milestones-and-risks.md)

## License
- **Code:** All rights reserved, see [LICENSE](LICENSE)
- **Content (lessons, art, design):** CC BY-NC 4.0, see [CONTENT-LICENSE](CONTENT-LICENSE)
- **Attribution & provenance:** see [NOTICE](NOTICE)
- Fonts (Baloo 2, Nunito): SIL Open Font License
