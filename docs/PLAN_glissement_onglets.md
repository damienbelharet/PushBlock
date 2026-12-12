# Plan : glissement entre onglets (Claude Code, 12/12/2026) — EN ATTENTE DE VALIDATION

Base : `ETUDE_glissement_onglets.md`. Décisions de Damien (10/12, 12/12) : option A ; glissement bloqué tant que les Réglages sont en brouillon ; apparitions à la page posée seulement, rien de rejoué au retour ; tap éloigné = glissement direct, sans composer les pages intermédiaires ; pilule à la page posée ; pas de vibration (celle du tap sur la barre, déjà là, reste) ; « Supprimer les animations » = changement sans animation.

## Conception
- `MainShell` : `HorizontalPager` (4 pages, `key` = onglet, aucune page hors écran) à la place de l'`AnimatedContent`. `settledPage` → `onTab` et pilule ; `tab` changé de l'extérieur (retour, badge de niveau) → glissement. Jeton `PbMotion.TabSwipe` (ressort, raideur `MediumLow`).
- Tap éloigné : l'ordre des pages est permuté le temps du glissement pour rendre la cible voisine, puis rétabli (les clés gardent la page en place). À prouver en premier par un test.
- « Page posée » : `LocalPageSettled` (vrai par défaut). Page non posée = retenue, comme sous LEVEL UP : cascade Accueil et Progrès, barres d'XP, supplément, sceaux, arènes (et leur haptique), repère du Parcours.
- Page voisine sans effet : la flamme n'est pas notée « vue » ; le `BackHandler` des Réglages est inactif.
- Brouillon : `MainShell` lit `dirty` → `userScrollEnabled = false`. La barre du bas garde son comportement actuel.

## Fichiers (7 de code, 3 de test) → une seule phase
`MainShell.kt`, `PbMotion.kt`, `HomeScreen.kt`, `ProgressHubScreen.kt`, `JourneyScreen.kt`, `SettingsScreen.kt`, `ui/components/Motion.kt` (repère) ; tests : `GlissementOngletsTest.kt` (nouveau), `Phase5bGardesTest.kt` (jeton), `Phase5bAvantApresTest.kt` (retrait de `tabTransition`, supprimée). Plus `DESIGN.md`, `STATE.md`, `HISTORIQUE.md`.

## Déroulé
1. Pager nu + tap éloigné, installé : **essai au doigt du carrousel de l'Accueil**. S'il gêne : ARRÊT et proposition de repli sur l'option B.
2. Porte « page posée », brouillon, animations coupées, tests, validation, ARRÊT.

## Tests JVM (horloge figée)
- Glissement et tap voisin : onglet, pilule et titre ne changent qu'à la page posée.
- Tap Accueil → Réglages : Progrès et Parcours jamais composés.
- Carrousel imbriqué : il défile d'abord ; au bout, l'onglet prend le geste.
- Brouillon : glissement sans effet ; rétabli après « Annuler » ou « Valider ». Retour système inchangé.
- Cascade : rien pendant le glissement, départ à la page posée, non rejouée au retour (Accueil, Progrès, repère du Parcours) ; page entrouverte puis abandonnée : rien de noté « vu ».
- Retenue sous LEVEL UP : une page voisine reste retenue ; pas de glissement sous le voile.
- Animations coupées : état final immédiat, identique au pixel à l'onglet posé.
- TalkBack : les 4 onglets annoncés par la barre ; aucune action de défilement horizontal annoncée par la coque (si Compose l'impose, je le signale).
- Captures de la coque à ×1,0 / 1,3 / 1,5 / 2,0 ; suite complète (`/suite-tests`).

## Validation téléphone (allégée, ×1,3)
Vidéo courte : glissements réels entre les 4 onglets, carrousel, tap Accueil → Réglages, un essai avec brouillon. Damien juge le ressenti et le geste retour près des bords. Le reste en JVM.

## Mesures
Pas de maquette de référence : le tableau compare la position des éléments de chaque onglet posé avant / après (±5 %).

## À valider avec le plan
- Pendant le premier glissement, la page entrante montre son état de départ (cartes pas encore apparues).
- Le repère du Parcours, qui rebondit aujourd'hui à chaque retour, ne rebondira qu'une fois par session.
- « Supprimer les animations » : au doigt, la page suit puis se place d'un coup au lâcher.
- Effet du pager : Accueil, Progrès et Réglages garderaient leur position de défilement au retour.
