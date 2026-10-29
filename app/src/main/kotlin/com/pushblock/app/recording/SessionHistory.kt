package com.pushblock.app.recording

import java.io.File

/** Résumé d'un CSV de session pour l'écran d'historique. */
data class SessionSummary(
    val file: File,
    val modifiedMs: Long,
    /** Valeur de la colonne view_mode (PROFIL/FACE), null si absente. */
    val mode: String?,
    /** Colonne count de la dernière ligne, null si fichier sans données. */
    val finalCount: Int?,
    val durationMs: Long?,
    val avgFps: Double?,
    val rows: Int,
)

/** Lecture et gestion des fichiers de files/sessions/. Pur JVM, à appeler hors du thread UI. */
object SessionHistory {
    /** Caractères refusés dans un nom de fichier. */
    private val FORBIDDEN = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")

    /** Fichiers CSV du dossier, du plus récent au plus ancien (date de modification, puis nom). */
    fun listFiles(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.extension.equals("csv", ignoreCase = true) }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            ?: emptyList()

    fun loadAll(dir: File): List<SessionSummary> = listFiles(dir).map { summarize(it) }

    /** Lecture ligne à ligne (les CSV sont gros) : première et dernière ligne de données retenues. */
    fun summarize(file: File): SessionSummary {
        var header: List<String>? = null
        var firstLine: String? = null
        var lastLine: String? = null
        var rows = 0
        try {
            file.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isBlank()) continue
                    if (header == null) { header = line.split(','); continue }
                    if (firstLine == null) firstLine = line
                    lastLine = line
                    rows++
                }
            }
        } catch (_: Exception) {
            // fichier illisible : résumé vide
        }
        val h = header
        val first = firstLine?.split(',')
        val last = lastLine?.split(',')
        fun col(name: String) = h?.indexOf(name)?.takeIf { it >= 0 }
        val tsIdx = col("timestamp_ms")
        val t0 = tsIdx?.let { first?.getOrNull(it)?.toLongOrNull() }
        val t1 = tsIdx?.let { last?.getOrNull(it)?.toLongOrNull() }
        val duration = if (t0 != null && t1 != null && t1 > t0) t1 - t0 else null
        return SessionSummary(
            file = file,
            modifiedMs = file.lastModified(),
            mode = col("view_mode")?.let { last?.getOrNull(it) }?.takeIf { it.isNotEmpty() },
            finalCount = col("count")?.let { last?.getOrNull(it)?.toIntOrNull() },
            durationMs = duration,
            avgFps = duration?.let { rows * 1000.0 / it },
            rows = rows,
        )
    }

    /** Nom saisi (avec ou sans .csv) -> nom final en .csv, ou null s'il est vide ou contient un caractère interdit. */
    fun validateName(input: String): String? {
        val base = input.trim().removeSuffix(".csv").removeSuffix(".CSV").trim()
        if (base.isEmpty() || base.startsWith('.') || FORBIDDEN.containsMatchIn(base)) return null
        return "$base.csv"
    }

    /** Renomme sans jamais écraser un autre fichier. Retourne le nouveau fichier, null en cas d'échec. */
    fun rename(file: File, input: String): File? {
        val name = validateName(input) ?: return null
        if (name == file.name) return file
        val target = File(file.parentFile, name)
        if (target.exists()) return null
        return if (file.renameTo(target)) target else null
    }
}
