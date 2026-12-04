# Upgrade rehearsal (WP9)

Before cutting a release tag, prove the **previously shipped** APK still works
as the starting point of the upgrade. A single-version schema test cannot see
this: the old app must create and keep its real database on the device before
the new APK is allowed to migrate it.

This launch leg is necessary but not sufficient: it proves the old APK starts
and creates a database, not that seeded user data survives the candidate
upgrade. The seeded-data rehearsal (WP9 Part A) still has to run before a tag.

## Run

```bash
# Archive each shipped APK under releases/<version>/ so it stays downloadable.
curl -o ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    http://maxines.home/releases/v0.83.0/app-release.apk

python3 android/tools/upgrade_rehearsal.py \
    --apk ~/.hermes/cache/scratch/wp9/v0.83.0.apk \
    --expect-old-version 0.83.0 \
    --minutes 10
```

The script:

1. verifies the API 34 emulator and the installed version name;
2. installs the old APK on a clean device and launches it cold;
3. lets onboarding create the database, then observes for ten minutes;
4. fails on a fatal exception in the app process, an ANR, native SQLite
   corruption, a crash/ANR dialog, a process restart, a missing foreground UI,
   or a missing/empty on-disk database.

Exit `2` is a precondition failure (no emulator, wrong APK); exit `1` is a
rehearsal failure. On failure, leave the device and its database untouched for
forensics.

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