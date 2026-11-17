package com.pushblock.app.horloge

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test de source de la phase 3 (PLAN_horloge_serie.md §15.6) : plus personne ne lit l'heure du téléphone pour décider d'un jour ou d'une
 * durée. Balayage de `src/main/kotlin` ; seuls les commentaires et les lignes `import` sont blanchis (les chaînes restent : une
 * interpolation `"${'$'}{System.currentTimeMillis()}"` est une vraie lecture).
 *
 * Exceptions : (fichier, motif, nombre EXACT, raison). Une occurrence de plus — ou de moins — dans un fichier excepté fait échouer le test
 * (une exception devenue inutile doit être retirée de la liste). Fin de phase 3 : lignes « Légitime » et « Phase 4 » du §15.6, plus
 * `UsageDebugPanel` (AUTO_TIME) jusqu'à la phase 6.
 */
class SourceHorlogeTest {
    private val root = File("src/main/kotlin/com/pushblock/app")

    private val patterns = listOf(
        "todayEpoch", "LocalDate.now(", "LocalDateTime.now(", "Instant.now(", "ZonedDateTime.now(", "OffsetDateTime.now(",
        "Calendar.getInstance(", "System.currentTimeMillis()", "System.nanoTime(", "Clock.system", "SystemClock.elapsedRealtime()",
        "ZoneId.systemDefault()", "TimeZone.getDefault(", "currentNetworkTime", "BOOT_COUNT", "AUTO_TIME", "TrustedClock.advance(",
    )

    /** `Date(` comme appel isolé : précédé d'un caractère qui n'est ni une lettre ni un chiffre (pas `LocalDate(` ni `update(`). */
    private val dateCall = Regex("(?<![A-Za-z0-9_])Date\\(")
    private val DATE = "Date("

    private data class Exception(val file: String, val pattern: String, val count: Int, val reason: String)

    private val exceptions = listOf(
        // L'adaptateur : seul lecteur des horloges du système.
        Exception("time/AndroidClockSource.kt", "System.currentTimeMillis()", 1, "Légitime : l'adaptateur (§15.1)"),
        Exception("time/AndroidClockSource.kt", "SystemClock.elapsedRealtime()", 2, "Légitime : l'adaptateur (lecture et elapsedMs())"),
        Exception("time/AndroidClockSource.kt", "ZoneId.systemDefault()", 1, "Légitime : l'adaptateur (fuseau lu à chaque lecture, R6)"),
        Exception("time/AndroidClockSource.kt", "currentNetworkTime", 1, "Légitime : l'adaptateur (heure réseau, API 33+)"),
        Exception("time/AndroidClockSource.kt", "BOOT_COUNT", 1, "Légitime : l'adaptateur (numéro de démarrage, R8)"),
        Exception("time/AndroidClockSource.kt", "AUTO_TIME", 1, "Légitime : l'adaptateur (« Heure automatique », API 31-32)"),
        // Le seul point d'avancement.
        Exception("usage/UsageTracker.kt", "TrustedClock.advance(", 1, "Légitime : ClockDriver, seul appelant (§15.3)"),
        Exception("usage/UsageTracker.kt", "System.currentTimeMillis()", 2, "Légitime : heure des messages du journal (diagnostic)"),
        // Diagnostics et usages sans rapport avec le jour.
        Exception("service/ServiceJournal.kt", "System.currentTimeMillis()", 1, "Légitime : journal du service (diagnostic)"),
        Exception("service/ServiceJournal.kt", "ZoneId.systemDefault()", 1, "Légitime : journal du service (diagnostic)"),
        Exception("service/PushBlockAccessibilityService.kt", "SystemClock.elapsedRealtime()", 2, "Légitime : rafraîchissement des claviers (minuterie interne)"),
        Exception("service/MonitorForegroundService.kt", "System.currentTimeMillis()", 2, "Légitime : chronomètre de la notification (heure murale exigée par le système, §15.5)"),
        Exception("recording/SessionRecorder.kt", "System.currentTimeMillis()", 1, "Légitime : nom de fichier vidéo"),
        Exception("recording/SessionRecorder.kt", DATE, 1, "Légitime : nom de fichier vidéo"),
        Exception("ui/screen/SessionHistoryScreen.kt", DATE, 1, "Légitime : date de fichier affichée"),
        Exception("ui/screen/UsageDebugPanel.kt", DATE, 1, "Légitime : heure des événements du journal (diagnostic)"),
        Exception("ui/screen/HomeScreen.kt", "System.currentTimeMillis()", 1, "Légitime : 7 appuis pour les outils développeur (délai entre appuis)"),
        Exception("progress/ProgressDebug.kt", "System.currentTimeMillis()", 1, "Légitime : faux jeu de données du panneau développeur"),
        Exception("progress/ProgressDebug.kt", "ZoneId.systemDefault()", 1, "Légitime : faux jeu de données du panneau développeur"),
        // Phase 6 : l'état viendra de ClockState.status.
        Exception("ui/screen/UsageDebugPanel.kt", "AUTO_TIME", 1, "Phase 6 : état de l'heure auto dans le panneau développeur"),
        // Phase 4 : horloge de l'XP et année du Parcours (R7).
        Exception("xp/XpRepository.kt", "System.currentTimeMillis()", 5, "Phase 4 : horloge de l'XP (R7)"),
        Exception("xp/XpState.kt", "ZoneId.systemDefault()", 1, "Phase 4 : jour d'un niveau d'après atMs"),
        Exception("journey/ParcoursSemantics.kt", "LocalDate.now(", 1, "Phase 4 : année du jour de confiance"),
    )

