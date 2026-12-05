# Upgrade rehearsal (WP9)

Before cutting a release tag, prove the **previously shipped** APK still works
as the starting point of the upgrade. A single-version schema test cannot see
this: the old app must create and keep its real database on the device before
the new APK is allowed to migrate it.

## Run the seeded upgrade check

This is the release gate: a real database created by the old APK must keep every
row when the candidate APK migrates it.

```bash
# Archive each shipped APK under releases/<version>/ so it stays downloadable.
curl -o ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    http://maxines.home/releases/v0.83.0/app-release.apk

# Candidate build: exact release identity from the clean worktree.
SHA=$(git rev-parse HEAD)
(cd android && ./gradlew :app:assembleRelease \
    -PallowUntaggedRelease=true \
    -PreleaseCandidateVersionCode=8400 \
    -PreleaseCandidateVersionName=0.84.0)

python3 android/tools/release_upgrade_check.py \
    --old ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    --new android/app/build/outputs/apk/release/app-release.apk \
    --serial emulator-5554 \
    --expect-version 14 --expect-version-name 0.84.0 --source-sha "$SHA" \
    --report ~/.hermes/cache/scratch/wp9/upgrade-check.json
```

The script:

1. requires a fresh disposable emulator (`ro.kernel.qemu=1`) with `adb root`,
   an empty app slot, and a candidate versionCode above the shipped one;
   physical devices are refused;
2. installs the shipped APK, finishes onboarding through the UI (six-digit PIN
   and one child), and seeds eight marker rows: a passed video quiz, a
   completed Arena pack, one phrase, one treat, reward ledger plus rewards,
   one badge, and one daily-quest completion;
3. snapshots every Room table and every persistent file with a SHA-256; media
   and journal bytes must stay identical, while other files need only survive;
4. installs the candidate with `adb install -r`, launches it, reboots the
   emulator, launches it again, then snapshots the same state;
5. fails unless the database lands on exactly `--expect-version`, every old
   row survives with all original columns (including NULLs and duplicate
   counts), a marker row is missing, media/journal bytes changed or a file was
   lost, the app process never starts, `MainActivity` is not resumed, or
   logcat shows a fatal exception or ANR. The candidate must carry the exact
   `--expect-version-name`; the SHA passed with `--source-sha` must be embedded
   or, for a suffix-free release identity, match a clean worktree HEAD.

Seeding is SQL, not feature UI walks: the archived APK is release-signed and
not debuggable, so the `run-as` recipe is unavailable, and the app exposes no
UI automation hooks for those flows. Onboarding and database creation are real
UI actions; the migration and schema are the shipped ones. The check therefore
proves row survival, not that those write paths themselves still work —
`release_smoke.py` covers Arena/Quick Bits UI and the instrumented suites cover
the write paths.

Exit `2` is a precondition failure (no fresh emulator, occupied app slot,
wrong APK, candidate not newer, source SHA mismatch); exit `1` is a rehearsal
failure. The report is deleted before the run and rewritten with an error
status on either failure, so a stale pass is never read as current. On failure,
leave the device and its database untouched for forensics.

## Launch-only smoke

For a quick check that a freshly installed archive starts at all:

```bash
python3 android/tools/upgrade_rehearsal.py \
    --apk ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    --expect-old-version 0.83.0 \
    --minutes 10
```

It cold-starts the old APK on a clean API 34 emulator, observes onboarding for
ten minutes, and fails on a fatal exception, ANR, native SQLite corruption,
crash/ANR dialog, process restart, missing foreground UI, or missing/empty
on-disk database. This launch leg is necessary but not sufficient — use the
seeded check above before a tag.

The archive is served from the same content host as the current APK; keep the
`.sha256` next to it. `v0.83.0` is archived at
`releases/v0.83.0/app-release.apk` (sha256
`8d818e3a61ad3189860bd3c28c2e1abdf0646cec4e0a4cc26c2a1a9edbbf71cf`).

## Part D decision: the app migrates itself

Maxine's World keeps its local database as the product record. A failed
migration is **not** repaired in place: `NonDeletingOpenHelperFactory` keeps
the corrupt file byte-for-byte, `DatabaseReadyGate` blocks entry, and the UI
asks a grown-up to update/export rather than silently recreating the database.
Therefore the upgrade path needs no separate export gate: the app performs
ordinary Room migrations, and the fail-closed gate is the safety net if a
migration cannot run. The rehearsal above plus `LegacyMigrationCoverageTest`
cover both halves of that promise.