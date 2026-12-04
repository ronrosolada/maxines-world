package com.maxinesworld.featureparent

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredatabase.snapshot.ProgressSnapshotStore
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressRecoveryCardTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var database: MaxinesDatabase
    private lateinit var viewModel: ProgressRecoveryViewModel

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = ProgressRecoveryViewModel(ProgressSnapshotStore(database, context), context)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun cardOffersBothActionsWithCaregiverCopy() {
        compose.setContent { ProgressRecoveryCard(viewModel) }

        compose.onNodeWithText("Progress backup").assertIsDisplayed()
        compose.onNodeWithText(
            "Keep a copy of this tablet's progress, or move it to a replacement tablet."
        ).assertIsDisplayed()
        compose.onNodeWithText("Export").assertIsDisplayed()
        compose.onNodeWithText("Restore").assertIsDisplayed()
    }

    @Test
    fun confirmDialogWarnsBeforeReplacingAndCancelDismisses() {
        var confirmed = false
        var dismissed = false
        compose.setContent {
            RestoreConfirmDialog(onConfirm = { confirmed = true }, onDismiss = { dismissed = true })
        }

        compose.onNodeWithText("Replace current progress?").assertIsDisplayed()
        compose.onNodeWithText(
            "Restoring replaces all progress on this tablet with the contents of the file. " +
                "The current data is kept as a backup copy on this device.",
        ).assertIsDisplayed()

        compose.onNodeWithText("Cancel").performClick()

        assertTrue(dismissed)
        assertFalse(confirmed)
    }

    @Test
    fun confirmButtonRestores() {
        var confirmed = false
        compose.setContent {
            RestoreConfirmDialog(onConfirm = { confirmed = true }, onDismiss = {})
        }

        compose.onNodeWithText("Restore").performClick()

        assertTrue(confirmed)
    }
}