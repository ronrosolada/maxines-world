package com.maxinesworld.featureparent

import com.maxinesworld.featureauth.ParentAuthManager
import com.maxinesworld.featureauth.ParentSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ParentGateLockoutTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var authManager: ParentAuthManager

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        authManager = mockk(relaxed = true)
        coEvery { authManager.requiresSetup() } returns false
        coEvery { authManager.verifyPin(any()) } returns false
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `persisted lockout is live immediately and blocks PIN input`() = runTest(dispatcher) {
        val lockedUntil = System.currentTimeMillis() + 30_000L
        coEvery { authManager.getLockedUntilEpochMillis() } returns lockedUntil

        val viewModel = ParentGateViewModel(authManager, ParentSession())
        runCurrent()

        assertEquals(lockedUntil, viewModel.state.value.lockedUntilEpochMillis)
        assertTrue(viewModel.state.value.lockRemainingSeconds > 0)
        viewModel.onPinDigit("1")
        assertEquals("", viewModel.state.value.pinInput)
    }

    @Test
    fun `remaining lockout seconds round up and reach zero at the deadline`() {
        assertEquals(30, parentGateRemainingSeconds(130_000L, 100_001L))
        assertEquals(1, parentGateRemainingSeconds(130_000L, 129_999L))
        assertEquals(0, parentGateRemainingSeconds(130_000L, 130_000L))
    }

    @Test
    fun `gate cannot open before a caregiver PIN exists`() = runTest(dispatcher) {
        coEvery { authManager.requiresSetup() } returns true

        val viewModel = ParentGateViewModel(authManager, ParentSession())
        runCurrent()
        repeat(6) { viewModel.onPinDigit("1") }
        runCurrent()

        coVerify(exactly = 0) { authManager.verifyPin(any()) }
        assertFalse(viewModel.state.value.isAuthenticated)
        assertNotNull(viewModel.state.value.pinError)
        assertTrue(viewModel.state.value.pinError!!.contains("Set up", ignoreCase = true))
    }

    @Test
    fun `a journal-only gate verifies the PIN without opening the parent session`() = runTest(dispatcher) {
        coEvery { authManager.verifyPin(any()) } returns true
        val session = ParentSession()
        val viewModel = ParentGateViewModel(authManager, session)
        viewModel.startsParentSession = false
        runCurrent()

        repeat(6) { viewModel.onPinDigit("1") }
        runCurrent()

        assertTrue(viewModel.state.value.isAuthenticated)
        assertFalse("a journal PIN must never open the parent area", session.isAuthorized())
        assertTrue(viewModel.state.value.successToken != 0L)
        viewModel.consumeSuccess()
        assertEquals(0L, viewModel.state.value.successToken)
    }

    @Test
    fun `a parent-area gate still opens the parent session`() = runTest(dispatcher) {
        coEvery { authManager.verifyPin(any()) } returns true
        val session = ParentSession()
        val viewModel = ParentGateViewModel(authManager, session)
        runCurrent()

        repeat(6) { viewModel.onPinDigit("2") }
        runCurrent()

        assertTrue(session.isAuthorized())
        assertTrue(viewModel.state.value.successToken != 0L)
    }

    @Test
    fun `wrong PIN counts a failure and never authenticates`() = runTest(dispatcher) {
        coEvery { authManager.recordAttemptBeforeVerification() } returns 1
        coEvery { authManager.applyLockoutForAttempt(any(), any()) } returns 0L

        val viewModel = ParentGateViewModel(authManager, ParentSession())
        runCurrent()
        repeat(6) { viewModel.onPinDigit("9") }
        runCurrent()

        coVerify(exactly = 1) { authManager.recordAttemptBeforeVerification() }
        coVerify(exactly = 1) { authManager.applyLockoutForAttempt(any(), any()) }
        assertFalse(viewModel.state.value.isAuthenticated)
        assertEquals(1, viewModel.state.value.attempts)
    }

    @Test
    fun `a cancelled verification still consumed an attempt`() = runTest(dispatcher) {
        var counted = false
        coEvery { authManager.recordAttemptBeforeVerification() } coAnswers {
            counted = true
            1
        }
        coEvery { authManager.verifyPin(any()) } coAnswers {
            throw kotlinx.coroutines.CancellationException("verification cancelled")
        }

        val viewModel = ParentGateViewModel(authManager, ParentSession())
        runCurrent()
        repeat(6) { viewModel.onPinDigit("9") }
        runCurrent()

        assertTrue(counted)
        coVerify(exactly = 1) { authManager.recordAttemptBeforeVerification() }
        coVerify(exactly = 0) { authManager.applyLockoutForAttempt(any(), any()) }
        assertFalse(viewModel.state.value.isAuthenticated)
    }
}
