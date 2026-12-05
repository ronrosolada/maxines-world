package com.maxinesworld.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.maxinesworld.app.ui.theme.Baloo2
import com.maxinesworld.app.ui.theme.Nunito
import com.maxinesworld.coredesignsystem.components.HeroCard
import com.maxinesworld.coredesignsystem.components.PlayErrorCard
import com.maxinesworld.coredesignsystem.components.PlayLessonDownloadErrorRow
import com.maxinesworld.coredesignsystem.components.PlayLessonDownloadingRow
import com.maxinesworld.coredesignsystem.components.PlayLoadingPanel
import com.maxinesworld.coredesignsystem.components.PlayLockedSubjectCard
import com.maxinesworld.coredesignsystem.components.PlayOfflineChip
import com.maxinesworld.coredesignsystem.components.PlayPreviewModeBanner
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlayProgressBar
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayStaleBanner
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StarsPill
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.StreakPill
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.theme.Cream
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.MaxinesWorldTheme
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.VillageTeal

@Preview(name = "R01 tokens", widthDp = 1200, heightDp = 800, showBackground = true)
@Composable
private fun PlayroomTokensPreview() {
    MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Cream)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PlayTopBar(
                title = "Today",
                eyebrow = "TODAY",
                onBack = {},
                right = { StarsPill(starBalance = 240) },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PlayPrimaryButton(text = "Start", onClick = {})
                PlayPrimaryButton(text = "Claim", onClick = {}, gold = true)
                PlaySecondaryButton(text = "Hint", onClick = {})
                PlayPrimaryButton(text = "Locked", onClick = {}, enabled = false)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StreakPill(count = 5, label = "day streak")
                StatusChip(text = "Done", kind = StatusChipKind.Success)
                StatusChip(text = "New", kind = StatusChipKind.Reward)
                StatusChip(text = "Preview", kind = StatusChipKind.NeutralDark)
            }
            PlayProgressBar(progress = 0.68f, accent = VillageTeal)
            HeroCard {
                Text("Hero card", style = PlayType.CardTitleL, color = Ink)
                Text(
                    "Baloo 2 for headings, Nunito for body.",
                    style = PlayType.Body,
                    color = PlayroomColors.Muted,
                )
            }
        }
    }
}

@Preview(name = "R01 cards", widthDp = 1200, heightDp = 800, showBackground = true)
@Composable
private fun PlayroomCardsPreview() {
    MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Cream)
                .padding(28.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            WhiteCard(modifier = Modifier.weight(1f)) {
                Text("White card", style = PlayType.CardTitle, color = Ink)
                Text("Standard subject card.", style = PlayType.Body, color = PlayroomColors.Muted)
            }
            PlayLockedSubjectCard(
                title = "Science",
                message = "Opens after your next lesson.",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Preview(name = "R01 states", widthDp = 1200, heightDp = 900, showBackground = true)
@Composable
private fun PlayroomStatesPreview() {
    MaxinesWorldTheme(displayFont = Baloo2, bodyFont = Nunito) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Cream)
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PlayOfflineChip(text = "Offline — saved on this tablet")
                PlayStaleBanner(text = "Checking for new lessons", modifier = Modifier.weight(1f))
            }
            PlayPreviewModeBanner(text = "Preview mode — progress is not saved")
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                PlayErrorCard(
                    title = "Hmm, something went wrong",
                    message = "Your stars are safe. Try again.",
                    onRetry = {},
                    modifier = Modifier.weight(1f),
                )
                PlayLoadingPanel(modifier = Modifier.weight(1f))
            }
            PlayLessonDownloadingRow(title = "Shapes all around", percent = 42)
            PlayLessonDownloadErrorRow(title = "Counting to 20", onRetry = {})
        }
    }
}