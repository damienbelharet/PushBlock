package com.pushblock.app.xp

/**
 * Appli éligible aux récompenses liées aux limites (anti-triche) : catégorie Android (`ApplicationInfo.category`) SOCIAL, VIDEO, GAME,
 * NEWS ou IMAGE. Catégorie inconnue ou autre = non éligible. Aucun plafond sur la valeur des limites.
 *
 * Les constantes reprennent celles d'`ApplicationInfo` pour que la règle reste pure (testée sans Android).
 */
object AppEligibility {
    const val CATEGORY_UNDEFINED = -1
    const val CATEGORY_GAME = 0
    const val CATEGORY_VIDEO = 2
    const val CATEGORY_IMAGE = 3
    const val CATEGORY_SOCIAL = 4
    const val CATEGORY_NEWS = 5

    private val ELIGIBLE = setOf(CATEGORY_SOCIAL, CATEGORY_VIDEO, CATEGORY_GAME, CATEGORY_NEWS, CATEGORY_IMAGE)

    fun isEligibleCategory(category: Int): Boolean = category in ELIGIBLE

    /** Catégorie d'une appli par son package (posée par [com.pushblock.app.usage.UsageTracker] avec le PackageManager) ; inconnue = -1. */
    @Volatile var categoryOf: (String) -> Int = { CATEGORY_UNDEFINED }

    fun isEligible(pkg: String): Boolean = isEligibleCategory(categoryOf(pkg))

    /** Applis éligibles parmi les applis surveillées [monitored]. */
    fun eligibleAmong(monitored: Collection<String>): Set<String> = monitored.filterTo(LinkedHashSet()) { isEligible(it) }
}
