package com.maxinesworld.featurechildhome

import androidx.compose.ui.unit.dp
import com.maxinesworld.featurerewards.HabitatAnchor
import org.junit.Assert.assertTrue
import org.junit.Test

class SanctuaryResidentLayoutTest {
    private val anchors = listOf(
        HabitatAnchor(0.05f, 0.05f, 0.8f, 0f, 0.2f),
        HabitatAnchor(0.5f, 0.5f, 1.0f, 1f, 0.5f),
        HabitatAnchor(0.95f, 0.95f, 1.6f, 2f, 0.9f),
        HabitatAnchor(0.2f, 0.9f, 0.6f, 3f, 0.3f),
    )

    @Test
    fun `every resident stays between the top bar and the treat bar at 640x360`() {
        val width = 640.dp
        val height = 360.dp
        val careBar = 96.dp
        val bottomLimit = height - careBar - 74.dp

        anchors.forEach { anchor ->
            val layout = sanctuaryResidentLayout(anchor, width, height, careBar)
            assertTrue("left < 0 for $anchor", layout.left.value >= 0f)
            assertTrue("right overflow for $anchor", layout.left + layout.size <= width)
            assertTrue("top under controls for $anchor", layout.top.value >= 96f)
            assertTrue(
                "bottom ${layout.top + layout.size} passes the bar at $bottomLimit for $anchor",
                layout.top + layout.size <= bottomLimit,
            )
        }
    }

    @Test
    fun `resident size follows the smaller dimension and is capped`() {
        val small = sanctuaryResidentLayout(anchors[2], 640.dp, 360.dp, 96.dp)
        val phone = sanctuaryResidentLayout(anchors[2], 411.dp, 891.dp, 96.dp)
        val tablet = sanctuaryResidentLayout(anchors[2], 1280.dp, 800.dp, 96.dp)

        assertTrue("landscape animal must shrink", small.size < phone.size)
        assertTrue("phone animal must stay tappable", phone.size.value >= 72f)
        assertTrue("tablet animal must be capped", tablet.size.value <= 420f)
    }

    @Test
    fun `a too-short window still produces a tappable in-bounds layout`() {
        val layout = sanctuaryResidentLayout(anchors[1], 640.dp, 240.dp, 120.dp)
        assertTrue(layout.size.value >= 72f)
        assertTrue(layout.left.value >= 0f)
        assertTrue(layout.top.value >= 96f)
    }
}
