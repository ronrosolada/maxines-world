package com.maxinesworld.featurechildhome

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source contract complements real-window rendering and semantics instrumentation. */
class QuestPrizeFrameContractTest {
    @Test fun pendingPrizeHasStaticCollectibleFrameAndState() {
        val source = File("src/main/java/com/maxinesworld/featurechildhome/TodayQuestCard.kt").readText()
        assertTrue("Pending prize needs a 48 dp badge", source.contains("size(48.dp)"))
        assertTrue(source.contains("background(PlayroomColors.StickerWonStart, CircleShape)"))
        assertTrue(source.contains("1.5.dp.toPx()"))
        assertTrue(source.contains("PathEffect.dashPathEffect"))
        assertTrue(source.contains("PlayroomColors.StickerLockedBorder"))
        assertTrue(source.contains("ColorFilter.tint(PlayroomColors.StickerLockedText)"))
        assertTrue(source.contains("0.75f"))
        assertTrue(source.contains("Tamaraw sticker: earned"))
        assertTrue(source.contains("Tamaraw sticker: not yet earned"))
        assertFalse("Remove the washed-out grayscale prize", source.contains("grayscaleFilter"))
    }
}
