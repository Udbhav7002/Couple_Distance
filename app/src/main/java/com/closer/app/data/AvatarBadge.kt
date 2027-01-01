package com.closer.app.data

/**
 * Cute selectable lens emblems rendered consistently with custom vector/canvas
 * paths in both Compose UI and RemoteViews widget bitmaps (never reliant on
 * inconsistent OEM emoji fonts).
 */
enum class AvatarBadge(val id: String, val label: String) {
    BUNNY("bunny", "Bunny"),
    BEAR("bear", "Bear"),
    CAT("cat", "Kitty"),
    PEACH("peach", "Peach"),
    HEART("heart", "Heart"),
    CLOUD("cloud", "Cloud"),
    STAR("star", "Star"),
    MOON("moon", "Moon");

    companion object {
        fun fromId(raw: String?): AvatarBadge? =
            raw?.let { key -> entries.firstOrNull { it.id.equals(key, ignoreCase = true) } }
    }
}
