package com.maxinesworld.featurechildhome

import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.isWide
import com.maxinesworld.coredesignsystem.windowProfileForWidth
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * T02 — Home's width class must be the shared ladder, not a second copy of it (F15).
 *
 * Every width from 400 to 1300 dp at 1 dp resolution: Home calls a width Wide
 * exactly when the design-system ladder does. Any divergence means the
 * delegation was written wrong.
 */
class HomeWindowProfileAgreementTest {

    @Test
    fun homeAgreesWithTheSharedLadderAcrossAllWidths() {
        val divergences = (400..1300).filter { w ->
            windowProfileForWidth(w.dp).isWide != (homeWidthClassFor(w.dp) == HomeWidthClass.Wide)
        }
        assertEquals(
            "widths where isWide and homeWidthClassFor disagree: " +
                divergences.take(20).joinToString { "${it}dp" } +
                if (divergences.size > 20) " … (${divergences.size} total)" else "",
            emptyList<Int>(),
            divergences,
        )
    }
}
