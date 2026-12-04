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

# Candidate build (an untagged branch is allowed for a rehearsal build).
(cd android && ./gradlew :app:assembleRelease -PallowUntaggedRelease=true)

python3 android/tools/release_upgrade_check.py \
    --old ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    --new android/app/build/outputs/apk/release/app-release.apk \
    --serial emulator-5554 \
    --report ~/.hermes/cache/scratch/wp9/upgrade-check.json
```

The script:

1. requires a disposable emulator with `adb root` and a candidate versionCode
   above the shipped one; a physical device is refused unless
   `--i-am-on-a-disposable-device` is passed and it allows `adb root`;
2. installs the shipped APK on cleared data, finishes onboarding through the
   UI (six-digit PIN and one child), and seeds five feature rows: a passed
   video quiz, a completed Arena pack, one phrase, one treat, one reward entry;
3. snapshots every Room table plus the media file list;
4. installs the candidate with `adb install -r`, launches it, reboots the
   emulator, launches it again, then snapshots the same tables;
5. fails if the database version did not advance, any old row changed or
   disappeared, a marker row is absent, the media catalog is missing, the app
   process never starts, `MainActivity` is not resumed, or logcat shows a fatal
   exception or ANR.

Seeding is SQL, not five UI walks: the archived APK is release-signed and not
debuggable, so the `run-as` recipe is unavailable, and the app exposes no UI
automation hooks for those flows. Onboarding and database creation are real UI
actions; the migration and schema are the shipped ones. The check therefore
proves row survival, not that the five write paths themselves still work —
`release_smoke.py` covers Arena/Quick Bits UI and the instrumented suites cover
the write paths.

Exit `2` is a precondition failure (no emulator, wrong APK, candidate not
newer); exit `1` is a rehearsal failure. On failure, leave the device and its
database untouched for forensics.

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