package com.maxinesworld.corecontent

import com.maxinesworld.coremodel.Month1Lesson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the 100-lesson Month 1 content pack against schema drift.
 *
 * The lesson files live in the :app module's assets. This test reads them from
 * the filesystem so it can run as a plain JVM unit test.
 */
class ContentPackIntegrityTest {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val subjects = listOf(
        "english",
        "filipino",
        "mathematics",
        "science",
        "araling-panlipunan"
    )

    private val expectedTypeSequence = listOf(
        "ANIMATED_EXPLANATION",
        "HOTSPOT_IMAGE",
        "SORT_AND_CLASSIFY",
        "MULTIPLE_CHOICE",
        "MATCHING_PAIRS",
        "SEQUENCE_BUILDER"
    )

    private val optionalActivityTypes = setOf("WRITING_PRODUCTION", "VIDEO")

    private fun lessonsDir(): File {
        // core-content/ -> android/ -> app/src/main/assets/...
        val candidates = listOf(
            File("../app/src/main/assets/content-pack/month-01/lessons"),
            File("app/src/main/assets/content-pack/month-01/lessons"),
            File("android/app/src/main/assets/content-pack/month-01/lessons")
        )
        val dir = candidates.firstOrNull { it.isDirectory }
        requireNotNull(dir) {
            "Could not locate content pack. Tried: " +
                candidates.joinToString { it.absolutePath }
        }
        return dir
    }

    private fun allLessonFiles(): List<File> =
        lessonsDir().listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedBy { it.name }
            ?: emptyList()

    @Test
    fun `content pack contains the legacy 100 plus all converted SLM lessons`() {
        val names = allLessonFiles().map { it.name }
        // Legacy hand-authored month-01 pack: 5 subjects × 20 days = 100
        assertEquals(100, names.count { "-g3-m01-d" in it })
        // Converted SLM lessons: 249 across 6 subjects (q-format IDs)
        // + 9 Filipino Q1 W04–W08 lessons (PR #55) = 258 q-format
        assertEquals(258, names.count { "-g3-q" in it })
        assertEquals(358, names.size)
    }

    @Test
    fun `every subject has all twenty days`() {
        val names = allLessonFiles().map { it.name }.toSet()
        val missing = mutableListOf<String>()
        for (subject in subjects) {
            for (day in 1..20) {
                val expected = "%s-g3-m01-d%02d.json".format(subject, day)
                if (expected !in names) missing += expected
            }
        }
        assertTrue("Missing lesson files: $missing", missing.isEmpty())
    }

    @Test
    fun `gmrc and makabansa have playable converted lessons`() {
        val gmrcFiles = allLessonFiles().filter { it.name.startsWith("gmrc-g3-q") }
        val makabansaFiles = allLessonFiles().filter { it.name.startsWith("makabansa-g3-q") }
        assertTrue("gmrc must have converted lessons, got ${gmrcFiles.size}", gmrcFiles.size >= 20)
        assertTrue("makabansa must have converted lessons, got ${makabansaFiles.size}", makabansaFiles.size >= 20)
    }

