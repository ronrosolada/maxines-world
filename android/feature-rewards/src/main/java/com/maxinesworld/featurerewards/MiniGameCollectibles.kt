package com.maxinesworld.featurerewards

/**
 * Tiny, fixed catalog for one-off mini-game keepsakes (G-A9).
 *
 * Mini-games store their prize in `inventory` under these ids. The Playroom's
 * keepsake strip previously resolved only Treat Shop items, so a game badge
 * was owned but invisible. Unknown ids still fall back to a readable name so a
 * shipped game can never vanish from the shelf.
 */
data class MiniGameCollectible(
    val id: String,
    val name: String,
    val iconKey: String,
)

object MiniGameCollectibles {
    val items: List<MiniGameCollectible> = listOf(
        MiniGameCollectible("cat-cafe-apron-teal", "Teal Café Apron", "apron"),
        MiniGameCollectible("tarsier-canopy-badge", "Canopy Explorer Badge", "badge"),
        MiniGameCollectible("milo-blue-paw", "Milo's Blue Paw", "paw"),
    )

    fun byId(id: String): MiniGameCollectible? = items.firstOrNull { it.id == id }

    /** Stable, child-readable fallback so a new game's keepsake still shows. */
    fun displayName(id: String): String = id
        .split('-', '_')
        .filter { it.isNotBlank() }
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
}
