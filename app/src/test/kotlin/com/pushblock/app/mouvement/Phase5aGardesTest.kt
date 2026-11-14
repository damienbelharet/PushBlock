package com.pushblock.app.mouvement

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gardes de la phase 5a (docs/PLAN_mouvement.md §25.4 b et c) : balayage de `src/main/kotlin`, commentaires retirés, uniquement les CHAÎNES LITTÉRALES.
 * (b) aucune durée écrite à la main (« 12 min », « ${n} min », « 2 h ») : tout passe par `HomeLogic.durationLabel` / `DurationText` ;
 * (c) aucun accord de « pompe(s) » à la main : tout passe par `text/Plural.kt` (`pompes(n)`, `pompesCount(n)`).
 */
class Phase5aGardesTest {
    /** Un littéral de chaîne : numéro de ligne et texte APLATI (chaque `${…}` / `$nom` remplacé par « § »). */
    private data class Lit(val file: String, val line: Int, val flat: String)

    private val root = File("src/main/kotlin")

    private fun literals(f: File): List<Lit> {
        val s = f.readText()
        val out = mutableListOf<Lit>()
        var i = 0; var line = 1
        fun skipTemplate(): Unit {
            // i est juste après « ${ » : saute jusqu'à l'accolade fermante équilibrée.
            var depth = 1
            while (i < s.length && depth > 0) {
                when (s[i]) { '{' -> depth++; '}' -> depth--; '\n' -> line++; '"' -> { i++; while (i < s.length && s[i] != '"') { if (s[i] == '\\') i++; i++ } } }
                i++
            }
        }
        while (i < s.length) {
            val c = s[i]
            when {
                c == '\n' -> { line++; i++ }
                s.startsWith("//", i) -> { while (i < s.length && s[i] != '\n') i++ }
                s.startsWith("/*", i) -> { i += 2; while (i < s.length && !s.startsWith("*/", i)) { if (s[i] == '\n') line++; i++ }; i += 2 }
                s.startsWith("\"\"\"", i) -> {
                    val start = line; i += 3; val sb = StringBuilder()
                    while (i < s.length && !s.startsWith("\"\"\"", i)) {
                        if (s[i] == '$' && i + 1 < s.length && s[i + 1] == '{') { i += 2; skipTemplate(); sb.append('§') }
                        else { if (s[i] == '\n') line++; sb.append(s[i]); i++ }
                    }
                    i += 3; out += Lit(f.path, start, sb.toString())
                }
                c == '\'' -> { i++; while (i < s.length && s[i] != '\'') { if (s[i] == '\\') i++; i++ }; i++ }
                c == '"' -> {
                    val start = line; i++; val sb = StringBuilder()
                    while (i < s.length && s[i] != '"' && s[i] != '\n') {
                        when {
                            s[i] == '\\' -> { sb.append(s[i + 1]); i += 2 }
                            s[i] == '$' && i + 1 < s.length && s[i + 1] == '{' -> { i += 2; skipTemplate(); sb.append('§') }
                            s[i] == '$' && i + 1 < s.length && (s[i + 1].isLetter() || s[i + 1] == '_') -> { i++; while (i < s.length && (s[i].isLetterOrDigit() || s[i] == '_')) i++; sb.append('§') }
                            else -> { sb.append(s[i]); i++ }
                        }
                    }
                    i++; out += Lit(f.path, start, sb.toString())
                }
                else -> i++
            }
        }
        return out
    }

    private fun all(excluded: Set<String>): List<Lit> =
        root.walk().filter { it.extension == "kt" && excluded.none { e -> it.path.replace('\\', '/').endsWith(e) } }.flatMap { literals(it) }.toList()

    // ——— (b) Durées ———

    /** Un nombre (ou une interpolation) suivi de « min » ou « h » : une durée écrite à la main. Frontière de mot après l'unité (« minutes », « h1 » ne comptent pas). */
    private val durationPattern = Regex("(§|\\d)[\\s\\u00A0\\u202F]?(min|h)(?![\\p{L}\\p{N}_])")

    /** Seule la fonction de format des durées, et ce qui n'est pas une durée affichée (outils, panneau développeur, détecteur). */
    private val durationExcluded = setOf(
        "home/HomeLogic.kt", "progress/ProgressModel.kt", // durationLabel et DurationText : les formats eux-mêmes
        "ui/screen/UsageDebugPanel.kt", "ui/screen/DetectorTestScreen.kt", "ui/screen/DeveloperToolsScreen.kt", // outils, pas de design
    )

    @Test fun noDurationIsWrittenByHand() {
        val offenders = all(durationExcluded).filter { durationPattern.containsMatchIn(it.flat) }.map { "${it.file}:${it.line}  « ${it.flat} »" }
        assertTrue("durées écrites hors HomeLogic.durationLabel / DurationText :\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    @Test fun theDurationPatternCatchesWhatItShould() {
        for (bad in listOf("+§ min", "§ min restantes", "1 h 12", "12min", "§ h", "§ min demain", "0 min (plafond atteint)"))
            assertTrue("« $bad » doit être détecté", durationPattern.containsMatchIn(bad))
        for (ok in listOf("Alignement min", "5 minutes", "§ minutes", "wght' 725, 'ROND'", "Limite atteinte", "10 heures", "§ ms"))
            assertTrue("« $ok » ne doit pas être détecté", !durationPattern.containsMatchIn(ok))
    }

    // ——— (c) Pluriel de « pompe(s) » ———

    /** Un nombre suivi de « pompe » ou « pompes » (accord à la main) ou « pompe » collé à une interpolation (« pompe${if …} »). */
    private val pluralPattern = Regex("((§|\\d)[\\s\\u00A0]pompes?(?![\\p{L}\\p{N}_]))|(pompe§)")

    private val pluralExcluded = setOf("text/Plural.kt", "ui/screen/UsageDebugPanel.kt", "ui/screen/DetectorTestScreen.kt")

    @Test fun noPompesAgreementIsWrittenByHand() {
        val offenders = all(pluralExcluded).filter { pluralPattern.containsMatchIn(it.flat) }.map { "${it.file}:${it.line}  « ${it.flat} »" }
        assertTrue("accord de « pompe(s) » hors text/Plural.kt :\n${offenders.joinToString("\n")}", offenders.isEmpty())
    }

    @Test fun thePluralPatternCatchesWhatItShould() {
        for (bad in listOf("§ pompes", "10 pompes", "§ pompe", "pompe§", "Fais § pompes pour continuer."))
            assertTrue("« $bad » doit être détecté", pluralPattern.containsMatchIn(bad))
        for (ok in listOf("Nombre réel de pompes", "des pompes", "Objectif de pompes", "§ ${'$'}pompes", "Bip à chaque pompe"))
            assertTrue("« $ok » ne doit pas être détecté", !pluralPattern.containsMatchIn(ok))
    }

    @Test fun theScannerReadsLiteralsAndSkipsComments() {
        val tmp = File.createTempFile("garde", ".kt")
        tmp.writeText("// 12 min\n/* 5 pompes */\nval a = \"x \${f(1)} min\"\nval b = \"ok\"\n")
        val lits = literals(tmp); tmp.delete()
        assertEquals(listOf("x § min", "ok"), lits.map { it.flat })
        assertEquals(3, lits[0].line)
    }
}
