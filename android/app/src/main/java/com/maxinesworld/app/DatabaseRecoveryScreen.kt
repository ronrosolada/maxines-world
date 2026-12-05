package com.maxinesworld.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors

/**
 * WP2: shown instead of the child UI when the startup guard confirmed a corrupt
 * database. It never deletes anything and gives the caregiver a next step.
 */
@Composable
fun DatabaseRecoveryScreen(modifier: Modifier = Modifier) {
    val backdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to Coral,
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdrop)
            .padding(horizontal = 32.dp, vertical = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        HeroCard(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
            contentPadding = PaddingValues(32.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "\uD83D\uDD12",
                    style = PlayType.Display,
                )
                Text(
                    text = "Something went wrong with Maxine's saved progress. Please ask a grown-up. Nothing has been deleted.",
                    style = PlayType.CardTitle,
                    color = Ink,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "For the grown-up: the progress file is still on this tablet. " +
                        "Don't uninstall the app or clear its storage — send the database to Ron so it can be repaired.",
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}