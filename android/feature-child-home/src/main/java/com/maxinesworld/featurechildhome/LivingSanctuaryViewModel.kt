package com.maxinesworld.featurechildhome

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.InventoryDao
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.featurerewards.DailyQuestRewardWriter
import com.maxinesworld.featurerewards.SanctuaryScene
import com.maxinesworld.featurerewards.SanctuarySceneEngine
import com.maxinesworld.featurerewards.TreatShopCatalog
import com.maxinesworld.featurerewards.TreatShopItem
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LivingSanctuaryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val rewardDao: RewardDao,
    private val badgeDao: CollectedBadgeDao,
    private val inventoryDao: InventoryDao,
) : ViewModel() {
    val childId: String = checkNotNull(savedStateHandle["childId"])
    private val _scene = MutableStateFlow(SanctuaryScene(emptyList()))
    val scene: StateFlow<SanctuaryScene> = _scene.asStateFlow()

    /** G-A4: Treat Shop cosmetics owned by this child, in catalog order. */
    private val _decorations = MutableStateFlow<List<TreatShopItem>>(emptyList())
    val decorations: StateFlow<List<TreatShopItem>> = _decorations.asStateFlow()

    init {
        viewModelScope.launch {
            val habitats = rewardDao.getByChildAndType(childId, DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE)
                .map { it.metadata }.toSet()
            val badges = badgeDao.getAllByChild(childId).map { it.badgeId }.toSet()
            _scene.value = SanctuarySceneEngine().build(habitats, badges, LocalDate.now().toEpochDay().toInt())
            val owned = runCatching { inventoryDao.getOwnedItemIds(childId).toSet() }
                .getOrDefault(emptySet())
            _decorations.value = TreatShopCatalog.items.filter { it.id in owned }
        }
    }
}
