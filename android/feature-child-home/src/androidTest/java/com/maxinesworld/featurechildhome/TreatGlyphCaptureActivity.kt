package com.maxinesworld.featurechildhome

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.featurerewards.*

/** Exported only in the test APK, for external UIAutomator measurements after the runner exits. */
class TreatGlyphCaptureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaxinesWorldTheme {
                LivingSanctuaryScreen(
                    scene = SanctuaryScene(SanctuarySpeciesCatalog.species.take(4).mapIndexed { i, animal ->
                        SanctuaryResident(animal, animal.primaryHabitatId,
                            HabitatAnchor(.18f + .22f * i, .55f, .3f, i.toFloat(), .5f))
                    }), onBack = {},
                )
            }
        }
    }
}
