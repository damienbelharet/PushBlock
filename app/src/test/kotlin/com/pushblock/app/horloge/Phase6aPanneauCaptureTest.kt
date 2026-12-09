package com.pushblock.app.horloge

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.pushblock.app.time.ClockStatus
import com.pushblock.app.time.DayCause
import com.pushblock.app.time.DayChange
import com.pushblock.app.time.TrustedAnchor
import com.pushblock.app.ui.screen.ClockStatusBlock
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 6a (§18.1) : bloc « Horloge » du panneau développeur avec un statut factice (incohérente, redémarrage reconnu, heure réseau,
 * dernier changement de jour), aux échelles 1,0 / 1,3 / 1,5 / 2,0. Captures dans `app/build/horloge/phase6a/` ; aucun texte coupé ni
 * chevauchant.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h1400dp-xxhdpi")
class Phase6aPanneauCaptureTest {
    @get:Rule val rule = createComposeRule()
    private val scale = mutableFloatStateOf(1f)
    private val out = File("build/horloge/phase6a").also { it.mkdirs() }

    private val status: ClockStatus = run {
        val paris = ZoneId.of("Europe/Paris")
        val w = LocalDate.of(2026, 12, 9).atTime(14, 3, 22).atZone(paris).toInstant().toEpochMilli()
        val a = TrustedAnchor(w, 40_000L, 412, "Europe/Paris", LocalDate.of(2026, 12, 9).toEpochDay(), 40_000L, w, networkConfirmed = true)
        ClockStatus(
            coherent = false, unconfirmed = false, provisional = false, anchor = a, nowMs = w, networkMs = w + 400L, rebooted = true,
            lastChange = DayChange(LocalDate.of(2026, 12, 8).toEpochDay(), LocalDate.of(2026, 12, 9).toEpochDay(), DayCause.MIDNIGHT),
        )
    }

    @Test fun bloc_horloge_aux_quatre_echelles() {
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale.floatValue)) {
                PushBlockTheme {
                    // Surface : couleur de contenu du thème, comme dans l'écran des outils développeur.
                    Surface(color = MaterialTheme.colorScheme.background) { ClockStatusBlock(status, 0L, Modifier.fillMaxWidth().padding(16.dp)) }
                }
            }
        }
        for (s in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            scale.floatValue = s
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("${out.path}/bloc_horloge_x${s.toString().replace('.', '_')}.png")
            val m = MesureTextes.mesurer(rule)
            val texts = m.map { it.text }
            assertTrue("×$s : $texts", "Horloge (debug)" in texts && "État : INCOHÉRENTE (heure du téléphone ignorée)" in texts)
            assertTrue("×$s : $texts", texts.any { it.startsWith("Dernier changement de jour : 08/12/2026 → 09/12/2026 (MIDNIGHT)") })
            val bad = m.filter { it.flags.isNotEmpty() }.map { "«${it.text}» : ${it.flags}" }
            assertTrue("×$s : textes coupés ou chevauchants : $bad", bad.isEmpty())
        }
    }
}
