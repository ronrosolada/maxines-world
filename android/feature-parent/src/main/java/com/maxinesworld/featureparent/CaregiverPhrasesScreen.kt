package com.maxinesworld.featureparent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coremodel.CaregiverPhraseCategory

@Composable
internal fun CaregiverPhrasesDeck(
    repository: CaregiverPhraseRepository = remember { CaregiverPhraseRepository() },
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<CaregiverPhraseCategory?>(null) }
    val practicedToday = remember { mutableStateMapOf<String, Boolean>() }
    val cards = repository.filterCards(query, category)

    WhiteCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Home Practice Phrases",
                    style = PlayType.CardTitleS,
                    color = Ink,
                )
                Text(
                    "Try one Filipino phrase in a real family moment today.",
                    style = PlayType.BodyS,
                    color = PlayroomColors.Muted,
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search phrases", style = PlayType.BodyS) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All", style = PlayType.LabelS) }) }
                items(CaregiverPhraseCategory.entries) { option ->
                    FilterChip(
                        selected = category == option,
                        onClick = { category = option },
                        label = { Text(option.displayName, style = PlayType.LabelS) },
                    )
                }
            }
            if (cards.isEmpty()) Text("No phrases match your search.", style = PlayType.BodyS, color = PlayroomColors.Muted)
            cards.forEach { phrase ->
                CreamCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusChip(text = phrase.category.displayName, kind = StatusChipKind.Success, compact = true)
                        Text(phrase.filipinoPhrase, style = PlayType.Label, color = Ink)
                        Text(phrase.englishCue, style = PlayType.BodyS, color = PlayroomColors.Muted)
                        Text("Try it: ${phrase.practicalTip}", style = PlayType.BodyS, color = PlayroomColors.Muted)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Practiced today", Modifier.weight(1f), style = PlayType.LabelS, color = Ink)
                            Switch(
                                checked = practicedToday[phrase.id] == true,
                                onCheckedChange = { practicedToday[phrase.id] = it },
                                modifier = Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp).semantics {
                                    contentDescription = "Mark ${phrase.filipinoPhrase} as practiced today"
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
