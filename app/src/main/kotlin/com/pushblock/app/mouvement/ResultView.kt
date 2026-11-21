package com.pushblock.app.mouvement

import com.pushblock.app.xp.FrNumber
import com.pushblock.app.xp.XpReduction
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ce que montre l'écran de fin du défi libre : valeurs animées ([params]), nom de l'appli (null = pas de « sur X »), titre fixe sinon, et la mention éventuelle. */
data class ResultView(val params: ResultParams, val app: String?, val staticHeadline: String?, val reduced: XpReduction?)

/** Textes de l'écran de fin (purs, testés) : un seul endroit pour l'écran, TalkBack et les tests ; format français des nombres à chaque image. */
object ResultText {
    fun headline(view: ResultView, minutes: Int): String =
        if (view.params.minutes != null && view.app != null) "+${com.pushblock.app.home.HomeLogic.durationLabel(minutes * 60_000L)} sur ${view.app}" else view.staticHeadline ?: "Défi libre réussi"

    /** Sous le titre, quand du temps a été attribué à une appli : où il est allé (option A, §17.6) ; null sinon. */
    fun destination(view: ResultView): String? =
        if (view.params.minutes != null && view.app != null) com.pushblock.app.block.FreeChallenge.DESTINATION else null

    fun summary(pushUps: Int, xpGained: Int): String = "${com.pushblock.app.text.pompesCount(pushUps)} · +${FrNumber.format(xpGained)} XP"

    fun levelLine(level: Int, into: Int, span: Int): String = "Niveau $level · ${FrNumber.format(into)} / ${FrNumber.format(span)} XP"

    fun note(reduced: XpReduction): String = when (reduced) {
        XpReduction.TIER -> "XP réduite après ${com.pushblock.app.text.pompesCount(50)}"
        XpReduction.CAP -> "Plafond du jour atteint"
    }

    /** Phrase TalkBack de l'écran, calculée sur les valeurs FINALES. */
    fun spoken(view: ResultView, final: ResultFrame): String = buildString {
        append(headline(view, final.minutes)).append(". ")
        destination(view)?.let { append(it).append(". ") }
        append(summary(final.pushUps, final.xpGained)).append(". ")
        view.reduced?.let { append(note(it)).append(". ") }
        append(levelLine(final.fill.level, final.fill.into, final.fill.span)).append(", ").append(final.fill.shownRank.title).append('.')
    }
}

/** Les cinq cas du panneau développeur (sans toucher à l'XP réelle), et la demande en cours lue par l'hôte posé à la racine de MainActivity. */
object ResultPreviewController {
    data class Case(val label: String, val view: ResultView)
    data class Request(val view: ResultView, val id: Long)

    private fun view(from: XpPos, to: XpPos, minutes: Int?, pushUps: Int, reduced: XpReduction? = null, staticHeadline: String? = null) =
        ResultView(ResultParams(from, to, minutes, pushUps, reduced != null), if (minutes != null) "Instagram" else null, staticHeadline, reduced)

    val cases: List<Case> = listOf(
        Case("Gain simple", view(XpPos(11, 20), XpPos(11, 40), 5, 10)),
        Case("Changement de niveau", view(XpPos(7, 140), XpPos(8, 25), 5, 10)),
        Case("Changement de rang 9 → 10", view(XpPos(9, 200), XpPos(10, 20), 12, 20)),
        Case("Plusieurs niveaux 5 → 9", view(XpPos(5, 100), XpPos(9, 30), 20, 30)),
        // Les deux limites réelles, séparées : 30 min gagnées par jour (FreeChallenge.DAILY_CAP_MS) et 250 XP par jour (XpRules).
        Case("Plafond de minutes", view(XpPos(11, 20), XpPos(11, 40), null, 10, null, com.pushblock.app.block.FreeChallenge.gainLabel(0L))),
        Case("Plafond d'XP", view(XpPos(11, 20), XpPos(11, 20), 5, 10, XpReduction.CAP)),
    )

    private val _request = MutableStateFlow<Request?>(null)
    val request: StateFlow<Request?> = _request.asStateFlow()
    private var nextId = 0L

    fun play(case: Case) { _request.value = Request(case.view, nextId++) }
    fun dismiss() { _request.value = null }
}
