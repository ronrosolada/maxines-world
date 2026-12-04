package com.maxinesworld.featurerangerjournal

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class RangerJournalTest {

    private lateinit var scheduler: TestCoroutineScheduler
    private lateinit var dispatcher: TestDispatcher

    @Before
    fun setUp() {
        scheduler = TestCoroutineScheduler()
        dispatcher = StandardTestDispatcher(scheduler)
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ─── JournalStore ─────────────────────────────────────────────────

    @Test
    fun `store keeps entries per child newest first with idempotent add`() = runTest(scheduler) {
        val store = InMemoryJournalStore()
        store.add(JournalEntry("a", "c1", "tarsier", 10L))
        store.add(JournalEntry("b", "c1", "eagle", 20L))
        store.add(JournalEntry("a", "c1", "tarsier", 10L)) // duplicate id is ignored
        store.add(JournalEntry("c", "c2", "tamaraw", 5L))

        val c1 = store.entries("c1")
        assertEquals(2, c1.size)
        assertEquals(listOf("b", "a"), c1.map { it.id })
        assertEquals(listOf("c"), store.entries("c2").map { it.id })

        store.delete("c1", "a")
        assertEquals(listOf("b"), store.entries("c1").map { it.id })

        store.setFavorite("c1", "b", true)
        assertTrue(store.entries("c1").single().isFavorite)
    }

    // ─── RangerJournalViewModel ───────────────────────────────────────

    @Test
    fun `refresh loads persisted entries newest first`() = runTest(scheduler) {
        val store = InMemoryJournalStore()
        store.add(JournalEntry("a", "c1", "tarsier", 10L))
        store.add(JournalEntry("b", "c1", "eagle", 20L))

        val vm = RangerJournalViewModel("c1", store)
        advanceUntilIdle()

        assertEquals(listOf("b", "a"), vm.state.value.entries.map { it.id })
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `addEntry inserts trimmed caption entry at top and persists`() = runTest(scheduler) {
        val store = InMemoryJournalStore()
        val ids = ArrayDeque(listOf("n1", "n2"))
        var now = 100L
        val vm = RangerJournalViewModel("c1", store, clock = { now }, idFactory = { ids.removeFirst() })
        advanceUntilIdle()

        vm.addEntry("tarsier", "  A happy day  ")
        advanceUntilIdle()
        val first = vm.state.value
        assertEquals(1, first.entries.size)
        assertEquals("A happy day", first.entries.single().caption)
        assertEquals("n1", first.lastSavedId)

        now = 200L
        vm.addEntry("pawikan", "")
        advanceUntilIdle()
        val second = vm.state.value
        assertEquals(2, second.entries.size)
        assertEquals(listOf("n2", "n1"), second.entries.map { it.id })
        assertEquals(2, store.entries("c1").size)
        assertEquals("pawikan", second.entries.first().sceneId)
    }

    @Test
    fun `delete removes entry and toggleFavorite flips and persists`() = runTest(scheduler) {
        val store = InMemoryJournalStore()
        val vm = RangerJournalViewModel("c1", store, idFactory = { "e1" })
        advanceUntilIdle()

        vm.addEntry("tarsier", "")
        advanceUntilIdle()
        vm.toggleFavorite("e1")
        advanceUntilIdle()
        assertTrue(vm.state.value.entries.single().isFavorite)
        assertTrue(store.entries("c1").single().isFavorite)

        vm.delete("e1")
        advanceUntilIdle()
        assertTrue(vm.state.value.entries.isEmpty())
        assertTrue(store.entries("c1").isEmpty())
    }

    // ─── RangerJournalExporter ────────────────────────────────────────

    @Test
    fun `export markdown includes scenes dates captions and favorites newest first`() {
        val markdown = RangerJournalExporter.exportMarkdown(
            entries = listOf(
                JournalEntry("a", "c1", "tarsier", 1_600_000_000_000L, caption = "Saw a tarsier!", isFavorite = true),
                JournalEntry("b", "c1", "eagle", 1_500_000_000_000L),
            ),
            sceneName = { id -> if (id == "tarsier") "Tarsier Forest" else "Eagle Sky" },
            locale = Locale.US,
        )

        assertTrue(markdown.startsWith("# Ranger Journal"))
        assertTrue(markdown.contains("Total photos: 2"))
        assertTrue(markdown.contains("## Tarsier Forest"))
        assertTrue(markdown.contains("Note: Saw a tarsier!"))
        assertTrue(markdown.contains("Favorite: yes"))
        assertTrue(markdown.contains("Taken: "))
        // Newest entry is listed first.
        assertTrue(markdown.indexOf("Tarsier Forest") < markdown.indexOf("Eagle Sky"))
    }

    @Test
    fun `export handles an empty journal`() {
        val markdown = RangerJournalExporter.exportMarkdown(emptyList(), { it })
        assertTrue(markdown.contains("Total photos: 0"))
        assertFalse(markdown.contains("## "))
    }

    @Test
    fun `export includes only the entries handed to it`() {
        val all = listOf(
            JournalEntry("a", "c1", "tarsier", 1_600_000_000_000L, caption = "A"),
            JournalEntry("b", "c1", "eagle", 1_500_000_000_000L, caption = "B"),
            JournalEntry("c", "c1", "tamaraw", 1_400_000_000_000L, caption = "C"),
        )
        val selected = all.filter { it.id == "b" }

        val markdown = RangerJournalExporter.exportMarkdown(
            entries = selected,
            sceneName = { it },
            locale = Locale.US,
        )

        assertTrue(markdown.contains("Total photos: 1"))
        assertTrue(markdown.contains("eagle"))
        assertFalse("Unselected entries must never leak", markdown.contains("tarsier"))
        assertFalse(markdown.contains("tamaraw"))
    }

    @Test
    fun `captions are omitted unless the caregiver opts in`() {
        val entry = JournalEntry("a", "c1", "tarsier", 1_600_000_000_000L, caption = "My secret note")

        val withoutCaptions = RangerJournalExporter.exportMarkdown(
            entries = listOf(entry),
            sceneName = { it },
            locale = Locale.US,
            includeCaptions = false,
        )
        val withCaptions = RangerJournalExporter.exportMarkdown(
            entries = listOf(entry),
            sceneName = { it },
            locale = Locale.US,
            includeCaptions = true,
        )

        assertFalse(withoutCaptions.contains("My secret note"))
        assertTrue(withCaptions.contains("My secret note"))
    }

    @Test
    fun `export filename embeds child id and timestamp`() {
        val name = RangerJournalExporter.exportFilename("c1", 123L)
        assertTrue(name.startsWith("ranger-journal-c1-123"))
        assertTrue(name.endsWith(".md"))
    }

    @Test
    fun `a corrupt journal is backed up and never overwritten`() = runBlocking {
        val file = Files.createTempDirectory("journal-store").resolve("journal.preferences_pb").toFile()
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        try {
            val store = DataStoreJournalStore(dataStore)
            val key = stringPreferencesKey("journal_child_1")
            val corrupt = "{\"broken\":"
            dataStore.edit { it[key] = corrupt }

            assertTrue(store.needsRepair("child_1"))
            assertFalse(store.add(JournalEntry("new", "child_1", "tarsier", 5L)))

            val after = dataStore.data.first()
            assertEquals(corrupt, after[key])
            assertTrue(
                after.asMap().keys.any { it.name.startsWith("journal_corrupt_backup_") },
            )

            // A second refused write must not stack another copy of the same payload.
            assertFalse(store.delete("child_1", "new"))
            val backups = dataStore.data.first().asMap().keys
                .count { it.name.startsWith("journal_corrupt_backup_") }
            assertEquals(1, backups)
        } finally {
            scope.cancel()
            file.delete()
            file.parentFile?.delete()
        }
    }

    @Test
    fun `a healthy journal still saves and reports no repair needed`() = runBlocking {
        val file = Files.createTempDirectory("journal-store").resolve("journal.preferences_pb").toFile()
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        try {
            val store = DataStoreJournalStore(dataStore)
            assertTrue(store.add(JournalEntry("a", "child_1", "tarsier", 1L)))
            assertFalse(store.needsRepair("child_1"))
            assertEquals(listOf("a"), store.entries("child_1").map { it.id })
        } finally {
            scope.cancel()
            file.delete()
            file.parentFile?.delete()
        }
    }

    @Test
    fun `a refused write keeps the list empty and asks for a grown-up`() = runTest(scheduler) {
        val brokenStore = object : JournalStore {
            override suspend fun entries(childId: String) = emptyList<JournalEntry>()
            override suspend fun needsRepair(childId: String) = true
            override suspend fun add(entry: JournalEntry) = false
            override suspend fun delete(childId: String, entryId: String) = false
            override suspend fun setFavorite(childId: String, entryId: String, favorite: Boolean) = false
        }
        val viewModel = RangerJournalViewModel("child_1", brokenStore)

        viewModel.saveEntry("tarsier", "Hello")
        advanceUntilIdle()

        assertTrue(viewModel.state.value.needsRepair)
        assertTrue(viewModel.state.value.entries.isEmpty())
        assertEquals(null, viewModel.state.value.lastSavedId)
    }
}