    /** Commentaires et lignes `import` blanchis (mêmes positions) ; les chaînes sont gardées. */
    private fun strip(s: String): String {
        val out = StringBuilder(s)
        fun blank(from: Int, to: Int) { for (k in from until minOf(to, s.length)) if (s[k] != '\n') out[k] = ' ' }
        var i = 0
        var inString = false
        while (i < s.length) {
            when {
                inString -> { if (s[i] == '\\') i++ else if (s[i] == '"' || s[i] == '\n') inString = false; i++ }
                s[i] == '"' -> { inString = !s.startsWith("\"\"\"", i); i += if (inString) 1 else 3 }
                (i == 0 || s[i - 1] == '\n') && s.startsWith("import ", i) -> { val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }; blank(i, e); i = e }
                s.startsWith("//", i) -> { val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }; blank(i, e); i = e }
                s.startsWith("/*", i) -> { val e = s.indexOf("*/", i + 2).let { if (it < 0) s.length else it + 2 }; blank(i, e); i = e }
                else -> i++
            }
        }
        return out.toString()
    }

    private fun count(code: String, p: String): Int =
        if (p == DATE) dateCall.findAll(code).count() else Regex(Regex.escape(p)).findAll(code).count()

    @Test fun aucune_lecture_d_heure_hors_exceptions() {
        assertTrue("racine introuvable : ${root.absolutePath}", root.isDirectory)
        val found = HashMap<Pair<String, String>, Int>()
        root.walk().filter { it.extension == "kt" }.forEach { f ->
            val rel = f.relativeTo(root).path.replace('\\', '/')
            val code = strip(f.readText())
            (patterns + DATE).forEach { p -> count(code, p).takeIf { it > 0 }?.let { found[rel to p] = it } }
        }
        val allowed = exceptions.associate { (it.file to it.pattern) to it.count }
        val errors = mutableListOf<String>()
        found.forEach { (k, n) ->
            val a = allowed[k]
            if (a == null) errors += "${k.first} : « ${k.second} » ×$n (non excepté)"
            else if (a != n) errors += "${k.first} : « ${k.second} » ×$n (exception : exactement ×$a)"
        }
        allowed.forEach { (k, a) -> if (k !in found) errors += "${k.first} : « ${k.second} » absent (exception ×$a à retirer)" }
        assertTrue("lectures d'heure hors exceptions (PLAN_horloge_serie.md §15.6) :\n" + errors.joinToString("\n"), errors.isEmpty())
    }
}
