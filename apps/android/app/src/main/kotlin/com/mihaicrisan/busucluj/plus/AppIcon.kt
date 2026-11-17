package com.mihaicrisan.busucluj.plus

/**
 * An icon Busu can wear on the home screen (BUSU-60). Pure: same icons, rules
 * and test cases as iOS. A new icon is an entry here, its `activity-alias` and
 * adaptive icon in the manifest, and its name and art in `feature/settings/AppIconPage.kt`.
 */
enum class AppIcon(
    val id: String,
    /** The manifest's `activity-alias` that shows this icon in the launcher, under [ALIAS_PACKAGE]. */
    val alias: String,
    val audience: Audience,
) {
    PURPLE("purple", "Purple", Audience.EVERYONE),
    DARK("dark", "Dark", Audience.PLUS),
    GREEN("green", "Green", Audience.PLUS),
    GOLD("gold", "Gold", Audience.LIFETIME),
    ;

    /** Who can wear an icon. */
    enum class Audience {
        EVERYONE,

        /** Busu+, the launch gift included. */
        PLUS,

        /** The Lifetime plan. */
        LIFETIME,
    }

    /** The alias's full class name, the same in debug and release builds. */
    val component: String get() = "$ALIAS_PACKAGE.$alias"

    fun isUnlocked(access: PlusAccess): Boolean = when (audience) {
        Audience.EVERYONE -> true
        Audience.PLUS -> access.isEntitled
        Audience.LIFETIME -> access == PlusAccess.Lifetime
    }

    /** The icon to keep wearing under [access]: this one while it's unlocked, the standard one once its access is gone. */
    fun kept(access: PlusAccess): AppIcon = if (isUnlocked(access)) this else STANDARD

    /** The plan the paywall opens on for someone who can't wear this icon yet. */
    val unlockingPlan: PlusPlan get() = if (audience == Audience.LIFETIME) PlusPlan.LIFETIME else PlusPlan.YEARLY

    companion object {
        const val ALIAS_PACKAGE = "com.mihaicrisan.busucluj.icon"

        /** The icon every install starts with and falls back to. */
        val STANDARD = PURPLE

        /** The icon whose alias the system says is on. */
        fun named(alias: String?): AppIcon = entries.firstOrNull { it.alias == alias } ?: STANDARD
    }
}
