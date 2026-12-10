package com.maxinesworld.featurerewards

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.maxinesworld.coremodel.CollectibleBadge

/**
 * Renders the collected animal artwork, retaining a safe vector fallback for
 * milestone badges and any future catalog entry without animal artwork.
 */
@Composable
internal fun BadgeArtwork(
    badge: CollectibleBadge,
    modifier: Modifier = Modifier,
    fallbackTint: Color,
    contentDescription: String? = "${badge.name} sticker",
) {
    val context = LocalContext.current
    val resourceId = remember(badge.id, context) { badgeArtworkDrawable(context, badge.id) }

    if (resourceId != null) {
        Image(
            painter = painterResource(resourceId),
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Icon(
            imageVector = Icons.Default.Pets,
            contentDescription = contentDescription,
            tint = fallbackTint,
            modifier = modifier,
        )
    }
}

/** Shared by the Field Guide and Home. A missing drawable must not depict a different animal. */
@DrawableRes
@Suppress("DiscouragedApi")
fun badgeArtworkDrawable(context: Context, badgeId: String): Int? =
    resolveBadgeArtwork(badgeId) { name ->
        context.resources.getIdentifier(name, "drawable", context.packageName)
    }.takeIf { it != 0 }

/** Zero means the existing neutral paw; lookup is invoked only for legacy art. */
internal fun resolveBadgeArtwork(badgeId: String, legacyLookup: (String) -> Int): Int =
    RewardStickerArt.resourceFor(badgeId) ?: legacyLookup("animal_$badgeId")

internal fun badgeArtworkResourceName(badgeId: String): String =
    if (RewardStickerArt.resourceFor(badgeId) != null) "reward_sticker_$badgeId" else "animal_$badgeId"
