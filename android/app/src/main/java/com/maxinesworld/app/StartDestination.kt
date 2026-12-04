package com.maxinesworld.app

/**
 * The nav host's boot decision.
 *
 * A household with a caregiver PIN **and** at least one child profile goes straight to the
 * child surface, so kids can hand themselves the tablet without meeting an authentication
 * wall. Every other state — fresh install, PIN not set yet, or a PIN with no child profile
 * — must start on the caregiver screen.
 *
 * Returned as a value (not a route string) so the decision is pure, unit-testable and free
 * of `android.net.Uri` formatting; [MaxinesNavGraph] maps it to a route.
 */
internal sealed interface BootDestination {
    /** Open the given child's home surface without asking for a PIN. */
    data class ChildHome(val childId: String) : BootDestination

    /** Open the caregiver authentication screen. */
    data object Caregiver : BootDestination
}

internal fun bootDestinationFor(requiresSetup: Boolean, firstChildId: String?): BootDestination =
    if (!requiresSetup && firstChildId != null) {
        BootDestination.ChildHome(firstChildId)
    } else {
        BootDestination.Caregiver
    }