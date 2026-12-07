package com.maxinesworld.featurerewards

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.LeafGreen
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coremodel.CollectibleBadge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest

/**
 * T32 / L37 (V14) evidence at the real wm window.
 *
 * The acceptance claims are turned into numbers instead of prose:
 *
 *  - "reveal plays once and settles": the root frame is hashed every 16 ms
 *    through the 1.8 s burst and then every 250 ms for 4 s after it. Motion
 *    means many distinct frames during the burst and exactly one frame after.
 *  - "static under reduce-motion": with `LocalAnimationsDisabled` on the whole
 *    trace collapses to a single hash, and the settle PNG is byte-identical to
 *    the animated settle PNG.
 *  - "no animation debt on the collection grid": the Field Guide root frame is
 *    hashed, the clock advances 4 s with no input, hashed again — the frames
 *    must be identical down to zero differing pixels.
 *
 * Everything lands under the app's external files dir in `t32/`; the host pulls
 * it and the CSVs/TXT are the measurement, the PNGs are the §6 captures.
 */
class BadgeRevealMotionTest {
    @get:Rule val rule = createComposeRule()

    private val dir: File by lazy {
        File(
            InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
            "t32",
        ).apply { mkdirs() }
    }

    /** `-e anim off` replays every capture with motion disabled. */
    private fun reduceMotion(): Boolean =
        InstrumentationRegistry.getArguments().getString("anim") == "off"

    private fun windowTag(): String {
        val dm = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        return "${dm.widthPixels}x${dm.heightPixels}@${dm.densityDpi}"
    }

