package com.maxinesworld.coredesignsystem

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The one responsive ladder for every surface.
 *
 * `COMPACT < 600` · `NARROW 600–839` · `MEDIUM 840–1099` · `EXPANDED 1100–1199` ·
 * `LARGE_TABLET >= 1200`. Features resolve widths here and nowhere else, so the
 * next screen cannot invent a fourth set of thresholds.
 */
enum class WindowProfile {
    COMPACT,
    NARROW,
    MEDIUM,
    EXPANDED,
    LARGE_TABLET
}

/** Width axis only. Prefer [windowProfileFor] when the height is known too. */
fun windowProfileForWidth(width: Dp): WindowProfile = when {
    width < 600.dp -> WindowProfile.COMPACT
    width < 840.dp -> WindowProfile.NARROW
    width < 1100.dp -> WindowProfile.MEDIUM
    width < 1200.dp -> WindowProfile.EXPANDED
    else -> WindowProfile.LARGE_TABLET
}

/**
 * Both axes at once: the width ladder plus the height flags that landscape phones
 * and split-screen windows trip.
 */
@Immutable
data class WindowLayout(
    val profile: WindowProfile,
    val width: Dp,
    val height: Dp,
) {
    val isWide: Boolean get() = profile.isWide

    /** Below 520 dp there is no room for a pinned header plus a bottom nav. */
    val isCompactHeight: Boolean get() = height < 520.dp

    /** Below 600 dp the viewport is shorter than a full-height card. */
    val isShortHeight: Boolean get() = height < 600.dp
}

fun windowProfileFor(width: Dp, height: Dp): WindowLayout =
    WindowLayout(windowProfileForWidth(width), width, height)

/** Wide means the expanded ladder: >= 1100 dp. */
val WindowProfile.isWide: Boolean
    get() = this == WindowProfile.EXPANDED || this == WindowProfile.LARGE_TABLET

val WindowProfile.pageMargin: Dp
    get() = when (this) {
        WindowProfile.COMPACT -> 16.dp
        WindowProfile.NARROW, WindowProfile.MEDIUM -> 24.dp
        WindowProfile.EXPANDED, WindowProfile.LARGE_TABLET -> 32.dp
    }

val WindowProfile.primaryControlHeight: Dp
    get() = when (this) {
        WindowProfile.COMPACT -> 56.dp
        WindowProfile.NARROW, WindowProfile.MEDIUM,
        WindowProfile.EXPANDED, WindowProfile.LARGE_TABLET -> 64.dp
    }
