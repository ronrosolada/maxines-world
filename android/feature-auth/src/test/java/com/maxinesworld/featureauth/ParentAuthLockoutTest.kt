package com.maxinesworld.featureauth

import com.maxinesworld.coredatabase.ChildProfileDao
import com.maxinesworld.coredatabase.ChildProfileEntity
import com.maxinesworld.coredatabase.ParentAccountDao
import com.maxinesworld.coredatabase.ParentAccountEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Parent-gate regressions:
 * - a fresh install must choose a PIN; nothing ships with a working default
 * - setup only stores the PIN when both entries match
 * - brute-force lockout still applies, persisted across restarts
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ParentAuthLockoutTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var authManager: ParentAuthManager
    private lateinit var parentAccountDao: ParentAccountDao
    private lateinit var childProfileDao: ChildProfileDao

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        authManager = mockk(relaxed = true)
        parentAccountDao = mockk(relaxed = true)
        childProfileDao = mockk(relaxed = true)
        every { authManager.displayName } returns flowOf(null)
        coEvery { authManager.requiresSetup() } returns false
        coEvery { authManager.hasPin() } returns true
        coEvery { authManager.verifyPin(any()) } returns false
        coEvery { authManager.verifyPin("123456") } returns true
        coEvery { authManager.getFailedAttempts() } returns 0
        coEvery { authManager.getLockedUntilEpochMillis() } returns 0L
        coEvery { parentAccountDao.getParent() } returns ParentAccountEntity(
            id = "p1", displayName = "Parent", pinHash = ""
        )
        coEvery { childProfileDao.getByParent("p1") } returns listOf(
            ChildProfileEntity(id = "c1", parentId = "p1", name = "Maxine")
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.createViewModel(): ParentAuthViewModel {
        val vm = ParentAuthViewModel(authManager, parentAccountDao, childProfileDao)
        runCurrent()
        return vm
    }

    private fun enterPin(vm: ParentAuthViewModel, pin: String) {
        pin.forEach { vm.onPinDigit(it.toString()) }
    }

    /** Types [pin] twice, as the setup screen does. */
    private fun completeSetup(vm: ParentAuthViewModel, pin: String, confirmation: String = pin) {
        enterPin(vm, pin)
        enterPin(vm, confirmation)
    }

    @Test
    fun `fresh install requires the caregiver to choose a PIN`() = runTest(dispatcher) {
        coEvery { authManager.requiresSetup() } returns true
        coEvery { authManager.hasPin() } returns false
        coEvery { parentAccountDao.getParent() } returns null
        coEvery { childProfileDao.getByParent("parent") } returns emptyList()

        val vm = createViewModel()

        assertFalse(vm.state.value.hasPin)
        assertEquals(AuthScreen.PIN_SETUP, vm.state.value.currentScreen)
        coVerify(exactly = 0) { authManager.verifyPin(any()) }
    }

    @Test
    fun `setup stores the PIN only after both entries match`() = runTest(dispatcher) {
        coEvery { authManager.requiresSetup() } returns true
        coEvery { authManager.hasPin() } returns false
        coEvery { parentAccountDao.getParent() } returns null
        coEvery { childProfileDao.getByParent("parent") } returns emptyList()
        val vm = createViewModel()

        completeSetup(vm, "246810", "246811")
        advanceUntilIdle()

        assertTrue(vm.state.value.setupConfirming)
        assertNotNull(vm.state.value.pinError)
        assertTrue(vm.state.value.pinError!!.contains("match", ignoreCase = true))
        coVerify(exactly = 0) { authManager.setPin(any(), any()) }

        vm.onRestartSetup()
        completeSetup(vm, "246810")
        advanceUntilIdle()

        coVerify(exactly = 1) { authManager.setPin("246810", any()) }
        assertTrue(vm.state.value.hasPin)
        assertEquals(AuthScreen.CREATE_PROFILE, vm.state.value.currentScreen)
        assertNull(vm.state.value.pinError)
    }

    @Test
    fun `setup advances to confirmation after six digits and start over clears both entries`() = runTest(dispatcher) {
        coEvery { authManager.requiresSetup() } returns true
        coEvery { authManager.hasPin() } returns false
        val vm = createViewModel()

        enterPin(vm, "246810")
        assertTrue(vm.state.value.setupConfirming)
        assertEquals("", vm.state.value.pinConfirmInput)

        enterPin(vm, "77")
        assertEquals("77", vm.state.value.pinConfirmInput)
        vm.onRestartSetup()

        assertFalse(vm.state.value.setupConfirming)
        assertEquals("", vm.state.value.pinInput)
        assertEquals("", vm.state.value.pinConfirmInput)
    }

    @Test
    fun `four failures show remaining attempts but do not lock`() = runTest(dispatcher) {
        var attempts = 0
        coEvery { authManager.recordAttemptBeforeVerification() } answers { attempts += 1; attempts }
        coEvery { authManager.applyLockoutForAttempt(any(), any()) } returns 0L
        val vm = createViewModel()
        repeat(4) {
            enterPin(vm, "000000")
            advanceUntilIdle()
        }
        val state = vm.state.value
        assertEquals(4, state.failedAttempts)
        assertEquals(0L, state.lockedUntilEpochMillis)
        assertNotNull(state.pinError)
        assertTrue(state.pinError!!.contains("attempt"))
        assertFalse(state.isAuthenticated)
    }

    @Test
    fun `fifth failure locks PIN entry and shows countdown`() = runTest(dispatcher) {
        val now = System.currentTimeMillis()
        coEvery { authManager.recordAttemptBeforeVerification() } returns 5
        coEvery { authManager.applyLockoutForAttempt(any(), any()) } returns (now + 30_000L)
        val vm = createViewModel()
        enterPin(vm, "000000")
        runCurrent()

        val state = vm.state.value
        assertEquals(5, state.failedAttempts)
        assertTrue(state.lockedUntilEpochMillis > now)
        assertTrue(state.lockRemainingSeconds in 29..31)
        coVerify(exactly = 1) { authManager.recordAttemptBeforeVerification() }
        coVerify(exactly = 1) { authManager.applyLockoutForAttempt(any(), any()) }
    }

    @Test
    fun `correct PIN is rejected while lockout is active`() = runTest(dispatcher) {
        val now = System.currentTimeMillis()
        coEvery { authManager.getLockedUntilEpochMillis() } returns (now + 60_000L)
        val vm = createViewModel()

        enterPin(vm, "123456")
        runCurrent()

        assertFalse(vm.state.value.isAuthenticated)
        assertTrue(vm.state.value.lockRemainingSeconds in 59..61)
        coVerify(exactly = 0) { authManager.verifyPin(any()) }
        coVerify(exactly = 0) { authManager.resetFailedAttempts() }
    }

    @Test
    fun `correct PIN after lockout expiry authenticates and resets counter`() = runTest(dispatcher) {
        val now = System.currentTimeMillis()
        coEvery { authManager.getLockedUntilEpochMillis() } returns (now - 1_000L)
        val vm = createViewModel()

        enterPin(vm, "123456")
        advanceUntilIdle()

        assertTrue(vm.state.value.isAuthenticated)
        coVerify(exactly = 1) { authManager.resetFailedAttempts() }
        assertEquals(0, vm.state.value.failedAttempts)
    }

    @Test
    fun `while setup is required the PIN pad feeds setup and never verification`() = runTest(dispatcher) {
        coEvery { authManager.requiresSetup() } returns true
        coEvery { authManager.hasPin() } returns false
        val vm = createViewModel()

        enterPin(vm, "123456")
        runCurrent()

        assertEquals(AuthScreen.PIN_SETUP, vm.state.value.currentScreen)
        assertTrue("Six digits advance to confirmation", vm.state.value.setupConfirming)
        assertFalse(vm.state.value.isAuthenticated)
        coVerify(exactly = 0) { authManager.verifyPin(any()) }
    }

    @Test
    fun `extra PIN taps while verification is pending do not start a second check`() = runTest(dispatcher) {
        coEvery { authManager.verifyPin(any()) } coAnswers {
            kotlinx.coroutines.delay(1)
            false
        }
        val vm = createViewModel()

        enterPin(vm, "000000")
        vm.onPinDigit("9")
        advanceUntilIdle()

        coVerify(exactly = 1) { authManager.verifyPin(any()) }
    }

    @Test
    fun `lockout escalation follows attempt count`() {
        assertEquals(0L, LockoutPolicy.lockoutMillisFor(4))
        assertEquals(30_000L, LockoutPolicy.lockoutMillisFor(5))
        assertEquals(60_000L, LockoutPolicy.lockoutMillisFor(10))
        assertEquals(120_000L, LockoutPolicy.lockoutMillisFor(15))
        assertEquals(300_000L, LockoutPolicy.lockoutMillisFor(40))
        assertEquals(300_000L, LockoutPolicy.lockoutMillisFor(Int.MAX_VALUE))
    }

    @Test
    fun `remaining lockout seconds round up and reach zero at the deadline`() {
        assertEquals(30, lockRemainingSeconds(130_000L, 100_001L))
        assertEquals(1, lockRemainingSeconds(130_000L, 129_999L))
        assertEquals(0, lockRemainingSeconds(130_000L, 130_000L))
    }
}
