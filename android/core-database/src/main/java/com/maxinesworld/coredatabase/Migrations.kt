package com.maxinesworld.coredatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * All Room migrations for MaxinesDatabase, in one place so both the app
 * (DatabaseModule) and instrumented migration tests can use them.
 */
object MaxinesMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `reward_break_entitlements` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `dailyQuestCompletionId` TEXT NOT NULL, `durationMillis` INTEGER NOT NULL, `remainingMillis` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `startedAtEpochMillis` INTEGER, `consumedAtEpochMillis` INTEGER, `state` TEXT NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reward_break_entitlements_dailyQuestCompletionId` ON `reward_break_entitlements` (`dailyQuestCompletionId`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `mini_game_results` (`sessionId` TEXT NOT NULL, `idempotencyKey` TEXT NOT NULL, `rewardBreakId` TEXT NOT NULL, `childId` TEXT NOT NULL, `gameId` TEXT NOT NULL, `startedAtEpochMillis` INTEGER NOT NULL, `endedAtEpochMillis` INTEGER NOT NULL, `roundsCompleted` INTEGER NOT NULL, `successfulActions` INTEGER NOT NULL, `pawTokensEarned` INTEGER NOT NULL, `collectibleId` TEXT, PRIMARY KEY(`sessionId`))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mini_game_results_idempotencyKey` ON `mini_game_results` (`idempotencyKey`)")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `daily_challenges` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `challengeDate` TEXT NOT NULL, `englishCompleted` INTEGER NOT NULL, `filipinoCompleted` INTEGER NOT NULL, `mathematicsCompleted` INTEGER NOT NULL, `scienceCompleted` INTEGER NOT NULL, `makabansaCompleted` INTEGER NOT NULL, `allCompleted` INTEGER NOT NULL, `badgeAwarded` INTEGER NOT NULL, `awardedBadgeId` TEXT, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_challenges_childId_challengeDate` ON `daily_challenges` (`childId`, `challengeDate`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `collected_badges` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `badgeId` TEXT NOT NULL, `biome` TEXT NOT NULL, `earnedDate` TEXT NOT NULL, `earnedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_collected_badges_childId` ON `collected_badges` (`childId`)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_collected_badges_badgeId` ON `collected_badges` (`badgeId`)")
        }
    }

    val MIGRATION_3_7 = object : Migration(3, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            fixCollectedBadgesIndices(db)
            createV6Tables(db)
            createV4Tables(db)
        }
    }

    val MIGRATION_4_7 = object : Migration(4, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            fixCollectedBadgesIndices(db)
            createV6Tables(db)
            normalizeLedgerIndices(db)
            createV4Tables(db)
        }
    }

    /**
     * Legacy installs that stopped at v5 before the 4→7 lineage existed. Without this path
     * Room finds no route from 5 to the current version and the app cannot open its database.
     */
    val MIGRATION_5_7 = object : Migration(5, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            rebaseLegacyLedgerTables(db)
            fixCollectedBadgesIndices(db)
            createV6Tables(db)
            normalizeLedgerIndices(db)
            createV4Tables(db)
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            rebaseLegacyLedgerTables(db)
            fixCollectedBadgesIndices(db)
            normalizeLedgerIndices(db)
            createV4Tables(db)
        }
    }

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `wildlife_expeditions` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `weekKey` TEXT NOT NULL, `completedLessonIds` TEXT NOT NULL, `subjectKeys` TEXT NOT NULL, `badgeAwarded` INTEGER NOT NULL, `awardedBadgeId` TEXT, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wildlife_expeditions_childId_weekKey` ON `wildlife_expeditions` (`childId`, `weekKey`)")
        }
    }

    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `lesson_completions` ADD COLUMN `passedOnFirstAttempt` INTEGER NOT NULL DEFAULT 1")
        }
    }

    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `video_watch_ledger` (
                    `id` TEXT NOT NULL,
                    `childId` TEXT NOT NULL,
                    `mediaId` TEXT NOT NULL,
                    `subjectId` TEXT NOT NULL,
                    `accreditedSeconds` INTEGER NOT NULL,
                    `quizPassed` INTEGER NOT NULL,
                    `bestQuizScore` REAL NOT NULL,
                    `firstPassedAtEpochMillis` INTEGER,
                    `lastWatchedAtEpochMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_video_watch_ledger_childId_mediaId` ON `video_watch_ledger` (`childId`, `mediaId`)"
            )
        }
    }

    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // Canonicalize video-quiz star rewards: the writer used type "STARS"
            // (plural) which the balance queries (type "STAR") never read, silently
            // hiding earned stars. Rewrite existing rows so previously-earned stars
            // become visible; new awards use the canonical "STAR" type.
            db.execSQL("UPDATE `rewards` SET `type` = 'STAR' WHERE `type` = 'STARS'")
        }
    }

    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            val cursor = db.query("PRAGMA table_info(`child_profiles`)")
            var hasColumn = false
            while (cursor.moveToNext()) {
                val nameIndex = cursor.getColumnIndex("name")
                if (nameIndex >= 0 && cursor.getString(nameIndex) == "filipinoProficiency") {
                    hasColumn = true
                    break
                }
            }
            cursor.close()

            if (!hasColumn) {
                db.execSQL(
                    "ALTER TABLE `child_profiles` ADD COLUMN `filipinoProficiency` TEXT NOT NULL DEFAULT 'BEGINNER'"
                )
            }
        }
    }

    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_events_childId_timestamp` ON `progress_events` (`childId`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_events_childId_skillId_timestamp` ON `progress_events` (`childId`, `skillId`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_progress_events_syncStatus` ON `progress_events` (`syncStatus`)")
        }
    }

    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // T3.7: existing entitlements start with zero day-pass sessions, so
            // an upgrade cannot grant retroactive play.
            db.execSQL("ALTER TABLE `reward_break_entitlements` ADD COLUMN `dayPassSessions` INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL_MIGRATIONS = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_7,
        MIGRATION_4_7,
        MIGRATION_5_7,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
    )

    /**
     * The earliest v5 lineage stored ledger columns in snake_case. `normalizeLedgerIndices`
     * assumes the camelCase names, so a real v5 install would crash on its first query.
     * Rebuild both tables with the canonical columns and copy the data across.
     */
    private fun rebaseLegacyLedgerTables(db: SupportSQLiteDatabase) {
        if (!hasColumn(db, "reward_ledger", "child_id")) return
        db.execSQL("DROP INDEX IF EXISTS `idx_reward_source`")
        db.execSQL("DROP INDEX IF EXISTS `idx_inventory_owner`")
        db.execSQL("ALTER TABLE `reward_ledger` RENAME TO `reward_ledger_legacy`")
        db.execSQL("CREATE TABLE IF NOT EXISTS `reward_ledger` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `amount` INTEGER NOT NULL, `sourceKey` TEXT NOT NULL, `occurredAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("INSERT INTO `reward_ledger` (`id`, `childId`, `amount`, `sourceKey`, `occurredAtEpochMillis`) SELECT `id`, `child_id`, `amount`, `source_key`, `created_at_epoch` FROM `reward_ledger_legacy`")
        db.execSQL("DROP TABLE `reward_ledger_legacy`")

        db.execSQL("ALTER TABLE `inventory` RENAME TO `inventory_legacy`")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inventory` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `acquiredAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("INSERT INTO `inventory` (`id`, `childId`, `itemId`, `acquiredAtEpochMillis`) SELECT `id`, `child_id`, `item_id`, `acquired_at_epoch` FROM `inventory_legacy`")
        db.execSQL("DROP TABLE `inventory_legacy`")
    }

    private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && cursor.getString(nameIndex) == column) return true
            }
        }
        return false
    }

    private fun fixCollectedBadgesIndices(db: SupportSQLiteDatabase) {
        db.execSQL("DROP INDEX IF EXISTS `index_collected_badges_badgeId`")
        db.execSQL("DROP INDEX IF EXISTS `index_collected_badges_childId`")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_collected_badges_childId_badgeId` ON `collected_badges` (`childId`, `badgeId`)")
    }

    private fun createV6Tables(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `lesson_completions` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `lessonId` TEXT NOT NULL, `attemptId` TEXT NOT NULL, `accuracy` REAL NOT NULL, `completedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_lesson_completions_childId_lessonId_attemptId` ON `lesson_completions` (`childId`, `lessonId`, `attemptId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `reward_ledger` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `amount` INTEGER NOT NULL, `sourceKey` TEXT NOT NULL, `occurredAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reward_ledger_childId` ON `reward_ledger` (`childId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reward_ledger_sourceKey` ON `reward_ledger` (`sourceKey`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `inventory` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `itemId` TEXT NOT NULL, `acquiredAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_childId_itemId` ON `inventory` (`childId`, `itemId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_quest_sets` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `dayKey` TEXT NOT NULL, `assignedQuestIds` TEXT NOT NULL, `assignedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_quest_sets_childId_dayKey` ON `daily_quest_sets` (`childId`, `dayKey`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_quest_completions` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `dayKey` TEXT NOT NULL, `questId` TEXT NOT NULL, `completionEventId` TEXT NOT NULL, `completedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_daily_quest_completions_childId_dayKey_questId` ON `daily_quest_completions` (`childId`, `dayKey`, `questId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `playground_unlock_receipts` (`id` TEXT NOT NULL, `childId` TEXT NOT NULL, `dayKey` TEXT NOT NULL, `sourceQuestSetHash` TEXT NOT NULL, `unlockedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_playground_unlock_receipts_childId_dayKey` ON `playground_unlock_receipts` (`childId`, `dayKey`)")
    }

    /**
     * Repairs the ledger indices written by the pre-4→7 lineage, which created
     * `idx_reward_source` / `idx_inventory_owner` and never created the reward_ledger childId
     * index. Room compares index definitions when it opens a database, so those installs fail
     * validation and crash on launch. Every name the schema has ever carried is dropped first —
     * a wrong definition hiding under a canonical name must be replaced, not skipped — then the
     * canonical three are created.
     */
    private fun normalizeLedgerIndices(db: SupportSQLiteDatabase) {
        for (name in listOf(
            "idx_reward_source",
            "idx_inventory_owner",
            "idx_dqs_child_day",
            "idx_dqc_child_day_quest",
            "idx_pur_child_day",
            "index_reward_ledger_childId",
            "index_reward_ledger_sourceKey",
            "index_inventory_childId_itemId",
        )) {
            db.execSQL("DROP INDEX IF EXISTS `$name`")
        }
        // Defensive only: the legacy schemas enforced these keys, so duplicates should not be
        // reachable. If a hand-edited database does carry one, keep the first row rather than
        // failing the migration at CREATE UNIQUE INDEX and bricking the upgrade.
        db.execSQL("DELETE FROM `reward_ledger` WHERE `rowid` NOT IN (SELECT MIN(`rowid`) FROM `reward_ledger` GROUP BY `sourceKey`)")
        db.execSQL("DELETE FROM `inventory` WHERE `rowid` NOT IN (SELECT MIN(`rowid`) FROM `inventory` GROUP BY `childId`, `itemId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reward_ledger_childId` ON `reward_ledger` (`childId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reward_ledger_sourceKey` ON `reward_ledger` (`sourceKey`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_inventory_childId_itemId` ON `inventory` (`childId`, `itemId`)")
    }

    private fun createV4Tables(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `content_packages` (`id` TEXT NOT NULL, `packageId` TEXT NOT NULL, `version` INTEGER NOT NULL, `source` TEXT NOT NULL, `state` TEXT NOT NULL, `rootPath` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `installedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_content_packages_packageId_version` ON `content_packages` (`packageId`, `version`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `active_content_package` (`packageId` TEXT NOT NULL, `version` INTEGER NOT NULL, `source` TEXT NOT NULL, `activatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`packageId`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `content_sync_runs` (`id` TEXT NOT NULL, `channel` TEXT NOT NULL, `state` TEXT NOT NULL, `catalogVersion` INTEGER, `packagesUpdated` INTEGER NOT NULL, `startedAtEpochMillis` INTEGER NOT NULL, `completedAtEpochMillis` INTEGER, `errorMessage` TEXT, PRIMARY KEY(`id`))")
    }
}
