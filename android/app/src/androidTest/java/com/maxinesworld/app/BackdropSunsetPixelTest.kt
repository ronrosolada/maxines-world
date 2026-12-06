package com.maxinesworld.app

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredatabase.MaxinesDatabase
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentAuthScreen
import com.maxinesworld.featureauth.ParentAuthViewModel
import com.maxinesworld.featurechildhome.PlayroomHomeScreen
import com.maxinesworld.featurechildhome.PlayroomHomeUiState
import com.maxinesworld.featurechildhome.QuestButtonLabel
import com.maxinesworld.featurechildhome.QuestTaskCopy
import com.maxinesworld.featurechildhome.QuestUi
import com.maxinesworld.featurechildhome.WildlifeStickersUi
import com.maxinesworld.featurechildhome.canonicalSubjects
import com.maxinesworld.featurelessonplayer.AssessmentArenaScreen
import com.maxinesworld.featurelessonplayer.AssessmentArenaUiState
import com.maxinesworld.featurelessonplayer.VideoLibraryScreen
import com.maxinesworld.featurerewards.BadgeAwarder
import com.maxinesworld.featurerewards.BadgeLoader
import com.maxinesworld.featurerewards.WildlifeFieldGuideScreen
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * L31 (V1, T26) — the five Playroom backdrops (Home, Collection, Lessons, Arena, Auth) ended
 * their vertical gradient on the brand `Coral` (#F47C6B), so the bottom third of every screen
 * burned salmon behind the beige sticker tiles and the coral Filipino speech bubble. T26 adds
 * `PlayroomColors.SunsetBottom` (#F6A88A) and uses it as the 1.0f stop.
 *
 * This test renders each real production surface in the emulator's own window (no density or
 * inset faking) and measures the rendered backdrop: it walks the bottom of the captured frame
 * and asks which stop the observed pixels extrapolate to. A backdrop that still ends on `Coral`
 * fits the coral model; the softened backdrop fits the sunset model only. It also pins the top
 * of the same gradient to `GoldTop`, so the whole ramp — not one stray pixel — is what is being
 * measured.
 */
@RunWith(AndroidJUnit4::class)
class BackdropSunsetPixelTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private lateinit var database: MaxinesDatabase
    private lateinit var badgeAwarder: BadgeAwarder
    private lateinit var outDir: File

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, MaxinesDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        badgeAwarder = BadgeAwarder(
            database.wildlifeExpeditionDao(),
            database.collectedBadgeDao(),
            BadgeLoader(context),
        )
        outDir = File(context.getExternalFilesDir(null), "t26-backdrop").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ── the five surfaces ────────────────────────────────────────────

    @Test
    fun homeBackdropEndsOnTheSunsetStop() = measure("home") {
        PlayroomHomeScreen(
            state = PlayroomHomeUiState.Content(
                childName = "Maxine",
                subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 4) },
                quest = QuestUi(
                    task = QuestTaskCopy.IncompleteToday,
                    pawPrintsCompleted = 0,
                    pawPrintTotal = 4,
                    recommendedSubjectId = "gmrc",
                    buttonLabel = QuestButtonLabel.StartQuest,
                ),
                wildlifeStickers = WildlifeStickersUi(2, 12),
            ),
            onSubjectClick = {},
            onQuestAction = {},
            onQuestTargetClick = {},
            onHomeClick = {},
            onCollectionClick = {},
            onParentsClick = {},
        )
    }

    @Test
    fun collectionBackdropEndsOnTheSunsetStop() = measure("collection") {
        WildlifeFieldGuideScreen(
            childId = "child_t26",
            badgeAwarder = badgeAwarder,
            onBack = {},
        )
    }

    @Test
    fun lessonsBackdropEndsOnTheSunsetStop() = measure("lessons") {
        VideoLibraryScreen(onBack = {})
    }

    @Test
    fun arenaBackdropEndsOnTheSunsetStop() = measure("arena") {
        AssessmentArenaScreen(
            state = AssessmentArenaUiState(isLoading = false),
            onBack = {},
            onSelectSubject = {},
            onSelectCurriculum = {},
            onStartQuiz = {},
            onSelectOption = {},
            onToggleHint = {},
            onSubmitAnswer = {},
            onNextQuestion = {},
            onRestartQuiz = {},
            onExitQuiz = {},
            onDismissCelebration = {},
            onRetryClaim = {},
        )
    }

    @Test
    fun authBackdropEndsOnTheSunsetStop() = measure("auth") {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewModel = ParentAuthViewModel(
            ParentAuthManager(context),
            database.parentAccountDao(),
            database.childProfileDao(),
        )
        ParentAuthScreen(onChildSelected = {}, viewModel = viewModel)
    }

    // ── measurement ──────────────────────────────────────────────────

    private fun measure(name: String, content: @Composable () -> Unit) {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }
        // Let the backdrop, the loading states and any first-frame raster settle.
        composeRule.waitForIdle()
        Thread.sleep(2_500)
        composeRule.waitForIdle()

        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        File(outDir, "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val report = StringBuilder("surface=$name size=${bitmap.width}x${bitmap.height}\n")

        val goldTop = PlayroomColors.GoldTop
        val goldMid = PlayroomColors.GoldMid
        val sunset = PlayroomColors.SunsetBottom

        // 1. The ramp must still open on GoldTop and close on the softened sunset stop.
        val sunsetRamp = fitRamp(bitmap, goldTop, goldMid, sunset)
        val coralRamp = fitRamp(bitmap, goldTop, goldMid, Coral)
        report.append("sunsetRamp top=%s (t=%.3f) bottom=%s (t=%.3f) matches=%d\n".format(
            sunsetRamp.shallowest, sunsetRamp.shallowestT,
            sunsetRamp.deepest, sunsetRamp.deepestT, sunsetRamp.matches,
        ))
        report.append("coralRamp  top=%s (t=%.3f) bottom=%s (t=%.3f) matches=%d\n".format(
            coralRamp.shallowest, coralRamp.shallowestT,
            coralRamp.deepest, coralRamp.deepestT, coralRamp.matches,
        ))

        assertTrue(
            "$name: the backdrop must start on GoldTop; the first backdrop pixel on the sunset " +
                "ramp was ${sunsetRamp.shallowest} at t=${sunsetRamp.shallowestT}",
            sunsetRamp.shallowestT <= 0.05f &&
                distance(sunsetRamp.shallowestArgb, goldTop) < TOLERANCE * 2,
        )

        val t = sunsetRamp.deepestT.coerceIn(0f, 1f)
        val coralAtT = gradientColor(goldTop, goldMid, Coral, t)
        val sunsetAtT = gradientColor(goldTop, goldMid, sunset, t)
        val observed = sunsetRamp.deepestArgb
        val distanceToCoral = distance(observed, coralAtT)
        val distanceToSunset = distance(observed, sunsetAtT)

        report.append("bottomPixel observed=%s sunset@t=%s coral@t=%s distSunset=%.1f distCoral=%.1f\n".format(
            hex(observed), hex(sunsetAtT), hex(coralAtT), distanceToSunset, distanceToCoral,
        ))

        assertTrue(
            "$name: the gradient must reach the bottom of the window; the deepest backdrop pixel " +
                "${hex(observed)} sat at t=${sunsetRamp.deepestT}",
            sunsetRamp.deepestT >= 0.985f,
        )
        assertTrue(
            "$name: the backdrop must end on the softened stop exactly; the bottom pixel " +
                "${hex(observed)} is %.1f from SunsetBottom".format(
                    distance(observed, sunset),
                ),
            distance(observed, sunset) < TOLERANCE,
        )
        assertTrue(
            "$name: the same bottom pixel ${hex(observed)} sits %.1f from the coral ramp and " +
                "%.1f from the sunset ramp — the backdrop must not still end on Coral".format(
                    distanceToCoral, distanceToSunset,
                ),
            distanceToCoral > distanceToSunset,
        )
        assertTrue(
            "$name: a Coral ramp stops matching at t=${coralRamp.deepestT}; the softened ramp " +
                "must keep matching to the bottom",
            sunsetRamp.matches > 0 && coralRamp.deepestT < 0.95f,
        )

        File(outDir, "$name.txt").writeText(report.toString())
        println("T26[$name]\n$report")
    }

    /** The extremes of the pure-backdrop pixels found along a 3-stop model. */
    private data class Ramp(
        val shallowestT: Float,
        val shallowest: String,
        val shallowestArgb: Int,
        val deepestT: Float,
        val deepest: String,
        val deepestArgb: Int,
        val matches: Int,
    )

    /**
     * Walks the image and keeps every pixel that lies on the given 3-stop gradient line. Cards,
     * text and art are off the model and are skipped, so no per-surface sample coordinates are
     * needed. Returns the first and last t found plus how many pixels matched.
     *
     * The gradient is drawn over the whole host, so for a correct backdrop the match must run
     * from t~0 to t~1; a backdrop whose final stop differs from [end] stops matching early.
     */
    private fun fitRamp(
        bitmap: Bitmap,
        start: Color,
        middle: Color,
        end: Color,
    ): Ramp {
        val w = bitmap.width
        val h = bitmap.height
        val rowStep = (h / 400).coerceAtLeast(2)
        val colStep = (w / 120).coerceAtLeast(2)

        var shallowestT = Float.MAX_VALUE
        var shallowest = "none"
        var shallowestArgb = 0
        var deepestT = -1f
        var deepest = "none"
        var deepestArgb = 0
        var matches = 0

        var y = 0
        while (y < h) {
            val t = y.toFloat() / (h - 1).toFloat()
            val expected = gradientColor(start, middle, end, t)
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                if (distance(pixel, expected) < TOLERANCE) {
                    matches++
                    if (t < shallowestT) {
                        shallowestT = t
                        shallowest = hex(pixel)
                        shallowestArgb = pixel
                    }
                    if (t > deepestT) {
                        deepestT = t
                        deepest = hex(pixel)
                        deepestArgb = pixel
                    }
                }
                x += colStep
            }
            y += rowStep
        }
        if (matches == 0) shallowestT = -1f
        return Ramp(shallowestT, shallowest, shallowestArgb, deepestT, deepest, deepestArgb, matches)
    }

    /** Summed per-channel distance between two colours (0..765). */
    private fun distance(pixel: Int, color: Color): Float =
        abs(((pixel shr 16) and 0xFF) - color.red * 255f) +
            abs(((pixel shr 8) and 0xFF) - color.green * 255f) +
            abs((pixel and 0xFF) - color.blue * 255f)

    private fun gradientColor(start: Color, middle: Color, end: Color, t: Float): Color =
        if (t <= 0.4f) lerp(start, middle, t / 0.4f) else lerp(middle, end, (t - 0.4f) / 0.6f)

    private fun lerp(a: Color, b: Color, fraction: Float): Color {
        val f = fraction.coerceIn(0f, 1f)
        return Color(
            red = a.red + (b.red - a.red) * f,
            green = a.green + (b.green - a.green) * f,
            blue = a.blue + (b.blue - a.blue) * f,
            alpha = 1f,
        )
    }

    private fun hex(color: Color): String {
        val argb = color.toArgb()
        return "#%06X".format(argb and 0xFFFFFF)
    }

    private fun hex(pixel: Int): String = "#%06X".format(pixel and 0xFFFFFF)

    private companion object {
        /** Summed per-channel tolerance (0..765): rounds to ~6/255 per channel. */
        const val TOLERANCE = 18f
    }
}
