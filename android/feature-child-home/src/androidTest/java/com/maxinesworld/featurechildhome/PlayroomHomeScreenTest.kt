package com.maxinesworld.featurechildhome

import android.content.res.Configuration
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertAny
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.theme.LocalAnimationsDisabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** UI coverage for the Playroom home and the immediate GMRC/reward loop. */
class PlayroomHomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun stateFor(
        completed: Int = 0,
        task: QuestTaskCopy = QuestTaskCopy.IncompleteToday,
        isComplete: Boolean = false,
        buttonLabel: QuestButtonLabel = QuestButtonLabel.Continue,
        buttonAction: QuestAction = QuestAction.Continue,
        godModeEnabled: Boolean = false,
        playgroundUnlocked: Boolean = false,
        sanctuaryComplete: Boolean = false,
        rangerDays: Set<java.time.DayOfWeek> = emptySet(),
        targets: List<QuestTargetUi> = emptyList(),
        subjects: List<SubjectCardUi> = canonicalSubjects,
    ): PlayroomHomeUiState.Content =
        PlayroomHomeUiState.Content(
            childName = "Maxine",
            subjects = subjects,
            quest = QuestUi(
                task = task,
                pawPrintsCompleted = completed,
                pawPrintTotal = 3,
                isComplete = isComplete,
                recommendedSubjectId = canonicalSubjects.first().id,
                buttonLabel = buttonLabel,
                buttonAction = buttonAction,
                godModeEnabled = godModeEnabled,
                playgroundUnlocked = playgroundUnlocked,
                sanctuaryComplete = sanctuaryComplete,
                targets = targets,
            ),
            wildlifeStickers = WildlifeStickersUi(collectedCount = 0, totalCount = 0),
            rangerDaysThisWeek = rangerDays,
            sanctuary = SanctuaryUi(
                nextPiece = SanctuaryPieceUi(
                    id = "sunny-meadow",
                    name = "Sunny Meadow",
                    description = "A bright place for Milo's friends.",
                    iconKey = "meadow",
                ),
            ),
        )

    /**
     * Explicit windows for the two home profiles under test. Pinning the size
     * keeps the layout contract independent of whatever display the emulator
     * happens to report, so the rail and bottom-nav branches are exercised on
     * purpose instead of one being inherited by accident.
     */
    private enum class HomeWindow(val width: Dp, val height: Dp) {
        /** Wide (>= 1100 dp): the navigation rail, no bottom bar. */
        RailWide(width = 1524.dp, height = 1016.dp),

        /** Compact width: the bottom navigation bar, no rail. */
        BottomNavNarrow(width = 411.dp, height = 891.dp),
    }

    /**
     * The device reports its own display, but production asks
     * [LocalConfiguration] for the window width before it decides the
     * wide-caregiver layout. Pin the configuration to the fixture window so the
     * suite proves the profile it names on every emulator (a 1066 dp CI AVD and
     * a 1524 dp tablet must agree), instead of inheriting the host display.
     */
    @Composable
    private fun windowConfiguration(window: HomeWindow): Configuration =
        Configuration(LocalConfiguration.current).apply {
            screenWidthDp = window.width.value.toInt()
            screenHeightDp = window.height.value.toInt()
            densityDpi = 160
        }

    /** One home screen inside an explicit, device-independent window. */
    @Composable
    private fun HomeSurface(
        state: PlayroomHomeUiState,
        window: HomeWindow,
        onSubjectClick: (String) -> Unit = {},
        onCollectionClick: () -> Unit = {},
        onTreatShopClick: () -> Unit = {},
        onQuestAction: (QuestAction) -> Unit = {},
        onParentsClick: () -> Unit = {},
        onVisitSanctuary: () -> Unit = {},
    ) {
        Box(Modifier.requiredSize(width = window.width, height = window.height)) {
            PlayroomHomeScreen(
                state = state,
                onSubjectClick = onSubjectClick,
                onQuestAction = onQuestAction,
                onQuestTargetClick = {},
                onHomeClick = {},
                onCollectionClick = onCollectionClick,
                onTreatShopClick = onTreatShopClick,
                onParentsClick = onParentsClick,
                onVisitSanctuary = onVisitSanctuary,
            )
        }
    }

    private fun setHome(
        state: PlayroomHomeUiState,
        window: HomeWindow = HomeWindow.RailWide,
        onSubjectClick: (String) -> Unit = {},
        onCollectionClick: () -> Unit = {},
        onTreatShopClick: () -> Unit = {},
        onQuestAction: (QuestAction) -> Unit = {},
        onParentsClick: () -> Unit = {},
        onVisitSanctuary: () -> Unit = {},
    ) {
        composeRule.setContent {
            CompositionLocalProvider(
                // 1 px per dp: the profile is the explicit window above, not the device.
                LocalConfiguration provides windowConfiguration(window),
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                HomeSurface(
                    state = state,
                    window = window,
                    onSubjectClick = onSubjectClick,
                    onCollectionClick = onCollectionClick,
                    onTreatShopClick = onTreatShopClick,
                    onQuestAction = onQuestAction,
                    onParentsClick = onParentsClick,
                    onVisitSanctuary = onVisitSanctuary,
                )
            }
        }
    }

    /**
     * The home body: the one scrollable that owns the home content. The
     * navigation rail also scrolls on wide windows, so "the scrollable node"
     * is ambiguous there — identify the body by the content it contains,
     * never by node order or `.first()`.
     */
    private fun homeBody() = composeRule.onNode(
        hasScrollAction() and hasAnyDescendant(hasTestTag(PlayroomHomeTestTags.TodayQuest)),
    )

    /**
     * The quest card, sanctuary board, and subject grid sit below the fold on
     * several profiles. Scroll the body until [text] is reachable before
     * visibility or click assertions.
     */
    private fun scrollTo(text: String) {
        homeBody().performScrollToNode(hasText(text))
        // performScrollToNode only guarantees the node is inside the scroll
        // container; finish by bringing it fully on screen so visibility and
        // click assertions are not decided by a half-clipped card.
        composeRule.onNodeWithText(text).performScrollTo()
    }

    @Test
    fun loadingStateExplainsWhatMiloIsDoing() {
        setHome(PlayroomHomeUiState.Loading)
        composeRule.onNodeWithText("Loading your adventures…").assertIsDisplayed()
        composeRule.onNodeWithText("Getting your adventures ready.").assertIsDisplayed()
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.Streak).assertCountEquals(0)
    }

    @Test
    fun errorStateDoesNotShowFabricatedStreakCard() {
        setHome(PlayroomHomeUiState.Error("We couldn't load your Playroom."))
        composeRule.onNodeWithText("We couldn't load your Playroom.").assertIsDisplayed()
        composeRule.onAllNodesWithTag(PlayroomHomeTestTags.Streak).assertCountEquals(0)
    }

    @Test
    fun gmrcIsDisplayedAndEnabledFromFirstSession() {
        setHome(stateFor(), window = HomeWindow.RailWide)
        scrollTo("GMRC")
        composeRule.onNodeWithText("GMRC").assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun allSixCanonicalSubjectsRender() {
        val lockedSubject = canonicalSubjects.first().copy(
            availability = SubjectAvailability.Locked,
            lockReason = "Complete 3 videos",
            completedVideos = 1,
            totalVideos = 5,
        )
        setHome(stateFor(subjects = listOf(lockedSubject) + canonicalSubjects.drop(1)), window = HomeWindow.RailWide)
        // Makabansa is the Matatag successor of Araling Panlipunan — legacy
        // AP lessons ship inside the Makabansa collection (2026-08-06 merge).
        // The grid is a plain Column: every card exists in the tree even when
        // off-screen, so existence proves all six render; scroll to verify the
        // bottom of the grid is actually reachable and displayed.
        scrollTo("GMRC")
        composeRule.onNodeWithText("GMRC").assertIsDisplayed()
        listOf("Mathematics", "English", "Science", "Filipino", "Makabansa", "GMRC")
            .forEach { composeRule.onNodeWithText(it).assertExists() }

        scrollTo("Mathematics")
        val lockedCard = composeRule.onNodeWithTag(PlayroomHomeTestTags.subject("mathematics"))
        lockedCard.assertIsNotEnabled()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Mathematics, Number Fun. Locked. Complete 3 videos."),
                ),
            )
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.StateDescription,
                    "1 of 5 videos",
                ),
            )
        // The wide card renders the bare lock reason; the prefixed sentence
        // belongs to the narrow card and is covered separately below. The
        // visible caption is the reason only — the video count is pinned above
        // as the exact accessible stateDescription.
        composeRule.onNodeWithText("Complete 3 videos").assertIsDisplayed()
        composeRule.onNodeWithText("Why it’s locked: Complete 3 videos").assertDoesNotExist()
    }

    @Test
    fun lockedSubjectExplainsWhyOnNarrowHome() {
        val lockedSubject = canonicalSubjects.first().copy(
            availability = SubjectAvailability.Locked,
            lockReason = "Complete 3 videos",
            completedVideos = 1,
            totalVideos = 5,
        )
        setHome(
            stateFor(subjects = listOf(lockedSubject) + canonicalSubjects.drop(1)),
            window = HomeWindow.BottomNavNarrow,
        )
        scrollTo("Mathematics")
        val lockedCard = composeRule.onNodeWithTag(PlayroomHomeTestTags.subject("mathematics"))
        lockedCard.assertIsNotEnabled()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Mathematics, Number Fun. Locked. Complete 3 videos."),
                ),
            )
        composeRule.onNodeWithText("Why it’s locked: Complete 3 videos").assertIsDisplayed()
        composeRule.onNodeWithText("1 of 5 videos").assertIsDisplayed()
    }

    @Test
    fun subjectHeadingAndWholeCardTargetAreDiscoverable() {
        var openedSubject: String? = null
        setHome(stateFor(), onSubjectClick = { openedSubject = it })

        composeRule.onNodeWithText("Explore subjects")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.SubjectGrid).assertExists()

        composeRule.onNodeWithTag(PlayroomHomeTestTags.subject("gmrc"))
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        composeRule.runOnIdle { assertEquals("gmrc", openedSubject) }
    }

    @Test
    fun finalSubjectAndBottomNavigationRemainReachableAtResponsiveWidthsAndLargeFont() {
        val width = mutableStateOf(360.dp)
        val fontScale = mutableFloatStateOf(1f)
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = fontScale.floatValue),
            ) {
                Box(Modifier.requiredSize(width = width.value, height = 720.dp)) {
                    PlayroomHomeScreen(
                        state = stateFor(),
                        onSubjectClick = {},
                        onQuestAction = {},
                        onQuestTargetClick = {},
                        onHomeClick = {},
                        onCollectionClick = {},
                        onParentsClick = {},
                    )
                }
            }
        }

        listOf(360.dp, 840.dp, 1100.dp).forEach { responsiveWidth ->
            listOf(1f, 1.3f).forEach { responsiveFontScale ->
                composeRule.runOnIdle {
                    width.value = responsiveWidth
                    fontScale.floatValue = responsiveFontScale
                }
                composeRule.waitForIdle()

                // The grid is vertical, so reachability is provided by the
                // existing home scroll rather than an invisible horizontal
                // gesture or a clipped map row.
                composeRule.onNodeWithTag(PlayroomHomeTestTags.SubjectsHeading)
                    .performScrollTo()
                    .assertIsDisplayed()
                composeRule.onNodeWithTag(PlayroomHomeTestTags.subject("gmrc"))
                    .performScrollTo()
                    .assertIsDisplayed()
                composeRule.onNodeWithTag(PlayroomHomeTestTags.Parents).assertIsDisplayed()
            }
        }
    }

    @Test
    fun compactLargeFontUsesFullWidthSubjectCardAndDisplaysBothSubjectLabels() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f),
            ) {
                Box(Modifier.requiredSize(width = 360.dp, height = 720.dp)) {
                    PlayroomHomeScreen(
                        state = stateFor(),
                        onSubjectClick = {},
                        onQuestAction = {},
                        onQuestTargetClick = {},
                        onHomeClick = {},
                        onCollectionClick = {},
                        onParentsClick = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Mathematics", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Number Fun", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()

        val gridBounds = composeRule.onNodeWithTag(PlayroomHomeTestTags.SubjectGrid)
            .fetchSemanticsNode()
            .boundsInRoot
        val cardBounds = composeRule.onNodeWithTag(PlayroomHomeTestTags.subject("mathematics"))
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(gridBounds.left, cardBounds.left, 0.5f)
        assertEquals(gridBounds.right, cardBounds.right, 0.5f)
    }

    @Test
    fun todaysQuestCopyRenders() {
        setHome(stateFor(2), window = HomeWindow.RailWide)
        scrollTo("Today’s mission")
        composeRule.onNodeWithText("Today’s mission").assertIsDisplayed()
        composeRule.onNodeWithText("Complete 3 learning adventures today.").assertIsDisplayed()
        composeRule.onNodeWithText("2 of 3 paws found").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Today's mission. 2 of 3 complete", useUnmergedTree = true)
            .assertHasClickAction()
        // Ron A: the wide reward row states the real entitlement — no
        // quest-grants-sticker claim.
        composeRule.onNodeWithText("Reward after all 3 adventures: a sanctuary piece + 5-minute play break")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Wildlife stickers").assertExists()
        composeRule.onNodeWithText("Continue").assertIsDisplayed()
    }

    @Test
    fun dailyQuestShowsItsRewardBeforeCompletionAndSanctuaryProgress() {
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow)
        composeRule.onNodeWithText("Reward after all 3 adventures: a sanctuary piece + 5-minute play break").assertExists()
        composeRule.onNodeWithContentDescription("Quest reward: one sanctuary piece and five minute play break").assertExists()
        composeRule.onNodeWithText("Wildlife Sanctuary").assertExists()
        composeRule.onNodeWithText("0 / 12 places added").assertExists()
        composeRule.onNodeWithText("Next place to add").assertExists()
        // The next piece name renders both on the board cell and in the
        // next-reward row — either is proof the preview surfaced it.
        composeRule.onAllNodesWithText("Sunny Meadow").assertAny(hasText("Sunny Meadow"))
    }

    @Test
    fun wideHomeRewardsTruthfullyWithoutInlineSanctuaryPreview() {
        var sanctuaryOpens = 0
        setHome(stateFor(), window = HomeWindow.RailWide, onVisitSanctuary = { sanctuaryOpens++ })
        // Ron A: the wide reward row states the real entitlement before completion.
        composeRule.onNodeWithText("Reward after all 3 adventures: a sanctuary piece + 5-minute play break")
            .assertExists()
        composeRule.onNodeWithContentDescription(
            "Quest reward: one sanctuary piece and five minute play break",
        ).assertExists()
        // Ron B: wide is route-only Sanctuary — no inline count, fraction or
        // next-piece preview, and no preview earn hint.
        composeRule.onAllNodesWithText("Wildlife Sanctuary").assertCountEquals(0)
        composeRule.onAllNodesWithText("0 / 12 places added").assertCountEquals(0)
        composeRule.onAllNodesWithText("Next place to add").assertCountEquals(0)
        composeRule.onAllNodesWithText("Sunny Meadow").assertCountEquals(0)
        composeRule.onAllNodesWithText("Build your sanctuary by finishing today’s 3 lessons.").assertCountEquals(0)
        composeRule.onAllNodesWithText("Open Field Guide").assertCountEquals(0)
        // The existing destination stays reachable from the wide rail.
        composeRule.onNodeWithText("Sanctuary").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(1, sanctuaryOpens)
    }

    @Test
    fun sanctuaryExplainsItsNextRewardInsteadOfRepeatingStickerSlots() {
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow)
        composeRule.onNodeWithText("Build your sanctuary by finishing today’s 3 lessons.").assertExists()
        composeRule.onAllNodesWithText("Complete today's learning adventures to grow it.").assertCountEquals(0)
        composeRule.onNodeWithText("Wildlife Stickers").assertExists()
        composeRule.onNodeWithText("Open Field Guide").assertHasClickAction()
    }

    @Test
    fun completeSanctuaryShowsCompletionWithoutAnEarnHint() {
        // God mode (or genuinely finishing all 12 places) renders the same
        // complete state: nextPiece is null and every place is earned. The
        // earn hint must disappear — telling a child to "finish 3 lessons to
        // add this place" under "your home is complete" is contradictory.
        setHome(
            stateFor().copy(
                sanctuary = SanctuaryUi(
                    earnedPieces = 12,
                    visiblePieces = emptyList(),
                    nextPiece = null,
                    totalPieces = 12,
                ),
            ),
            window = HomeWindow.BottomNavNarrow,
        )
        composeRule.onNodeWithText("12 / 12 places added").assertExists()
        composeRule.onNodeWithText("Your sanctuary is complete! You built every place.").assertExists()
        composeRule.onAllNodesWithText("Finish all 3 lessons in Today’s mission to add this place.").assertCountEquals(0)
    }

    @Test
    fun wideCompleteSanctuaryStaysRouteOnly() {
        var sanctuaryOpens = 0
        setHome(
            stateFor().copy(
                sanctuary = SanctuaryUi(
                    earnedPieces = 12,
                    visiblePieces = emptyList(),
                    nextPiece = null,
                    totalPieces = 12,
                ),
            ),
            window = HomeWindow.RailWide,
            onVisitSanctuary = { sanctuaryOpens++ },
        )
        composeRule.onAllNodesWithText("12 / 12 places added").assertCountEquals(0)
        composeRule.onAllNodesWithText("Next place to add").assertCountEquals(0)
        composeRule.onAllNodesWithText("Finish all 3 lessons in Today’s mission to add this place.").assertCountEquals(0)
        composeRule.onNodeWithText("Sanctuary").assertHasClickAction().performClick()
        composeRule.waitForIdle()
        assertEquals(1, sanctuaryOpens)
    }

    @Test
    fun homepageDoesNotDuplicateTheDailyQuestStartAction() {
        setHome(stateFor())
        composeRule.onAllNodesWithText("Start here!").assertCountEquals(0)
        composeRule.onAllNodesWithText("Start your first adventure").assertCountEquals(0)
    }

    @Test
    fun treatShopEntryPointInvokesCallback() {
        var opens = 0
        // The Workshop entry lives on the Sanctuary preview, which is the
        // narrow/stacked Home surface (Ron B keeps wide route-only).
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow, onTreatShopClick = { opens++ })
        // The sanctuary card sits below the fold and its children report no
        // bounds until scrolled into view. The workshop entry is the last
        // child of that card, so scroll the stickers section (just below it)
        // into view first — then the button is placed and clickable.
        composeRule.onNodeWithContentDescription("Sanctuary Workshop")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, opens) }
    }

    @Test
    fun ownedKeepsakesAreVisibleOnHome() {
        setHome(
            stateFor().copy(
                ownedKeepsakes = listOf(
                    KeepsakeUi(itemId = "fish-treat-basket", name = "Fish Treat Basket", iconKey = "basket"),
                ),
            ),
            window = HomeWindow.BottomNavNarrow,
        )
        composeRule.onNodeWithText("Today’s decorations").assertIsDisplayed()
        composeRule.onNodeWithText("Fish Treat Basket").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sanctuary keepsake: Fish Treat Basket").assertIsDisplayed()
    }

    @Test
    fun wideOwnedKeepsakesUseTheSameStrip() {
        // Ron C: the wide header renders the same owned-keepsakes strip the
        // narrow header uses — no Sanctuary-shelf substitute.
        setHome(
            stateFor().copy(
                ownedKeepsakes = listOf(
                    KeepsakeUi(itemId = "fish-treat-basket", name = "Fish Treat Basket", iconKey = "basket"),
                ),
            ),
            window = HomeWindow.RailWide,
        )
        composeRule.onNodeWithText("Today’s decorations").assertIsDisplayed()
        composeRule.onNodeWithText("Fish Treat Basket").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sanctuary keepsake: Fish Treat Basket").assertIsDisplayed()
    }

    @Test
    fun noKeepsakesMeansNoStrip() {
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow)
        composeRule.onAllNodesWithText("Today’s decorations").assertCountEquals(0)
    }

    @Test
    fun noKeepsakesMeansNoStripOnWideHome() {
        setHome(stateFor(), window = HomeWindow.RailWide)
        composeRule.onAllNodesWithText("Today’s decorations").assertCountEquals(0)
    }

    @Test
    fun questPresentationCoversCompletePlaygroundParentAndNoTargetStates() {
        val state = mutableStateOf<PlayroomHomeUiState>(stateFor())
        // §4: the profile stays explicit even in a mutable-state recomposition
        // sweep — this test previously bypassed the window wrapper and inherited
        // whatever display the device reported.
        composeRule.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides windowConfiguration(HomeWindow.RailWide),
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                Box(Modifier.requiredSize(HomeWindow.RailWide.width, HomeWindow.RailWide.height)) {
                    PlayroomHomeScreen(
                        state = state.value,
                        onSubjectClick = {},
                        onQuestAction = {},
                        onQuestTargetClick = {},
                        onHomeClick = {},
                        onCollectionClick = {},
                        onParentsClick = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest).assertExists()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak, useUnmergedTree = true).assertExists()
        canonicalSubjects.forEach { subject ->
            composeRule.onNodeWithTag(PlayroomHomeTestTags.subject(subject.id)).assertExists()
        }
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Collection).assertHasClickAction()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Parents).assertHasClickAction()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.SelectedNavigation).assertIsSelected()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Collection).assertIsNotSelected()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Parents).assertIsNotSelected()

        // No-target state: the card remains actionable without inventing a
        // target row; the visible action is still the quest state-machine
        // action supplied by the caller.
        composeRule.onNodeWithContentDescription("Today's mission. 0 of 3 complete", useUnmergedTree = true)
            .assertHasClickAction()

        composeRule.runOnIdle {
            state.value = stateFor(
                completed = 3,
                task = QuestTaskCopy.CompleteToday,
                isComplete = true,
                buttonLabel = QuestButtonLabel.OpenSanctuary,
                buttonAction = QuestAction.ViewReward,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Today’s mission is complete — your sanctuary is growing!").assertExists()
        composeRule.onNodeWithText("Open Sanctuary").assertExists()
        // §4 completed row: the progress sentence stays truthful and complete;
        // the reward row states the actual piece entitlement (Ron A).
        composeRule.onNodeWithText("All 3 paws found!").assertExists()
        composeRule.onNodeWithText("Reward earned: a sanctuary piece + 5-minute play break").assertExists()
        composeRule.onNodeWithContentDescription("Reward earned: sanctuary piece and five minute play break")
            .assertExists()

        composeRule.runOnIdle {
            state.value = stateFor(
                completed = 3,
                task = QuestTaskCopy.CompleteToday,
                isComplete = true,
                buttonLabel = QuestButtonLabel.OpenPlayground,
                buttonAction = QuestAction.OpenPlayground,
                playgroundUnlocked = true,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open Playground").assertExists()
        composeRule.onNodeWithContentDescription("Today's mission. 3 of 3 complete", useUnmergedTree = true)
            .assertHasClickAction()

        composeRule.runOnIdle {
            state.value = stateFor(
                task = QuestTaskCopy.ParentMode,
                buttonLabel = QuestButtonLabel.OpenPlayground,
                buttonAction = QuestAction.OpenPlayground,
                godModeEnabled = true,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Parent mode: the Playground and all rewards are unlocked!").assertExists()
        composeRule.onNodeWithText("Open Playground").assertExists()
        // §3 row 1: parent mode never claims a sticker piece.
        composeRule.onNodeWithText("Parent mode: Playground and all rewards are unlocked.").assertExists()
        composeRule.onNodeWithContentDescription(
            "Parent mode: Playground and all rewards are unlocked. No quest completion is required.",
        ).assertExists()

        // §3 row 2: unavailable keeps the honest reason and the retry action.
        composeRule.runOnIdle {
            state.value = stateFor(
                task = QuestTaskCopy.Unavailable,
                isComplete = false,
                buttonLabel = QuestButtonLabel.Retry,
                buttonAction = QuestAction.RetryMission,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Video mission reward details will appear when the video list is ready.").assertExists()
        composeRule.onNodeWithContentDescription("Video mission unavailable until the video catalog is ready")
            .assertExists()
        composeRule.onNodeWithText("Try again").assertExists()

        // §3 row 3: a complete sanctuary promises only the five-minute break,
        // even when the quest itself is also complete (precedence).
        composeRule.runOnIdle {
            state.value = stateFor(
                task = QuestTaskCopy.CompleteToday,
                completed = 3,
                isComplete = true,
                sanctuaryComplete = true,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Reward: a 5-minute play break — your sanctuary is complete!").assertExists()
        composeRule.onNodeWithContentDescription("Reward: five minute play break; your sanctuary is complete")
            .assertExists()
        composeRule.onAllNodesWithText("Reward earned: a sanctuary piece + 5-minute play break").assertCountEquals(0)
    }

    @Test
    fun widePendingSanctuaryCompletePromisesOnlyTheFiveMinuteBreak() {
        setHome(
            stateFor(
                task = QuestTaskCopy.IncompleteToday,
                completed = 0,
                isComplete = false,
                sanctuaryComplete = true,
            ),
            window = HomeWindow.RailWide,
        )
        // §3 row 3 outranks the pending row: once the sanctuary is complete the
        // only remaining promise is the five-minute break — no piece may be
        // claimed in any form while the quest is still pending.
        scrollTo("Reward: a 5-minute play break — your sanctuary is complete!")
        composeRule.onNodeWithText("Reward: a 5-minute play break — your sanctuary is complete!")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Reward: five minute play break; your sanctuary is complete",
        ).assertExists()
        composeRule.onAllNodesWithText(
            "Reward after all 3 adventures: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)
        composeRule.onAllNodesWithText(
            "Reward earned: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)
    }

    @Test
    fun wideParentSanctuaryCompleteShowsAccessNotAPiece() {
        setHome(
            stateFor(godModeEnabled = true, sanctuaryComplete = true),
            window = HomeWindow.RailWide,
        )
        // §3 row 1 outranks every reward row: parent mode states access only —
        // not even the sanctuary-complete line survives, and no piece promise
        // may appear while parent mode is on.
        scrollTo("Parent mode: Playground and all rewards are unlocked.")
        composeRule.onNodeWithText("Parent mode: Playground and all rewards are unlocked.")
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Parent mode: Playground and all rewards are unlocked. No quest completion is required.",
        ).assertExists()
        composeRule.onAllNodesWithText(
            "Reward after all 3 adventures: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)
        composeRule.onAllNodesWithText(
            "Reward earned: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)
        composeRule.onAllNodesWithText(
            "Reward: a 5-minute play break — your sanctuary is complete!",
        ).assertCountEquals(0)
    }

    @Test
    fun wideRewardRowRecomposesBetweenPieceSanctuaryAndParentStates() {
        val state = mutableStateOf<PlayroomHomeUiState>(stateFor())
        // §3/§4: the reward row must re-derive on every state transition — one
        // composition, mutable state, and the exact §3 rows re-asserted at each
        // step in both directions.
        composeRule.setContent {
            CompositionLocalProvider(
                // Pin the configuration to the fixture window so the normal-wide
                // reward copy is proven on every emulator (Cody badd3c7b).
                LocalConfiguration provides windowConfiguration(HomeWindow.RailWide),
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                Box(
                    Modifier.requiredSize(
                        width = HomeWindow.RailWide.width,
                        height = HomeWindow.RailWide.height,
                    ),
                ) {
                    PlayroomHomeScreen(
                        state = state.value,
                        onSubjectClick = {},
                        onQuestAction = {},
                        onQuestTargetClick = {},
                        onHomeClick = {},
                        onCollectionClick = {},
                        onParentsClick = {},
                    )
                }
            }
        }

        // Baseline: pending task with a piece available shows the piece promise.
        scrollTo("Reward after all 3 adventures: a sanctuary piece + 5-minute play break")
        composeRule.onNodeWithText(
            "Reward after all 3 adventures: a sanctuary piece + 5-minute play break",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Quest reward: one sanctuary piece and five minute play break",
        ).assertExists()
        composeRule.onAllNodes(
            hasContentDescription("Reward: five minute play break; your sanctuary is complete"),
        ).assertCountEquals(0)

        // pending -> pending + sanctuaryComplete: §3 row 3 replaces the promise
        // in place; the piece row must be gone from the same composition.
        composeRule.runOnIdle { state.value = stateFor(sanctuaryComplete = true) }
        composeRule.waitForIdle()
        scrollTo("Reward: a 5-minute play break — your sanctuary is complete!")
        composeRule.onNodeWithText(
            "Reward: a 5-minute play break — your sanctuary is complete!",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Reward: five minute play break; your sanctuary is complete",
        ).assertExists()
        composeRule.onAllNodes(
            hasContentDescription("Quest reward: one sanctuary piece and five minute play break"),
        ).assertCountEquals(0)
        composeRule.onAllNodesWithText(
            "Reward after all 3 adventures: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)

        // pending + sanctuary -> completed + sanctuary: §3 row 3 persists across
        // completion — the sanctuary-complete row outranks the earned row.
        composeRule.runOnIdle {
            state.value = stateFor(completed = 3, isComplete = true, sanctuaryComplete = true)
        }
        composeRule.waitForIdle()
        scrollTo("Reward: a 5-minute play break — your sanctuary is complete!")
        composeRule.onNodeWithText(
            "Reward: a 5-minute play break — your sanctuary is complete!",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Reward: five minute play break; your sanctuary is complete",
        ).assertExists()
        composeRule.onAllNodesWithText(
            "Reward earned: a sanctuary piece + 5-minute play break",
        ).assertCountEquals(0)

        // completed + sanctuary -> parent mode: §3 row 1 (access copy) replaces
        // the reward row; no reward promise survives the transition.
        composeRule.runOnIdle {
            state.value = stateFor(godModeEnabled = true, sanctuaryComplete = true)
        }
        composeRule.waitForIdle()
        scrollTo("Parent mode: Playground and all rewards are unlocked.")
        composeRule.onNodeWithText(
            "Parent mode: Playground and all rewards are unlocked.",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Parent mode: Playground and all rewards are unlocked. No quest completion is required.",
        ).assertExists()
        composeRule.onAllNodes(
            hasContentDescription("Reward: five minute play break; your sanctuary is complete"),
        ).assertCountEquals(0)
        composeRule.onAllNodesWithText(
            "Reward: a 5-minute play break — your sanctuary is complete!",
        ).assertCountEquals(0)

        // parent -> pending with a piece available: the promise returns, proving
        // the row recomposes in both directions within one composition.
        composeRule.runOnIdle { state.value = stateFor() }
        composeRule.waitForIdle()
        scrollTo("Reward after all 3 adventures: a sanctuary piece + 5-minute play break")
        composeRule.onNodeWithText(
            "Reward after all 3 adventures: a sanctuary piece + 5-minute play break",
        ).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "Quest reward: one sanctuary piece and five minute play break",
        ).assertExists()
        composeRule.onAllNodes(
            hasContentDescription("Reward: five minute play break; your sanctuary is complete"),
        ).assertCountEquals(0)
    }

    @Test
    fun primaryActionsHaveTalkBackLabels() {
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow)
        listOf("Sanctuary Workshop", "Collection", "Parents, locked").forEach { label ->
            composeRule.onNodeWithContentDescription(label, useUnmergedTree = true).assertHasClickAction()
        }
    }

    @Test
    fun widePrimaryActionsHaveTalkBackLabels() {
        setHome(stateFor(), window = HomeWindow.RailWide)
        listOf("Collection", "Parents, locked").forEach { label ->
            composeRule.onNodeWithContentDescription(label, useUnmergedTree = true).assertHasClickAction()
        }
        // Ron B: the rail is the only Sanctuary route on normal wide Home.
        composeRule.onNodeWithText("Sanctuary").assertHasClickAction()
        // The preview workshop entry is not part of normal wide Home.
        composeRule.onAllNodes(hasContentDescription("Sanctuary Workshop"), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun wideRailSanctuaryIsVisibleLabelledAndOpensTheDestinationOnce() {
        var sanctuaryOpens = 0
        setHome(stateFor(), window = HomeWindow.RailWide, onVisitSanctuary = { sanctuaryOpens++ })
        // §4 Workshop/normal-wide: the rail destination must be visible,
        // TalkBack-labelled and open the existing Sanctuary destination exactly
        // once. A narrow-only pass does not cover this path.
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Sanctuary)
            .assertIsDisplayed()
            .assertHasClickAction()
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.ContentDescription,
                    listOf("Wildlife Sanctuary"),
                ),
            )
            .performClick()
        composeRule.runOnIdle { assertEquals(1, sanctuaryOpens) }
        // Route-only stays route-only: no inline preview earned its way in
        // alongside the rail.
        composeRule.onAllNodesWithText("Next place to add").assertCountEquals(0)
        composeRule.onAllNodesWithText("0 / 12 places added").assertCountEquals(0)
        composeRule.onAllNodes(hasContentDescription("Sanctuary Workshop"), useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun wideEmptyKeepsakesReserveNoStripHeight() {
        // §4 empty-keepsakes row: no heading and no reserved phantom height.
        // Measure the mission card with the strip present, then with the list
        // empty. The populated case must sit strictly lower — that only holds
        // when the empty case reserves no vertical space of its own.
        val keepsakes = mutableStateOf(
            listOf(KeepsakeUi(itemId = "fish-treat-basket", name = "Fish Treat Basket", iconKey = "basket")),
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalConfiguration provides windowConfiguration(HomeWindow.RailWide),
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                HomeSurface(
                    state = stateFor().copy(ownedKeepsakes = keepsakes.value),
                    window = HomeWindow.RailWide,
                )
            }
        }
        composeRule.onNodeWithText("Today’s decorations").assertIsDisplayed()
        val populatedTop = composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest)
            .fetchSemanticsNode().boundsInRoot.top

        composeRule.runOnIdle { keepsakes.value = emptyList() }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Today’s decorations").assertCountEquals(0)
        val emptyTop = composeRule.onNodeWithTag(PlayroomHomeTestTags.TodayQuest)
            .fetchSemanticsNode().boundsInRoot.top
        assertTrue(
            "empty keepsakes reserved the strip's height: populated=$populatedTop empty=$emptyTop",
            emptyTop < populatedTop,
        )
    }

    @Test
    fun collectionNavigationInvokesCallback() {
        var opens = 0
        setHome(stateFor(), onCollectionClick = { opens++ })
        composeRule.onNodeWithText("Collection").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(1, opens)
        composeRule.onAllNodesWithText("Avatars").assertCountEquals(0)
        composeRule.onAllNodesWithText("Coming soon").assertCountEquals(0)
    }

    @Test
    fun gmrcClickNavigates() {
        var clicks = 0
        setHome(stateFor(), window = HomeWindow.BottomNavNarrow, onSubjectClick = { clicks++ })
        scrollTo("GMRC")
        composeRule.onNodeWithText("GMRC").performClick()
        composeRule.waitForIdle()
        assertTrue(clicks > 0)
    }

    @Test
    fun greetingUsesChildName() {
        // Both profiles in one tree: the narrow header greets the child by name,
        // the wide header uses its time-of-day copy. The wide copy is checked
        // against the contract's three allowed greetings rather than by calling
        // the production formatter, so no wall-clock boundary can flake it.
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1f),
            ) {
                Column {
                    HomeSurface(stateFor(), HomeWindow.BottomNavNarrow)
                    HomeSurface(stateFor(), HomeWindow.RailWide)
                }
            }
        }

        composeRule.onNodeWithText("Hi, Maxine!").assertIsDisplayed()

        val wideGreetings = listOf(
            "Good morning, Maxine",
            "Good afternoon, Maxine",
            "Good evening, Maxine",
        )
        val rendered = wideGreetings.filter { greeting ->
            composeRule.onAllNodesWithText(greeting).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(
            "Expected exactly one wide greeting carrying the child name; saw $rendered",
            1,
            rendered.size,
        )
        composeRule.onNodeWithText(rendered.single()).assertIsDisplayed()
    }

    @Test
    fun learningStreakZeroStateExplainsWhatToDo() {
        setHome(stateFor(rangerDays = emptySet()))

        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithText("No learning days yet.", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "No learning days yet. Finish a daily quest to light up a paw.",
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun learningStreakPositiveStateShowsNumberAndMeaning() {
        setHome(stateFor(rangerDays = java.time.DayOfWeek.entries.toSet()))

        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak)
            .assertIsDisplayed()
            .assertHasClickAction()
        composeRule.onNodeWithText("7 days learning", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(
            "7 days learning. Finish a daily quest to light up a paw.",
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun learningStreakTapOpensChildExplanationNotParentDashboard() {
        var parentClicks = 0
        setHome(stateFor(rangerDays = java.time.DayOfWeek.entries.toSet()), onParentsClick = { parentClicks++ })

        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak).performClick()
        composeRule.onNodeWithText("Your Ranger days").assertIsDisplayed()
        composeRule.onNodeWithText("Got it").performClick()
        composeRule.runOnIdle { assertEquals(0, parentClicks) }
    }

    @Test
    fun learningStreakDialogUsesSingularCopyForOneDay() {
        setHome(stateFor(rangerDays = setOf(java.time.DayOfWeek.WEDNESDAY)))

        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak).performClick()
        composeRule.onNodeWithText(
            "You finished a quest on 1 day this week. Days you miss just stay unfilled — you never lose a paw.",
        ).assertIsDisplayed()
    }

    @Test
    fun learningStreakReducedMotionStillRendersWithoutCelebrationRequirement() {
        composeRule.setContent {
            CompositionLocalProvider(LocalAnimationsDisabled provides true) {
                PlayroomHomeScreen(
                    state = stateFor(rangerDays = java.time.DayOfWeek.entries.toSet()),
                    onSubjectClick = {},
                    onQuestAction = {},
                    onQuestTargetClick = {},
                    onHomeClick = {},
                    onCollectionClick = {},
                    onParentsClick = {},
                )
            }
        }

        composeRule.onNodeWithText("7 days learning", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag(PlayroomHomeTestTags.Streak).assertHasClickAction()
    }

    @Test
    fun sanctuaryActionsRemainReachableAt360x480WithLargeFont() {
        val state = stateFor()
        var visitedSanctuary = false
        var openedJournal = false

        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                Box(Modifier.requiredSize(360.dp, 480.dp)) {
                    PlayroomHomeScreen(
                        state = state,
                        onSubjectClick = {},
                        onQuestAction = {},
                        onQuestTargetClick = {},
                        onHomeClick = {},
                        onCollectionClick = {},
                        onParentsClick = {},
                        onVisitSanctuary = { visitedSanctuary = true },
                        onOpenJournal = { openedJournal = true },
                    )
                }
            }
        }

        composeRule
            .onNodeWithText("Visit Sanctuary / Bisitahin ang Santuwaryo")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule
            .onNodeWithText("Ranger Journal / Talaan ng Ranger")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()

        assertTrue(visitedSanctuary)
        assertTrue(openedJournal)
    }
}
