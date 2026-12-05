package com.maxinesworld.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredatabase.DatabaseCorruptionGuard
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WP2: a confirmed corruption must show the recovery screen instead of the
 * child UI, and the progress file must be left byte-for-byte in place.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseRecoveryStartupTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dbFile get() = context.getDatabasePath(DatabaseCorruptionGuard.DB_NAME)

    @After
    fun clearFlag() {
        runBlocking { DatabaseCorruptionGuard.clearRecoveryFlag(context) }
    }

    @Test
    fun confirmedCorruptionShowsRecoveryAndKeepsTheFile() {
        val before = if (dbFile.exists()) dbFile.readBytes().contentHashCode() else null
        runBlocking { DatabaseCorruptionGuard.markRecoveryRequiredForTest(context) }

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.onNodeWithText(
                "Something went wrong with Maxine's saved progress",
                substring = true,
            ).assertIsDisplayed()
        }

        val after = if (dbFile.exists()) dbFile.readBytes().contentHashCode() else null
        assert(before == after) { "the recovery screen must not touch the database file" }
    }

    @Test
    fun aHealthyInstallStillReachesTheChildUi() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.onNodeWithText(
                "Something went wrong with Maxine's saved progress",
                substring = true,
            ).assertDoesNotExist()
        }
    }
}