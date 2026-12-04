package com.maxinesworld.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.maxinesworld.featurerangerjournal.JournalEntry
import com.maxinesworld.featurerangerjournal.JournalStore
import com.maxinesworld.featurerangerjournal.PolaroidCameraScreen
import com.maxinesworld.featurerangerjournal.RangerJournalViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Instrumented regressions for C2/M-J1: the shutter is a real pointer target,
 * and the screen leaves only after the entry is in the store.
 */
@RunWith(AndroidJUnit4::class)
class PolaroidCameraShutterTest {
    @get:Rule
    val composeRule = createComposeRule()

    private class RecordingStore : JournalStore {
        val events = CopyOnWriteArrayList<String>()

        override suspend fun entries(childId: String): List<JournalEntry> = emptyList()

        override suspend fun needsRepair(childId: String): Boolean = false

        override suspend fun add(entry: JournalEntry): Boolean {
            events += "add:${entry.sceneId}"
            return true
        }

        override suspend fun delete(childId: String, entryId: String): Boolean = true

        override suspend fun setFavorite(childId: String, entryId: String, favorite: Boolean): Boolean = true
    }

    @Test
    fun shutterOpensTheCaptionDialogInsteadOfSwallowingTheTap() {
        val store = RecordingStore()
        composeRule.setContent {
            PolaroidCameraScreen(
                childId = "child-1",
                onBack = {},
                viewModel = RangerJournalViewModel("child-1", store),
            )
        }

        composeRule.onNodeWithTag("journal-shutter").performClick()

        composeRule.onNodeWithTag("journal-save").assertExists()
        assertEquals(emptyList<String>(), store.events)
    }

    @Test
    fun savePersistsTheEntryBeforeLeavingTheCamera() {
        val store = RecordingStore()
        val order = CopyOnWriteArrayList<String>()
        composeRule.setContent {
            PolaroidCameraScreen(
                childId = "child-1",
                onBack = { order += "back" },
                viewModel = RangerJournalViewModel("child-1", store),
            )
        }

        composeRule.onNodeWithTag("journal-shutter").performClick()
        composeRule.onNodeWithTag("journal-save").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) { order.isNotEmpty() }

        assertEquals(listOf("add:tarsier"), store.events.toList())
        assertEquals(listOf("back"), order.toList())
    }
}
