package com.maxinesworld.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * L31 (V1, T26) — every vertical Playroom backdrop used to end on `1f to Coral`, so the bottom
 * third of Home, Collection, Lessons, Arena and Auth read as sunburned salmon. T26 adds
 * `PlayroomColors.SunsetBottom` and switches the backdrops to it, leaving `Coral` free to stay
 * the brand accent.
 *
 * This is the cross-module half of the contract. The token test pins the value and the contrast
 * maths; this one proves every call site that opens with `PlayroomColors.GoldTop` now closes on
 * `PlayroomColors.SunsetBottom` with the same three stops and no new ones, and that a plain
 * `1f to Coral` gradient stop no longer exists anywhere in the app sources.
 */
class PlayroomBackdropStopContractTest {

    private fun repoRoot(): File {
        val start = File(System.getProperty("user.dir") ?: ".").canonicalFile
        val candidates = generateSequence(start) { it.parentFile }
            .flatMap { directory ->
                sequenceOf(
                    directory.takeIf { File(it, ".git").exists() },
                    directory.parentFile.takeIf {
                        File(directory, "settings.gradle.kts").isFile && directory.name == "android"
                    },
                ).filterNotNull()
            }
            .distinct()

        return candidates.firstOrNull { candidate ->
            File(candidate, "android/app/src/main/java/com/maxinesworld/app/MaxinesNavGraph.kt").isFile
        } ?: error("Could not locate repository root from ${start.path}")
    }

    /** Every `.kt` file under `android/`, skipping build output. */
    private fun sources(): List<File> {
        val root = File(repoRoot(), "android")
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && "build" !in it.path.split(File.separator) }
            .toList()
    }

    /** The text of every `Brush.verticalGradient( ... )` call, with the file it came from. */
    private fun verticalGradients(): List<Pair<File, String>> {
        val found = mutableListOf<Pair<File, String>>()
        sources().forEach { file ->
            val source = file.readText()
            var index = source.indexOf("Brush.verticalGradient(")
            while (index >= 0) {
                val open = source.indexOf('(', index)
                var depth = 0
                var cursor = open
                while (cursor < source.length) {
                    when (source[cursor]) {
                        '(' -> depth++
                        ')' -> {
                            depth--
                            if (depth == 0) break
                        }
                    }
                    cursor++
                }
                found += file to source.substring(open, cursor + 1)
                index = source.indexOf("Brush.verticalGradient(", cursor)
            }
        }
        return found
    }

    /** Stops of a gradient call, e.g. `0.0f to X`, `0.4f to Y`, `1.0f to Z`, in source order. */
    private fun stops(block: String): List<Pair<Float, String>> =
        Regex("""([\d.]+)f\s+to\s+([A-Za-z_.][A-Za-z0-9_.]*)""")
            .findAll(block)
            .map { it.groupValues[1].toFloat() to it.groupValues[2] }
            .toList()

    private fun describe(stops: List<Pair<Float, String>>) =
        stops.joinToString { "${it.first}f to ${it.second}" }

    private fun playroomBackdrops() = verticalGradients()
        .filter { (_, block) -> block.contains("PlayroomColors.GoldTop") }

    @Test
    fun everyPlayroomBackdropEndsOnTheSunsetStop() {
        val backdrops = playroomBackdrops()
        assertTrue("expected the Playroom backdrops to still exist", backdrops.size >= 5)

        val offenders = backdrops.mapNotNull { (file, block) ->
            val last = stops(block).lastOrNull()
            val ok = last != null &&
                last.first == 1f &&
                last.second in setOf("PlayroomColors.SunsetBottom", "SunsetBottom")
            if (ok) null else "${file.name}: ${describe(stops(block))}"
        }
        assertEquals("these Playroom backdrops do not end on SunsetBottom: $offenders", emptyList<String>(), offenders)
    }

    @Test
    fun everyPlayroomBackdropKeepsItsThreeStops() {
        playroomBackdrops().forEach { (file, block) ->
            val stops = stops(block)
            assertEquals(
                "${file.name}: the backdrop must keep exactly its three stops, got $stops",
                listOf(0f, 0.4f, 1f),
                stops.map { it.first },
            )
            assertEquals(
                "${file.name}: the 0.4 middle stop must stay GoldMid",
                "PlayroomColors.GoldMid",
                stops[1].second,
            )
        }
    }

    @Test
    fun noGradientStopAnywhereIsBrandCoral() {
        val coralStops = verticalGradients().mapNotNull { (file, block) ->
            val coral = stops(block).filter { it.second == "Coral" }
            if (coral.isEmpty()) null else "${file.name}: $coral"
        }
        assertEquals(
            "Coral is the brand accent and must not appear as a backdrop gradient stop: $coralStops",
            emptyList<String>(),
            coralStops,
        )
    }
}