    @Test
    fun `every lesson parses into Month1Lesson`() {
        val failures = mutableListOf<String>()
        for (file in allLessonFiles()) {
            runCatching { json.decodeFromString<Month1Lesson>(file.readText()) }
                .onFailure { failures += "${file.name}: ${it.message}" }
        }
        assertTrue("Lessons failed to parse:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `every lesson has the six expected activities in order`() {
        val failures = mutableListOf<String>()
        for (file in allLessonFiles()) {
            val lesson = json.decodeFromString<Month1Lesson>(file.readText())
            val types = lesson.activities.map { it.type }
            val hasCanonicalPrefix = types.take(expectedTypeSequence.size) == expectedTypeSequence
            val optionalSuffix = types.drop(expectedTypeSequence.size)
            if (!hasCanonicalPrefix || optionalSuffix.size > 1 || optionalSuffix.any { it !in optionalActivityTypes }) {
                failures += "${file.name}: expected $expectedTypeSequence with an optional WRITING_PRODUCTION or VIDEO suffix but was $types"
            }
        }
        assertTrue("Activity sequence drift:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `every lesson JSON shipped in app assets is educator-reviewed`() {
        // Walk the WHOLE app assets tree, not just content-pack/month-01:
        // any JSON that parses as a lesson is playable content and must carry
        // release metadata. External review finding C3: 254 unreviewed lessons
        // (legacy ph-matatag fallback + pilot pack) were shipping inside the
        // APK while the release gate only scanned the month-01 directory.
        val assetsCandidates = listOf(
            File("../app/src/main/assets"),
            File("app/src/main/assets"),
            File("android/app/src/main/assets")
        )
        val assetsRoot = assetsCandidates.firstOrNull { it.isDirectory }
        requireNotNull(assetsRoot) {
            "Could not locate app assets. Tried: " +
                assetsCandidates.joinToString { it.absolutePath }
        }
        var lessonCount = 0
        val unapproved = mutableListOf<String>()
        assetsRoot.walkTopDown().forEach { f ->
            if (!f.isFile || f.extension != "json" || f.path.contains("mini-games")) return@forEach
            val lesson = runCatching { json.decodeFromString<Month1Lesson>(f.readText()) }
                .getOrNull() ?: return@forEach // not a lesson-shaped JSON
            lessonCount++
            if (!(lesson.educatorValidated && lesson.releaseStatus == "RELEASED")) {
                unapproved += f.relativeTo(assetsRoot).path
            }
        }
        assertEquals("canonical pack size", 358, lessonCount)
        assertTrue(
            "Unreviewed lessons ship in app assets:\n" + unapproved.joinToString("\n"),
            unapproved.isEmpty(),
        )
    }

    @Test
    fun `every activity id is unique within its lesson`() {
        val failures = mutableListOf<String>()
        for (file in allLessonFiles()) {
            val lesson = json.decodeFromString<Month1Lesson>(file.readText())
            val ids = lesson.activities.map { it.activityId }
            if (ids.size != ids.toSet().size) failures += "${file.name}: duplicate activity ids $ids"
        }
        assertTrue("Duplicate activity ids:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `math building-numbers feedback teaches place value`() {
        val lesson = json.decodeFromString<Month1Lesson>(
            lessonsDir().resolve("mathematics-g3-m01-d01.json").readText(),
        )
        val sort = lesson.activities.first { it.type == "SORT_AND_CLASSIFY" }
        val multipleChoice = lesson.activities.first { it.type == "MULTIPLE_CHOICE" }
        val sortFeedback = requireNotNull(sort.feedback)
        val choiceFeedback = requireNotNull(multipleChoice.feedback)

        assertTrue(sortFeedback.correct.contains("thousands", ignoreCase = true))
        assertTrue(sortFeedback.retry.contains("hundreds", ignoreCase = true))
        assertTrue(choiceFeedback.retry.contains("hundreds place", ignoreCase = true))
        assertTrue(!sortFeedback.correct.contains("skill rule", ignoreCase = true))
        assertTrue(!choiceFeedback.retry.contains("skill rule", ignoreCase = true))
    }

    @Test
    fun `every lesson id matches its filename`() {
        val failures = mutableListOf<String>()
        for (file in allLessonFiles()) {
            val lesson = json.decodeFromString<Month1Lesson>(file.readText())
            val expected = file.name.removeSuffix(".json")
            if (lesson.lessonId != expected) {
                failures += "${file.name}: lessonId=${lesson.lessonId}"
            }
        }
        assertTrue("lessonId/filename mismatch:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `activity content payloads have the fields the renderers require`() {
        val failures = mutableListOf<String>()

        for (file in allLessonFiles()) {
            val lesson = json.decodeFromString<Month1Lesson>(file.readText())
            for (activity in lesson.activities) {
                val id = "${file.name}/${activity.activityId}"
                val content = activity.content

                if (activity.type == "VIDEO") {
                    if (activity.mediaId.isNullOrBlank()) {
                        failures += "$id: VIDEO requires a non-blank mediaId"
                    }
                    continue
                }

                if (content == null) {
                    failures += "$id: content is null"
                    continue
                }

                when (activity.type) {
                    "ANIMATED_EXPLANATION" -> {
                        val prim = content as? JsonPrimitive
                        if (prim == null || prim.content.isBlank()) {
                            failures += "$id: expected non-blank string content"
                        }
                    }

                    "HOTSPOT_IMAGE" -> {
                        val examples = (content as? JsonObject)?.get("examples")?.jsonArray
                        if (examples == null || examples.isEmpty()) {
                            failures += "$id: missing or empty 'examples'"
                        }
                    }

                    "SORT_AND_CLASSIFY" -> {
                        val obj = content as? JsonObject
                        val fits = obj?.get("fits")?.jsonArray
                        val doesNotFit = obj?.get("doesNotFit")?.jsonArray
                        if (fits == null || fits.isEmpty()) failures += "$id: missing 'fits'"
                        if (doesNotFit == null || doesNotFit.isEmpty()) failures += "$id: missing 'doesNotFit'"
                    }

                    "MULTIPLE_CHOICE" -> {
                        val obj = content as? JsonObject
                        val options = obj?.get("options")?.jsonArray
                        val correctIndex = obj?.get("correctIndex")?.jsonPrimitive?.content?.toIntOrNull()
                        if (options == null || options.size < 2) {
                            failures += "$id: needs at least 2 options"
                        } else if (correctIndex == null || correctIndex !in options.indices) {
                            failures += "$id: correctIndex $correctIndex out of range for ${options.size} options"
                        }
                    }

                    "MATCHING_PAIRS" -> {
                        val pairs = (content as? JsonObject)?.get("pairs")?.jsonArray
                        if (pairs == null || pairs.isEmpty()) {
                            failures += "$id: missing 'pairs'"
                        } else {
                            pairs.forEachIndexed { i, element ->
                                val obj = element.jsonObject
                                if (obj["left"] == null) failures += "$id: pair $i missing 'left'"
                                if (obj["right"] == null) failures += "$id: pair $i missing 'right'"
                            }
                        }
                    }

                    "SEQUENCE_BUILDER" -> {
                        val steps = (content as? JsonObject)?.get("steps")?.jsonArray
                        if (steps == null || steps.size < 2) {
                            failures += "$id: needs at least 2 steps"
                        }
                    }

                    "WRITING_PRODUCTION" -> {
                        val obj = content as? JsonObject
                        val tiles = obj?.get("tiles")?.jsonArray
                        val checklist = obj?.get("checklist")?.jsonArray
                        if (activity.capability != "WRITING_PRODUCTION_V1") {
                            failures += "$id: capability must be WRITING_PRODUCTION_V1"
                        }
                        if (tiles == null || tiles.size < 3) failures += "$id: needs at least 3 sentence tiles"
                        if (checklist == null || checklist.size < 2) failures += "$id: needs at least 2 self-mark checklist items"
                    }
                }
            }
        }

        assertTrue("Content payload problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `English recount and Filipino salaysay objectives have production tasks`() {
        val required = listOf("english-g3-q1-w01-d04.json", "filipino-g3-m01-d12.json")
        required.forEach { name ->
            val lesson = json.decodeFromString<Month1Lesson>(lessonsDir().resolve(name).readText())
            val task = lesson.activities.singleOrNull { it.type == "WRITING_PRODUCTION" }
            assertTrue("$name must actively assess its production objective", task != null)
            assertEquals("WRITING_PRODUCTION_V1", task?.capability)
        }
    }

    @Test
    fun `core-content ships no stale Assessment Arena pack copy`() {
        // The live packs live in the :app module's assets. A second copy under
        // core-content had different answer keys for every item, so whichever
        // copy won at merge decided what the child was taught. T1.8.
        val candidates = listOf(
            File("src/main/assets/assessment-packs"),
            File("core-content/src/main/assets/assessment-packs"),
            File("android/core-content/src/main/assets/assessment-packs"),
        )
        val present = candidates.filter { it.exists() }
        assertTrue(
            "Stale Arena packs must not ship from core-content: " +
                present.joinToString { it.absolutePath },
            present.isEmpty(),
        )
    }

    @Test
    fun `every lesson declares a five item assessment`() {
        val failures = mutableListOf<String>()
        for (file in allLessonFiles()) {
            val lesson = json.decodeFromString<Month1Lesson>(file.readText())
            val assessment = lesson.assessment
            if (assessment == null) {
                failures += "${file.name}: no assessment block"
            } else if (assessment.items.size != assessment.itemCount) {
                failures += "${file.name}: itemCount=${assessment.itemCount} but items=${assessment.items.size}"
            }
        }
        assertTrue("Assessment problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `video quiz length bias stays under the temporary ceiling`() {
        // T1.5 gate, mirrored from android/tools. The correct option was the
        // uniquely longest one in 71% of items, which teaches "pick the longest".
        // TODO(T1.6): lower MAX_SHARE to the final 0.35 once the rewrite lands.
        val candidates = listOf(
            File("../app/src/main/assets/content-pack/media-assessments.json"),
            File("app/src/main/assets/content-pack/media-assessments.json"),
            File("android/app/src/main/assets/content-pack/media-assessments.json"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not locate media-assessments.json: " + candidates.joinToString { it.absolutePath })
        val root = json.parseToJsonElement(file.readText()).jsonObject
        var hits = 0
        var scored = 0
        for (row in root["media"]!!.jsonArray) {
            for (item in row.jsonObject["items"]!!.jsonArray) {
                val obj = item.jsonObject
                val options = obj["options"]!!.jsonArray.map {
                    it.jsonObject["id"]!!.jsonPrimitive.content to
                        it.jsonObject["text"]!!.jsonPrimitive.content.trim()
                }.toMap()
                val key = obj["correctOptionIds"]!!.jsonArray.map { it.jsonPrimitive.content }
                if (key.size != 1 || key[0] !in options) continue
                val lengths = options.mapValues { it.value.length }
                val longest = lengths.values.max()
                val winners = lengths.filterValues { it == longest }.keys
                scored++
                if (lengths[key[0]] == longest && winners.size == 1) hits++
            }
        }
        val share = if (scored == 0) 0.0 else hits.toDouble() / scored
        assertTrue("Scored no items in ${file.path}", scored > 0)
        assertTrue(
            "Correct option is uniquely longest in $hits/$scored (${"%.1f".format(share * 100)}%), " +
                "ceiling is 72% until T1.6",
            share <= 0.72,
        )
    }
}
