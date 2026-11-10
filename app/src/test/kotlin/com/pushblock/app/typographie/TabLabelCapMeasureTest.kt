package com.pushblock.app.typographie

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import com.pushblock.app.ui.screen.Tab
import com.pushblock.app.ui.screen.NAV_LABEL_MAX_FONT_SCALE
import com.pushblock.app.ui.theme.PushBlockTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Mesure la largeur des libellés de la barre du bas (12 sp, semi-gras = le plus large) selon l'échelle de police, pour choisir le plafond
 * `NAV_LABEL_MAX_FONT_SCALE`, et vérifie que le plafond retenu tient dans un onglet (448 dp / 4 = 112 dp).
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w448dp-h997dp-xxhdpi")
class TabLabelCapMeasureTest {
    @get:Rule val rule = createComposeRule()

    @Test fun measure() {
        val out = StringBuilder("échelle\tlargeur max (dp)\tlibellé le plus large\n")
        var widest = ""
        var chosen = 0f
        rule.setContent {
            PushBlockTheme {
                val m = rememberTextMeasurer()
                val base = LocalDensity.current.density
                val slot = 448f / Tab.entries.size
                var s = 1.0f
                while (s <= 2.001f) {
                    val d = Density(base, s)
                    var max = 0f; var who = ""
                    for (t in Tab.entries) {
                        val r = m.measure(t.label, TextStyle(fontFamily = MaterialTheme.typography.bodyMedium.fontFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                            constraints = Constraints(), density = d, maxLines = 1, softWrap = false)
                        val w = r.size.width / base
                        if (w > max) { max = w; who = t.label }
                    }
                    out.append("%.2f\t%.1f\t%s\n".format(s, max, who))
                    if (max <= slot - 4f) { chosen = s; widest = who }
                    s += 0.05f
                }
            }
        }
        // Sortie dans app/build/typographie : docs/ref/typographie ne change que sur demande explicite.
        File(TypographieCaptureTest.OUT).mkdirs()
        File("${TypographieCaptureTest.OUT}/barre_du_bas_largeurs.tsv").writeText(out.toString() + "plafond retenu (code): $NAV_LABEL_MAX_FONT_SCALE ; plus grande échelle qui tient (marge 4 dp) : $chosen ($widest)\n")
        assertTrue("plafond $NAV_LABEL_MAX_FONT_SCALE > échelle qui tient $chosen", NAV_LABEL_MAX_FONT_SCALE <= chosen + 0.0001f)
    }
}
