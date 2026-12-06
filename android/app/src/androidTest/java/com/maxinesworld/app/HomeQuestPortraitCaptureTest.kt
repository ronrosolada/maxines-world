package com.maxinesworld.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurechildhome.*
import org.junit.Rule
import org.junit.Test

/**
 * Real-window Home quest fixture for the §6 capture rows (T20).
 *
 * The harness sets `wm size`/`wm density`; nothing here fakes density or insets.
 * Run with `-e capture true` and the test parks the composed window for 20 s so
 * the host can take `uiautomator dump` + `screencap` on this exact frame (it
 * writes `t20-ready` to the app's external files dir as the signal). Without the
 * argument it is a cheap smoke test and does not slow the normal suite.
 */
class HomeQuestPortraitCaptureTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun homeCapture() {
        compose.setContent {
            MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
                PlayroomHomeScreen(
                    state = PlayroomHomeUiState.Content(
                        childName = "Maxine",
                        subjects = canonicalSubjects.map { it.copy(completedVideos = 0, totalVideos = 4) },
                        quest = QuestUi(
                            task = QuestTaskCopy.IncompleteToday,
                            pawPrintsCompleted = 0, pawPrintTotal = 4,
                            recommendedSubjectId = "gmrc",
                            buttonLabel = QuestButtonLabel.StartQuest,
                            targets = listOf(
                                QuestTargetUi("home-practice-1", "Home Mission: Good morning", "gmrc", "GMRC", 300, "5 min", false, type = QuestTargetType.HOME_PRACTICE),
                                QuestTargetUi("video-1", "Natatanging Kakayahan", "gmrc", "GMRC", 1267, "21:07", false),
                                QuestTargetUi("arena:math", "Grade 3 Math", "mathematics", "Mathematics", 0, "", false, type = QuestTargetType.ARENA, arenaPackId = "math"),
                                QuestTargetUi("arena:science", "Grade 3 Science", "science", "Science", 0, "", false, type = QuestTargetType.ARENA, arenaPackId = "science"),
                            ),
                        ),
                        wildlifeStickers = WildlifeStickersUi(2, 12),
                    ),
                    onSubjectClick = {}, onQuestAction = {}, onQuestTargetClick = {},
                    onHomeClick = {}, onCollectionClick = {}, onParentsClick = {},
                )
            }
        }
        compose.waitForIdle()
        if (InstrumentationRegistry.getArguments().getString("capture") != "true") return
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        java.io.File(context.getExternalFilesDir(null), "t20-ready").writeText("ready")
        Thread.sleep(20_000)
    }
}
