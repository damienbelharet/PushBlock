package com.pushblock.app.recording

import com.pushblock.app.pushup.DetectorSnapshot
import com.pushblock.app.pushup.LandmarkType
import com.pushblock.app.pushup.ViewMode
import java.io.File
import java.io.Writer
import java.util.Locale

/**
 * Écrit une ligne CSV par frame analysée. Pur JVM (testable) : [writer] est fourni par l'appelant.
 * Colonnes vides quand la valeur n'existe pas (pose absente, etc.). Thread-safe.
 */
class SessionRecorder(private val writer: Writer) {
    private var rows = 0
    private var closed = false

    init {
        writer.write(HEADER.joinToString(",") + "\n")
    }

    val rowCount: Int @Synchronized get() = rows

    @Synchronized
    fun record(s: DetectorSnapshot) {
        if (closed) return
        val m = s.measurement
        val sig = s.frontSignals
        writer.write(
            listOf(
                s.timestampMs.toString(),
                num(m?.elbowAngleDeg),
                num(s.state.smoothedAngleDeg),
                m?.side?.name ?: "",
                num(m?.bodyTiltDeg),
                num(m?.bodyAlignmentDeg),
                num(s.leftLikelihood.toDouble(), 3),
                num(s.rightLikelihood.toDouble(), 3),
                s.state.phase.name,
                s.state.count.toString(),
                if (s.viewMode == ViewMode.FRONT) "FACE" else "PROFIL",
                if (s.isPortrait) "PORTRAIT" else "LANDSCAPE",
                s.rotationDegrees.toString(),
                s.imageWidth.toString(),
                s.imageHeight.toString(),
                s.personCount.toString(),
                s.front?.stage?.name ?: "",
                num(sig?.wristRatio, 4),
                num(sig?.noseRatio, 4),
                num(sig?.elbow3dDeg),
                num(sig?.elbow2dDeg),
                num(s.front?.filtered, 4),
                num(s.front?.position, 3),
            ).plus(
                LANDMARK_ORDER.flatMap { type ->
                    val l = s.frame?.landmarks?.get(type)
                    if (l == null) listOf("", "", "", "")
                    else listOf(num(l.x.toDouble(), 1), num(l.y.toDouble(), 1), num(l.z.toDouble(), 1), num(l.inFrameLikelihood.toDouble(), 3))
                },
            ).joinToString(",") + "\n",
        )
        rows++
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        writer.flush()
        writer.close()
    }

    companion object {
        /** Coordonnées dans le repère redressé + miroir de l'affichage ; z = position3D.z de ML Kit. */
        val LANDMARK_ORDER = listOf(
            LandmarkType.NOSE,
            LandmarkType.LEFT_SHOULDER, LandmarkType.RIGHT_SHOULDER,
            LandmarkType.LEFT_ELBOW, LandmarkType.RIGHT_ELBOW,
            LandmarkType.LEFT_WRIST, LandmarkType.RIGHT_WRIST,
            LandmarkType.LEFT_HIP, LandmarkType.RIGHT_HIP,
            LandmarkType.LEFT_ANKLE, LandmarkType.RIGHT_ANKLE,
        )

        val HEADER = listOf(
            "timestamp_ms", "raw_angle_deg", "filtered_angle_deg", "side", "tilt_deg", "alignment_deg",
            "left_likelihood", "right_likelihood", "phase", "count",
            "view_mode", "orientation", "rotation_deg", "image_w", "image_h", "person_count",
            "front_stage", "sig_wrist_ratio", "sig_nose_ratio", "elbow3d_deg", "elbow2d_deg",
            "front_filtered", "front_position",
        ) + LANDMARK_ORDER.flatMap { t ->
            val n = t.name.lowercase()
            listOf("${n}_x", "${n}_y", "${n}_z", "${n}_lik")
        }

        /** Garde lettres/chiffres/-/_ pour un nom de fichier sûr ; "" si rien d'exploitable. */
        fun sanitizeNote(note: String): String =
            note.trim().replace(Regex("[^A-Za-z0-9_-]+"), "-").trim('-').take(24)

        /** Renomme le fichier en ajoutant le nombre réel de pompes saisi (ex. ..._reel12.csv). */
        fun withRealCount(file: File, note: String): File {
            val clean = sanitizeNote(note)
            if (clean.isEmpty()) return file
            val target = uniqueFile(file.parentFile, file.nameWithoutExtension + "_reel" + clean, ".csv")
            return if (file.renameTo(target)) target else file
        }

        private fun num(v: Double?, digits: Int = 2): String =
            if (v == null) "" else String.format(Locale.US, "%.${digits}f", v)

        fun newSessionFile(dir: File, mode: String = "", nowMs: Long = System.currentTimeMillis()): File {
            dir.mkdirs()
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(java.util.Date(nowMs))
            val file = uniqueFile(dir, "pushblock_$stamp" + (if (mode.isEmpty()) "" else "_$mode"), ".csv")
            file.createNewFile() // réserve le nom : une session existante n'est jamais écrasée
            return file
        }

        /** Premier nom libre : base.ext, puis base_2.ext, base_3.ext… (jamais d'écrasement). */
        fun uniqueFile(dir: File?, base: String, ext: String): File {
            var f = File(dir, base + ext)
            var i = 2
            while (f.exists()) f = File(dir, "${base}_${i++}$ext")
            return f
        }
    }
}
