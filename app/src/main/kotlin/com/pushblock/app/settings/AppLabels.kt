package com.pushblock.app.settings

/**
 * Nom affichable d'une appli. [resolver] (libellé installé via PackageManager) est posé par l'appli ; sans lui
 * (tests JVM), on retombe sur quelques noms connus puis sur le dernier segment du package.
 */
object AppLabels {
    @Volatile var resolver: (String) -> String? = { null }

    private val known = mapOf(
        "com.instagram.android" to "Instagram",
        "com.instagram.lite" to "Instagram Lite",
        "com.zhiliaoapp.musically" to "TikTok",
        "com.ss.android.ugc.trill" to "TikTok",
        "com.google.android.youtube" to "YouTube",
        "com.facebook.katana" to "Facebook",
        "com.snapchat.android" to "Snapchat",
        "com.twitter.android" to "X",
        "com.reddit.frontpage" to "Reddit",
    )

    fun of(pkg: String): String =
        resolver(pkg) ?: known[pkg] ?: pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}
