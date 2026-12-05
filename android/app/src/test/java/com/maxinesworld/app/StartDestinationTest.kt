package com.maxinesworld.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3 sign-in matrix: the tablet's boot destination for every household state.
 *
 * The invariant under test: kids never meet an auth wall. A household with a caregiver PIN
 * and at least one child profile boots on the child surface; a fresh install, a PIN without
 * a child profile, and a child profile with no PIN all boot on the caregiver screen.
 */
class StartDestinationTest {

    @Test
    fun `fresh install opens the caregiver screen`() {
        assertEquals(
            BootDestination.Caregiver,
            bootDestinationFor(requiresSetup = true, firstChildId = null),
        )
    }

    @Test
    fun `pin set but no child profile still opens the caregiver screen`() {
        assertEquals(
            BootDestination.Caregiver,
            bootDestinationFor(requiresSetup = false, firstChildId = null),
        )
    }

    @Test
    fun `a child profile without a pin opens the caregiver screen`() {
        // Defensive: an account that lost its PIN must not silently expose the child surface
        // without ever asking a caregiver to re-establish one.
        assertEquals(
            BootDestination.Caregiver,
            bootDestinationFor(requiresSetup = true, firstChildId = "child-1"),
        )
    }

    @Test
    fun `configured household boots straight into the child home`() {
        val boot = bootDestinationFor(requiresSetup = false, firstChildId = "child-1")
        assertEquals(BootDestination.ChildHome("child-1"), boot)
        assertTrue(boot is BootDestination.ChildHome)
    }

    @Test
    fun `configured household boots on the first child only`() {
        // getByParent returns every child; the nav graph passes the first id and nothing else,
        // so a second profile can never become the landing surface by ordering drift here.
        assertEquals(
            BootDestination.ChildHome("alpha"),
            bootDestinationFor(requiresSetup = false, firstChildId = "alpha"),
        )
    }
}