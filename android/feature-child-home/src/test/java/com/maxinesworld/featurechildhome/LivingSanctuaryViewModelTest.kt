package com.maxinesworld.featurechildhome

import androidx.lifecycle.SavedStateHandle
import com.maxinesworld.coredatabase.CollectedBadgeDao
import com.maxinesworld.coredatabase.InventoryDao
import com.maxinesworld.coredatabase.RewardDao
import com.maxinesworld.featurerewards.DailyQuestRewardWriter
import com.maxinesworld.featurerewards.TreatShopCatalog
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class LivingSanctuaryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val rewardDao = mockk<RewardDao>()
    private val badgeDao = mockk<CollectedBadgeDao>()
    private val inventoryDao = mockk<InventoryDao>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery {
            rewardDao.getByChildAndType("child_1", DailyQuestRewardWriter.SANCTUARY_PIECE_TYPE)
        } returns emptyList()
        coEvery { badgeDao.getAllByChild("child_1") } returns emptyList()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = LivingSanctuaryViewModel(
        savedStateHandle = SavedStateHandle(mapOf("childId" to "child_1")),
        rewardDao = rewardDao,
        badgeDao = badgeDao,
        inventoryDao = inventoryDao,
    )

    @Test
    fun `owned treat shop items become sanctuary decorations in catalog order`() = runTest(dispatcher) {
        coEvery { inventoryDao.getOwnedItemIds("child_1") } returns listOf(
            "starry-food-bowl",
            "fish-treat-basket",
            "not-a-treat-shop-item",
        )

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(
            listOf("fish-treat-basket", "starry-food-bowl"),
            vm.decorations.value.map { it.id },
        )
        assertEquals(
            TreatShopCatalog.items.filter { it.id in setOf("fish-treat-basket", "starry-food-bowl") },
            vm.decorations.value,
        )
    }

    @Test
    fun `inventory failure leaves the sanctuary scene usable with no decorations`() = runTest(dispatcher) {
        coEvery { inventoryDao.getOwnedItemIds("child_1") } throws IllegalStateException("db locked")

        val vm = viewModel()
        advanceUntilIdle()

        assertEquals(emptyList<Any>(), vm.decorations.value)
        assertEquals(0, vm.scene.value.residents.size)
    }
}
