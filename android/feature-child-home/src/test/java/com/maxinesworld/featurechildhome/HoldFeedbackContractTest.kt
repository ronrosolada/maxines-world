package com.maxinesworld.featurechildhome

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldFeedbackContractTest {
    private val hold = File("src/main/java/com/maxinesworld/featurechildhome/TodayQuestCard.kt")
        .readText().substringAfter("fun HoldToConfirmButton(")

    @Test fun progressUsesClippedGoldFaceRatherThanBottomSliver() {
        assertFalse("Hold feedback is still a 6 dp bottom LinearProgressIndicator only",
            hold.contains("LinearProgressIndicator("))
        assertTrue(hold.contains("SunshineGold.copy(alpha = 0.35f)"))
        assertTrue(hold.contains("fillMaxWidth(progress.value)"))
        assertTrue(hold.contains("fillMaxHeight()"))
    }

    @Test fun feedbackRespectsMotionSettingAndSharedPopDuration() {
        assertTrue("Hold feedback must read the reduced-motion setting", hold.contains("LocalAnimationsDisabled.current"))
        assertTrue("Confirmation pop uses the shared duration", hold.contains("DelightMotion.CheckPopMs"))
        assertTrue("Reduced motion must use snap", hold.contains("snap()"))
        assertTrue("Reduced motion must still wait for the hold duration", hold.contains("delay(holdMillis.toLong())"))
    }
}
