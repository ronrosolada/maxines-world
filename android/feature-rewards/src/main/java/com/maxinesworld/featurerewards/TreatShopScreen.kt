package com.maxinesworld.featurerewards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.SetMeal
import androidx.compose.material.icons.filled.ShoppingBasket
import androidx.compose.material.icons.filled.Weekend
import com.maxinesworld.coredesignsystem.components.CreamCard
import com.maxinesworld.coredesignsystem.components.IconTile
import com.maxinesworld.coredesignsystem.components.PlayPrimaryButton
import com.maxinesworld.coredesignsystem.components.PlaySecondaryButton
import com.maxinesworld.coredesignsystem.components.PlayTopBar
import com.maxinesworld.coredesignsystem.components.StatusChip
import com.maxinesworld.coredesignsystem.components.StatusChipKind
import com.maxinesworld.coredesignsystem.components.WhiteCard
import com.maxinesworld.coredesignsystem.theme.Coral
import com.maxinesworld.coredesignsystem.theme.Ink
import com.maxinesworld.coredesignsystem.theme.PlayType
import com.maxinesworld.coredesignsystem.theme.PlayroomColors
import com.maxinesworld.coredesignsystem.theme.VillageTeal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import androidx.lifecycle.compose.collectAsStateWithLifecycle

data class TreatShopUiState(
    val coins: Int = 0,
    val ownedItemIds: Set<String> = emptySet(),
    val message: String? = null,
)

@HiltViewModel
class TreatShopViewModel @Inject constructor(
    private val repository: TreatShopRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(TreatShopUiState())
    val state: StateFlow<TreatShopUiState> = _state.asStateFlow()

    fun load(childId: String) {
        viewModelScope.launch {
            _state.value = TreatShopUiState(
                coins = repository.coinBalance(childId),
                ownedItemIds = repository.ownedItemIds(childId),
            )
        }
    }

    fun purchase(childId: String, item: TreatShopItem) {
        viewModelScope.launch {
            val result = repository.purchase(childId, item)
            val coins = repository.coinBalance(childId)
            val owned = repository.ownedItemIds(childId)
            val message = when (result) {
                PurchaseResult.Purchased -> "${item.name} is now part of Milo's sanctuary."
                PurchaseResult.AlreadyOwned -> "You already have ${item.name}."
                PurchaseResult.NotEnoughCoins -> "You need more tokens for ${item.name}."
            }
            _state.value = TreatShopUiState(coins, owned, message)
        }
    }
}

@Composable
fun TreatShopScreen(
    childId: String,
    onBack: () -> Unit,
    viewModel: TreatShopViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(childId) { viewModel.load(childId) }
    TreatShopContent(
        state = state,
        onBack = onBack,
        onPurchase = { item -> viewModel.purchase(childId, item) },
    )
}

@Composable
fun TreatShopContent(
    state: TreatShopUiState,
    onBack: () -> Unit,
    onPurchase: (TreatShopItem) -> Unit,
) {
    val playroomBackdrop = Brush.verticalGradient(
        0f to PlayroomColors.GoldTop,
        0.40f to PlayroomColors.GoldMid,
        1f to Coral,
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(playroomBackdrop),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 16.dp),
        ) {
            PlayTopBar(
                title = "Milo's Sanctuary Workshop",
                eyebrow = "Treat Shop",
                onBack = onBack,
                backContentDescription = "Back",
            )
            Spacer(Modifier.height(20.dp))
            CreamCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    "Use tokens from your lessons to add a decoration to Milo's sanctuary.",
                    style = PlayType.Body,
                    color = Ink,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "${state.coins} sanctuary tokens",
                    style = PlayType.CardTitle,
                    color = VillageTeal,
                    modifier = Modifier.semantics {
                        contentDescription = "${state.coins} sanctuary tokens available"
                    },
                )
                state.message?.let { message ->
                    Text(
                        message,
                        style = PlayType.Label,
                        color = VillageTeal,
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(TreatShopCatalog.items, key = { it.id }) { item ->
                    val owned = item.id in state.ownedItemIds
                    val affordable = state.coins >= item.cost
                    TreatShopItemCard(
                        item = item,
                        owned = owned,
                        affordable = affordable,
                        onPurchase = { onPurchase(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TreatShopItemCard(
    item: TreatShopItem,
    owned: Boolean,
    affordable: Boolean,
    onPurchase: () -> Unit,
) {
    WhiteCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(
                background = PlayroomColors.TealTile,
                tint = VillageTeal,
                icon = treatIcon(item.iconKey),
                contentDescription = item.name,
                size = 56.dp,
            )
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                Text(item.name, style = PlayType.CardTitleS, color = Ink)
                Text(item.description, style = PlayType.BodyS, color = PlayroomColors.Muted)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusChip(text = item.perk, kind = StatusChipKind.Success, compact = true)
                    Text("${item.cost} tokens", style = PlayType.LabelS, color = Ink)
                }
            }
            if (!owned && affordable) {
                PlayPrimaryButton(
                    text = "Get it",
                    onClick = onPurchase,
                )
            } else {
                PlaySecondaryButton(
                    text = if (owned) "Owned" else "Need more",
                    onClick = onPurchase,
                    enabled = false,
                )
            }
        }
    }
}

private fun treatIcon(iconKey: String): ImageVector = when (iconKey) {
    "basket" -> Icons.Default.ShoppingBasket
    "cushion" -> Icons.Default.Weekend
    "bowl" -> Icons.Default.SetMeal
    else -> Icons.Default.Park
}