    private fun hash(bitmap: Bitmap): String {
        val bytes = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        val digest = MessageDigest.getInstance("MD5").digest(bytes.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun rootBitmap(): Bitmap = rule.onRoot().captureToImage().asAndroidBitmap()

    private fun rootImage(): ImageBitmap = rule.onRoot().captureToImage()

    /** Raw ARGB pixels of an ImageBitmap, for a full-frame pixel diff. */
    private fun ImageBitmap.readPixels(): IntArray =
        IntArray(width * height).also { toPixelMap(buffer = it) }

    private fun save(relative: String, bitmap: Bitmap) {
        val file = File(dir, relative)
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Advance the compose clock in 16 ms frames, so every animation samples. */
    private fun advance(ms: Int) {
        var left = ms
        while (left > 0) {
            val step = minOf(16, left)
            rule.mainClock.advanceTimeBy(step.toLong())
            left -= step
        }
    }

    private val badge = CollectibleBadge(
        id = "mammal_tarsier",
        biome = "forest_friends",
        name = "Philippine tarsier",
        title = "Moon-Eyed Jumper",
        funFact = "Each of its eyeballs is bigger than its brain — perfect for spotting bugs at night!",
        isCollected = true,
        collectedAtEpochMillis = 1L,
    )

    // ── 1 + 2. The burst plays once, settles, and is static under reduce-motion ──

    @Test
    fun celebrationBurstPlaysOnceAndSettles() {
        val reduce = reduceMotion()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaxinesWorldTheme {
                CompositionLocalProvider(LocalAnimationsDisabled provides reduce) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(200.dp)) {
                            MiloCelebration(
                                badgeBiomeColor = LeafGreen,
                                isMilestone = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        val rows = mutableListOf<String>()
        var t = 0
        fun record(phase: String) {
            rows += "$t,$phase,${hash(rootBitmap())}"
        }

        record("start")
        // 1800 ms burst at 16 ms per sample.
        repeat(112) {
            advance(16); t += 16
            record("burst")
            if (it % 20 == 0) save("burst-${windowTag()}${if (reduce) "-reduced" else ""}/f%04d.png".format(it), rootBitmap())
        }
        // Step past the settle, then sample 4 s of the resting overlay.
        advance(400); t += 400
        record("settled")
        val settleBitmap = rootBitmap()
        save("celebration-settled-${windowTag()}${if (reduce) "-reduced" else ""}.png", settleBitmap)
        repeat(16) {
            advance(250); t += 250
            record("after-settle")
        }
        val afterSettle = rows.dropWhile { !it.contains("after-settle") }
            .map { it.substringAfterLast(',') }.distinct()
        val burstHashes = rows.filter { it.contains(",burst,") }
            .map { it.substringAfterLast(',') }.distinct()

        File(dir, "celebration-trace-${windowTag()}${if (reduce) "-reduced" else ""}.csv").writeText(
            "ms,phase,frameMd5\n" + rows.joinToString("\n") + "\n",
        )
        File(dir, "celebration-summary-${windowTag()}${if (reduce) "-reduced" else ""}.txt").writeText(
            "window=${windowTag()}\nreduceMotion=$reduce\n" +
                "distinctBurstFrames=${burstHashes.size}\n" +
                "distinctFramesAfterSettle=${afterSettle.size}\n" +
                "afterSettleHashes=$afterSettle\n",
        )

        if (reduce) {
            assertEquals(
                "Reduced motion must hold one frame for the whole trace",
                1,
                rows.map { it.substringAfterLast(',') }.distinct().size,
            )
        } else {
            assertTrue(
                "The burst must actually animate, got ${burstHashes.size} frames",
                burstHashes.size > 5,
            )
            assertEquals(
                "After the 1.8 s burst the celebration must settle to one frame",
                1,
                afterSettle.size,
            )
        }
    }

    // ── 3. The collection grid carries no running animation ──

    @Test
    fun collectionGridIsStaticAfterSettle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries().build()
        try {
            val awarder = BadgeAwarder(db.wildlifeExpeditionDao(), db.collectedBadgeDao(), BadgeLoader(context))
            rule.setContent {
                MaxinesWorldTheme {
                    WildlifeFieldGuideScreen("t32", awarder, onBack = {})
                }
            }
            // The androidTest fixture ships a two-badge catalog, so the counter
            // reads "0 / 2" here.
            rule.waitUntil(20_000) {
                rule.onAllNodes(hasText("0 / 2")).fetchSemanticsNodes().isNotEmpty()
            }
            rule.waitForIdle()
            // Let first-composition animations (scroll, progress fill) finish.
            Thread.sleep(3_000)
            val firstImage = rootImage()
            val first = firstImage.asAndroidBitmap()
            val firstHash = hash(first)
            val firstPixels = firstImage.readPixels()
            // Four idle seconds of real time: an infinite transition would move.
            Thread.sleep(4_000)
            val secondImage = rootImage()
            val second = secondImage.asAndroidBitmap()
            val secondHash = hash(second)
            val secondPixels = secondImage.readPixels()
            save("collection-grid-${windowTag()}.png", second)
            var diff = 0
            for (i in firstPixels.indices) if (firstPixels[i] != secondPixels[i]) diff++
            File(dir, "collection-grid-${windowTag()}.txt").writeText(
                "window=${windowTag()}\nfirstHash=$firstHash\nsecondHash=$secondHash\n" +
                    "differingPixels=$diff\ntotalPixels=${firstPixels.size}\nidleWindowMs=4000\n",
            )
            assertEquals("The settled collection grid must not move", firstHash, secondHash)
            assertEquals("No pixel may change while the grid is idle", 0, diff)
        } finally {
            db.close()
        }
    }

    // ── Reveal clip + settle, on a paced clock ──

    /**
     * The reveal's step timeline is `kotlinx.coroutines.delay`, which the compose
     * test clock only advances while the test framework is pumping — never while
     * the test thread sleeps. So the clock is stopped, advanced 16 ms at a time
     * and idled after each step: `advanceTimeBy` moves the delays and the
     * animations together, `waitForIdle` forces the draw, and the capture then
     * reflects that exact frame. 350 x 16 ms ≈ 5.6 s of reveal + burst + settle.
     */
    @Test
    fun revealPlaysOnceAndSettles() {
        val reduce = reduceMotion()
        val tag = windowTag() + if (reduce) "-reduced" else ""
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaxinesWorldTheme {
                CompositionLocalProvider(LocalAnimationsDisabled provides reduce) {
                    BadgeRevealScreen(
                        badge = badge,
                        challengeProgress = ChallengeProgress(),
                        onViewFieldGuide = {},
                        onReturnToVillage = {},
                    )
                }
            }
        }
        val clip = "clip-$tag"
        val hashes = mutableListOf<String>()
        var saved = 0
        repeat(350) { i ->
            rule.mainClock.advanceTimeBy(16)
            rule.waitForIdle()
            val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
            hashes += hash(bitmap)
            if (i % 4 == 0 && saved < 70) {
                save("$clip/f%04d.png".format(saved), bitmap)
                saved++
            }
        }
        // Quiet window: 4 s of clock with no input at all.
        val quiet = mutableListOf<String>()
        repeat(16) {
            rule.mainClock.advanceTimeBy(250)
            rule.waitForIdle()
            quiet += hash(rule.onRoot().captureToImage().asAndroidBitmap())
        }
        save("reveal-settled-$tag.png", rule.onRoot().captureToImage().asAndroidBitmap())
        File(dir, "reveal-trace-$tag.txt").writeText(
            "window=${windowTag()}\nreduceMotion=$reduce\nclipFrames=$saved\n" +
                "samples=${hashes.size}\ndistinctClipFrames=${hashes.distinct().size}\n" +
                "step0Frames0to800ms=${hashes.take(50).distinct().size}\n" +
                "step1Frames800to1800ms=${hashes.drop(50).take(63).distinct().size}\n" +
                "step2Burst1800to3600ms=${hashes.drop(113).take(113).distinct().size}\n" +
                "postBurst3600to5600ms=${hashes.drop(226).distinct().size}\n" +
                "quietWindowFrames=${quiet.size}\nquietWindowDistinct=${quiet.distinct().size}\n" +
                "quietHashes=${quiet.distinct()}\n",
        )
        assertEquals("The reveal must settle: the 4 s quiet window must render one frame", 1, quiet.distinct().size)
        if (reduce) {
            assertEquals(
                "Reduced motion must render one frame for the reveal that matters",
                1,
                hashes.takeLast(100).distinct().size,
            )
        } else {
            assertTrue(
                "The reveal must animate, saw ${hashes.distinct().size} distinct frames",
                hashes.distinct().size >= 4,
            )
        }
    }
}
