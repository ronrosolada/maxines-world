package com.maxinesworld.featureauth

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.theme.HeritageGold
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * L29 (F10, V18) — the Create Child Profile card carried `Icons.Default.Lock` on a gold chip
 * while Child Select next to it uses `Icons.Default.Person` on a teal tile, so the same
 * "child" idea was drawn two different ways. Shot 39 also stranded a 520 dp card on a
 * 1158 dp canvas.
 *
 * T25: Person on the Child Select tint/tile at every width, and the card widens to 640 dp
 * on Wide (>= 1100 dp, the shared T02 ladder) while staying 520 dp below it.
 *
 * Honest window: the emulator's real density is kept (no Density override). The screen is
 * given the target window's real size and the emulator's own bars are consumed and replaced
 * by explicit 24 dp top + 24 dp bottom bars, which is what the tablet actually hands the app.
 * Bounds are read in px and divided by that real density.
 */
@RunWith(AndroidJUnit4::class)
class CreateChildProfileIdentityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private var density = 1f

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        density = context.resources.displayMetrics.density
    }

    private fun formState(name: String = "Maxine", error: String? = null) = AuthUiState(
        isLoading = false,
        currentScreen = AuthScreen.CREATE_PROFILE,
        newChildName = name,
        childNameError = error,
    )

    /**
     * Renders the real form in a window of exactly [width] x [height] dp. With [withRefs] the
     * same composition also draws two 56 dp reference tiles (Person on the Child Select teal
     * tile, Lock on the old gold chip) so the create-child glyph can be compared pixel by
     * pixel against both, at identical geometry and density.
     */
    private fun setScreen(
        width: Dp,
        height: Dp,
        state: AuthUiState = formState(),
        withRefs: Boolean = false,
    ) {
        composeRule.setContent {
            val window = Configuration(LocalConfiguration.current).apply {
                screenWidthDp = width.value.toInt()
                screenHeightDp = height.value.toInt()
            }
            CompositionLocalProvider(LocalConfiguration provides window) {
                MaxinesWorldTheme {
                    Column {
                        if (withRefs) {
                            IconTile(
                                background = PlayroomColors.TealTile,
                                tint = VillageTeal,
                                icon = Icons.Default.Person,
                                contentDescription = null,
                                modifier = Modifier.testTag(PERSON_REF),
                                size = 56.dp,
                            )
                            IconTile(
                                background = PlayroomColors.GoldChip,
                                tint = HeritageGold,
                                icon = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.testTag(LOCK_REF),
                                size = 56.dp,
                            )
                        }
                        Box(
                            Modifier
                                .requiredSize(width = width, height = height)
                                .consumeWindowInsets(WindowInsets.safeDrawing)
                                .padding(top = SYSTEM_BAR, bottom = SYSTEM_BAR),
                        ) {
                            CreateChildContent(
                                state = state,
                                onUpdateNewChildName = {},
                                onCreateChild = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** Unclipped bounds in dp, so a clipped card still reports the size it was measured at. */
    private fun SemanticsNode.unclippedDp(): Rect {
        val r = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))
        return Rect(r.left / density, r.top / density, r.right / density, r.bottom / density)
    }

    private fun cardWidthDp(): Float =
        composeRule.onNodeWithTag(AuthScreenTestTags.CreateChildCard, useUnmergedTree = true)
            .fetchSemanticsNode().unclippedDp().width

    private fun bitmapOf(tag: String): Bitmap =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true)
            .captureToImage().asAndroidBitmap()

    /** The colour most of the bitmap is made of: the tile's own background. */
    private fun Bitmap.dominantColor(): Int {
        val counts = HashMap<Int, Int>()
        for (y in 0 until height) for (x in 0 until width) {
            val p = getPixel(x, y)
            counts[p] = (counts[p] ?: 0) + 1
        }
        return counts.maxByOrNull { it.value }!!.key
    }

    /**
     * The glyph silhouette: pixels that differ clearly from this tile's own background, so two
     * tiles with different background colours are still comparable.
     *
     * The 12 px border is excluded because the 14 dp rounded corners anti-alias against white
     * page background, and that rim tints a whole-dominant-colour comparison by ~43%. The
     * 30.8 dp glyph occupies roughly px 25..87 of the 112 px tile, so nothing is lost.
     */
    private fun Bitmap.silhouette(inset: Int = EDGE_INSET): BooleanArray {
        val bg = dominantColor()
        return BooleanArray(width * height) { i ->
            val x = i % width
            val y = i / width
            if (x < inset || y < inset || x >= width - inset || y >= height - inset) {
                false
            } else {
                val p = getPixel(x, y)
                val d = abs(((p shr 16) and 0xFF) - ((bg shr 16) and 0xFF)) +
                    abs(((p shr 8) and 0xFF) - ((bg shr 8) and 0xFF)) +
                    abs((p and 0xFF) - (bg and 0xFF))
                d > 60
            }
        }
    }

    /**
     * Fraction of the union of two silhouettes where only one of them is inked, minimised over
     * small integer alignments. Node bounds land on whole pixels, so the same glyph drawn in a
     * different part of the tree can sit one pixel off; without the search that offset alone
     * reads as a ~40% difference along every edge.
     */
    private fun shapeDifference(a: Bitmap, b: Bitmap, maxShift: Int = 4): Float {
        val ma = a.silhouette()
        val mb = b.silhouette()
        assertTrue("a glyph mask is empty", ma.any { it })
        assertTrue("b glyph mask is empty", mb.any { it })
        var best = 1f
        for (dy in -maxShift..maxShift) for (dx in -maxShift..maxShift) {
            var onlyOne = 0
            var union = 0
            for (y in 0 until a.height) for (x in 0 until a.width) {
                val inA = ma[y * a.width + x]
                val bx = x + dx
                val by = y + dy
                val inB = bx in 0 until b.width && by in 0 until b.height && mb[by * b.width + bx]
                if (inA || inB) union++
                if (inA != inB) onlyOne++
            }
            val ratio = if (union == 0) 0f else onlyOne.toFloat() / union
            if (ratio < best) best = ratio
        }
        return best
    }

    private fun saveEvidence(bitmap: Bitmap, name: String) {
        val dir = File(context.getExternalFilesDir(null), "t25").apply { mkdirs() }
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ─── Card width: 640 dp on Wide, 520 dp below ───

    @Test
    fun mediumWidth_capsCardAt520dp() {
        setScreen(731.dp, 411.dp)
        val width = cardWidthDp()
        println("T25 card width at 731x411 dp = $width dp")
        assertTrue(
            "create-child card is $width dp on a 731 dp window; must stay at 520 dp below Wide (L29)",
            abs(width - 520f) <= 1.5f,
        )
    }

    @Test
    fun wideWidth_capsCardAt640dp() {
        setScreen(1158.dp, 725.dp)
        val width = cardWidthDp()
        println("T25 card width at 1158x725 dp = $width dp")
        saveEvidence(
            composeRule.onNodeWithTag(AuthScreenTestTags.CreateChildCard)
                .captureToImage().asAndroidBitmap(),
            "create-child-wide.png",
        )
        assertTrue(
            "create-child card is $width dp on a 1158 dp canvas; Wide must widen it to 640 dp (L29)",
            abs(width - 640f) <= 1.5f,
        )
    }

    // ─── Identity: Person glyph on the Child Select tint/tile ───

    private fun assertPersonTile(windowLabel: String) {
        val tile = bitmapOf(AuthScreenTestTags.CreateChildIconTile)
        val person = bitmapOf(PERSON_REF)
        val lock = bitmapOf(LOCK_REF)
        val toPerson = shapeDifference(tile, person)
        val toLock = shapeDifference(tile, lock)
        val personSelf = shapeDifference(person, person.copy(Bitmap.Config.ARGB_8888, true))
        android.util.Log.i(
            "T25",
            "glyph@$windowLabel px=${tile.width}x${tile.height} vsPerson=${"%.3f".format(toPerson)} " +
                "vsLock=${"%.3f".format(toLock)} selfCheck=${"%.3f".format(personSelf)}",
        )
        println(
            "T25 $windowLabel glyph shape difference: vs Person=${"%.3f".format(toPerson)} " +
                "vs Lock=${"%.3f".format(toLock)}",
        )
        saveEvidence(tile, "create-child-icon-$windowLabel.png")
        saveEvidence(person, "reference-person-$windowLabel.png")
        saveEvidence(lock, "reference-lock-$windowLabel.png")

        assertTrue(
            "create-child glyph differs from the Person Child Select draws by " +
                "${"%.1f".format(toPerson * 100)}% at $windowLabel; it must be the same glyph (L29)",
            toPerson <= MATCH_FRACTION,
        )
        assertTrue(
            "create-child glyph is only ${"%.1f".format(toLock * 100)}% different from the old Lock, " +
                "so the lock is still (or again) on the card at $windowLabel (L29)",
            toLock >= MIN_SEPARATION,
        )

        // Tile parity with Child Select: the teal tile, not the old gold chip. Read the
        // dominant colour, not a corner pixel — the 14 dp rounded corner is white page.
        val bg = tile.dominantColor()
        assertEquals(
            "create-child tile background at $windowLabel is #%08X; Child Select uses TealTile #%08X (L29)"
                .format(bg, PlayroomColors.TealTile.toArgb()),
            PlayroomColors.TealTile.toArgb(),
            bg,
        )
    }

    @Test
    fun compactWidth_showsPersonGlyph() {
        setScreen(411.dp, 731.dp, withRefs = true)
        assertPersonTile("411dp")
    }

    @Test
    fun wideWidth_showsPersonGlyph() {
        setScreen(1158.dp, 725.dp, withRefs = true)
        assertPersonTile("1158dp")
    }

    // ─── Behaviour that must not change ───

    @Test
    fun emptyNameKeepsCtaDisabled() {
        setScreen(731.dp, 411.dp, formState(name = ""))
        composeRule.onNodeWithText("Start Learning!").assertIsDisplayed().assertIsNotEnabled()
        composeRule.onNodeWithText("Your child's name — then we can begin!").assertIsDisplayed()
    }

    @Test
    fun typedNameEnablesCta() {
        setScreen(731.dp, 411.dp, formState(name = "Maxine"))
        composeRule.onNodeWithText("Start Learning!").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun validationErrorReplacesTheHint() {
        setScreen(731.dp, 411.dp, formState(name = "Maxine", error = "That name is already in use."))
        composeRule.onNodeWithText("That name is already in use.").assertIsDisplayed()
        composeRule.onNodeWithText("Your child's name — then we can begin!").assertDoesNotExist()
    }

    private companion object {
        /** The target window's 24 dp status bar and 24 dp navigation bar. */
        val SYSTEM_BAR = 24.dp

        const val PERSON_REF = "t25_ref_person"
        const val LOCK_REF = "t25_ref_lock"

        /** Rounded-tile corner rim excluded from the glyph mask (14 dp corners on a 56 dp tile). */
        const val EDGE_INSET = 12

        /** Identical glyphs differ only by anti-aliasing at the edges (measured: 0.000). */
        const val MATCH_FRACTION = 0.06f

        /** The Person and Lock silhouettes differ far more than this (measured: 0.546). */
        const val MIN_SEPARATION = 0.25f
    }
}
