# Plan Progrès — onglet Progrès façon Google Health

Branche ui-5c. Pas de commit automatique. Interdits : font_scale / wm density / wm size, écriture des réglages d'accessibilité, appops, **`am force-stop` et tout kill de PushBlock (il retire le service d'accessibilité ; pour désactiver les données factices, utiliser l'interrupteur des Outils développeur)**. **INTERDIT aussi : `uiautomator dump`** (il déconnecte puis reconnecte le service d'accessibilité de PushBlock) ; pour repérer un élément, mesurer sur une capture (`screencap`) avec les scripts de `docs/ref/tools/`. **Règles des tests par adb** : vérifier que PushBlock DEV est au premier plan (`dumpsys window | grep mCurrentFocus`) avant CHAQUE tap ou swipe ; jamais `KEYCODE_BACK` ni `KEYCODE_HOME` (retour par la flèche ← de l'écran) ; `am start` de l'activité principale autorisé pour ramener l'appli au premier plan. Après chaque installation : si l'accessibilité se coupe, s'arrêter et dire « réactive l'accessibilité ».
Outil de mesure : `docs/ref/tools/measure_chart.py` (détail + cartes du hub ; captures 1344×2992, 480 dpi → **3 px = 1 dp**, prises à font_scale 1,3).

## État

- [x] Phase 0 — exploration + mesures de référence (ce document) — **en attente de validation**
- [x] Phase 1 — composant graphique + gabarit détail, appliqué à Écran total — **mesurée sur le téléphone (J, S, M, 3M, A), tableau §7, en attente de validation avant la phase 2**
- [x] Phase 2 — détails applis, Pompes, Série — **codée, mesurée sur le téléphone (§8), en attente de validation**
- [x] Phase 3 — hub + navigation depuis l'Accueil — **codée, mesurée sur le téléphone (§10), en attente de validation** ; corrections de la phase 2 (§9) faites

## 1. Code actuel

- `ui/screen/ProgressScreen.kt` (251 l.) : `ProgressScreen(focus: ProgressFocus?)`, sélecteur Jour/Semaine/Mois (`Period.DAY/WEEK/MONTH`), `MainChartCard`, `ScreenTotalCard`, `PushUpsCard`, `StreakCard`, `AppProgressCard`, `UsageBarChart` (`ui/components/UsageBarChart.kt`). Calculs dans `progress/ProgressLogic.kt` (+ 262 l. de tests).
- `ProgressFocus` (SCREEN_TIME, PUSHUPS_DAY, PUSHUPS_WEEK, STREAK, BEST_STREAK) : créé dans `ProgressScreen.kt`, tenu par `MainShell` (`progressFocus`, remis à null à chaque changement d'onglet manuel).
- Points d'entrée : `HomeScreen.onTile` (SCREEN_TODAY/AVERAGE_SCREEN → SCREEN_TIME, WEEK_PUSHUPS, STREAK, BEST_STREAK), `onRing` (DAILY → PUSHUPS_DAY, sinon PUSHUPS_WEEK), tuile BLOCKED_APP (défi ou feuille « temps restant », n'ouvre pas Progrès). Le chip flamme de `TopRow` n'ouvre rien aujourd'hui.
- Navigation : onglets dans `MainShell` (`Tab.PROGRESS`) ; écrans plein écran via `Screen` (EDIT_HOME, détail d'objectif `onOpenGoal`). Le détail Progrès suivra le modèle de `GoalDetailScreen` : route plein écran, retour = origine.

## 2. Données disponibles

| Donnée | Où | Historique réel |
|---|---|---|
| Temps total écran (toutes applis) par jour | `DayStats.screenPerApp` (ScreenTimeTracker), `StatsData` (DataStore « stats », texte) | **KEEP_DAYS = 90 jours** ; existe depuis UI-2 (30/10/2026) |
| Temps par appli surveillée | `DayStats.perApp` / `usageMs` | idem |
| Pompes par jour | `DayStats.pushUps` (+ `freePushUps`) | idem |
| Série par jour | **non stockée** : recalculée (`HomeLogic.streak/bestStreak/dayUnderLimits`) avec les limites **actuelles** ; record persisté (`StreakRecordRepository`) | limité aux 90 jours |
| Limite par appli | `usage.usage[pkg].thresholdMs` | valeur actuelle seulement (pas versionnée) |
| Limite d'écran total | `settings.active.screenLimitMin` (« Sous 3 h ») | idem |
| Objectif pompes/jour | `settings.active.dailyGoal` (150) ; hebdo `effectiveWeeklyGoal` | idem |

**Constats à connaître (vérifiés sur le téléphone, lecture seule `run-as … cat stats.preferences_pb`)**
1. Le téléphone ne contient **qu'un seul jour** de stats (aujourd'hui). S/M/3M/A afficheront « Pas de données » presque partout au début : normal, à valider visuellement avec des données de test (aperçus / jeu de données fictif en debug).
2. **Vue 3M** (≈ 13 semaines = 91 j) dépasse 90 j ; **vue A** (365 j) très au-delà → il faut relever `KEEP_DAYS` (ex. 400). Coût : une ligne de texte par jour (~200–400 octets avec les maps par appli) → < 150 Ko, acceptable. Les données plus anciennes que l'installation n'existent pas et ne peuvent pas être reconstituées.
3. **Par heure : impossible à reconstituer.** Aucune permission `PACKAGE_USAGE_STATS` déclarée, aucun appel à `UsageStatsManager`. L'accès « Usage access » ne s'accorde pas par adb (appops interdit) et l'historique d'événements Android ne dépasse pas ~7–10 jours (`dumpsys usagestats` : 10 fichiers quotidiens) ; il ne distingue pas non plus nos règles (hors lanceur/PushBlock). Les pompes ne sont pas horodatées (`StatsData` = totaux par jour ; `JourneyRepository` idem ; seuls les CSV de session ont des timestamps, pas des défis).
   → **Proposition** : ajouter à `DayStats` des **compteurs horaires** (24 valeurs temps d'écran total, 24 par appli surveillée, 24 pompes), alimentés à partir de maintenant par les mêmes appels `addScreenTime/addUsage/addChallenge` (on connaît l'heure locale à l'ajout). Nouveau champ d'encodage en fin de ligne (rétro-compatible, comme les champs précédents). La vue J n'aura donc des barres horaires qu'à partir de l'installation de cette version ; avant : « Pas de données » horaire, mais le total du jour s'affiche quand même.
4. La série « par jour » utilise les limites actuelles pour juger les jours passés (comme l'Accueil aujourd'hui) : une limite modifiée réécrit le passé. Option : figer « jour validé » à la clôture du jour (champ `DayStats.streakOk`). À décider.

## 3. Mesures de référence (Health, font_scale 1,3, 3 px/dp)

Source : health_energy_j/s/m/a. Colonne PushBlock remplie en phases 1 et 3 (écart toléré ±5 %).

### 3.1 Écran détail

| Élément | Référence | PushBlock | Écart |
|---|---|---|---|
| Marges latérales sélecteur / boutons / liste | 48 px = 16 dp (sélecteur et liste) ; texte (période, chiffre, phrase, titres) à 72–75 px = 24 dp | — | — |
| Header : flèche | glyphe 48 px de large à x = 60 ; titre « Energy Burned » commence x = 174, cap 54 px = 18 dp (≈ 25 dp d'em) ; centre vertical y = 245 px | — | — |
| Sélecteur J S M 3M A | y 355 → 475 = **120 px = 40 dp**, 5 segments de **244–245 px = 81,5 dp**, écart **6 px = 2 dp** | — | — |
| Segment actif | #7FCFFF, pilule complète (rayon 60 px = 20 dp), libellé foncé | — | — |
| Segment inactif | #1E1F20 ; coins extérieurs de l'ensemble rayon 60 px (20 dp), **coins intérieurs rayon 25–26,5 px ≈ 8,5 dp**, libellé #E2E2E2 | — | — |
| Libellé segment | cap 41 px (13,7 dp ⇒ em 19 dp) | — | — |
| Ligne période | texte « Oct 24–30 » cap 55 px (em ≈ 25,6 dp), couleur #E2E2E2 ; centre y ≈ 569 px | — | — |
| Boutons ‹ › ↺ | **96 × 120 px = 32 × 40 dp**, rayon 49,5 px (≈ 16 dp, quasi pilule), fond #1E1F20, écart **49 px ≈ 16 dp**, bord droit à 1271 px (marge droite 24 dp) | — | — |
| Grand chiffre | chiffres 99–100 px (33 dp ⇒ em 46 dp), « 2,504 » ; ligne de base y = 835 | — | — |
| Unité (« cal per day (avg) », « of 2,591 cal ») | gras, chiffres 45–46 px (15,2 dp ⇒ em 21 dp), même ligne de base ; espace entre chiffre et unité ≈ 12 px (4 dp) | — | — |
| Phrase de coaching | 2 lignes, interligne ≈ 54 px (18 dp), x-height ≈ 18 px, #E2E2E2 atténué ; première ligne y ≈ 906–934 | — | — |
| Jauge circulaire (J) | voir §3.5 | — | — |
| Graphique : zone | de x = 72 px (24 dp) à (début colonne d'axe − 35 px ≈ 12 dp) ; colonne d'axe Y alignée à gauche à x = 1172 px ; hauteur : valeur max en haut y = 1098, zéro en bas y = 1595 → **≈ 497 px = 166 dp** | — | — |
| Axe Y | 4 graduations : max, 2/3, 1/3, 0 (« 129 / 86 / 43 / 0 ; 3,087 / 2,058 / 1,029 / 0 ») + valeur d'objectif insérée à sa hauteur ; centrées sur leur ligne ; chiffres 31 px (10,3 dp ⇒ em 14,4 dp), gris #C4C7C5 ; **valeur d'objectif colorée #43DCD0** | — | — |
| Ligne d'objectif | 6 px = 2 dp d'épaisseur, #35A098 (teal à ~70 %), sur toute la zone de barres, **derrière le sceau et au-dessus des barres sombres** | — | — |
| Barres 7 (S) | largeur **129 px = 43 dp**, pas 152 px = 50,7 dp, écart 23 px (7,7 dp), extrémités pleinement arrondies (pilule) | — | — |
| Barres 24 (J) | largeur **35 px = 11,7 dp**, pas 46,5 px = 15,5 dp, écart 11,5 px (3,8 dp), pilule ; zone 1116 px (slot 0 à x = 72) | — | — |
| Barres 30 (M) | largeur **24 px = 8 dp**, pas 35,5 px = 11,8 dp, écart 11,5 px (3,8 dp), pilule | — | — |
| Barres 12 (A) | largeur **73 px = 24,3 dp**, pas 88,5 px = 29,5 dp, écart 15,5 px (5,2 dp), pilule | — | — |
| Barres 3M (≈ 13) | **pas de référence** (readiness_3m est une courbe). Proposition : géométrie de A appliquée à 13 pas (largeur ≈ 22,7 dp) | — | — |
| Couleurs barres | objectif atteint **#00867D** (+ sceau) ; non atteint **#43DCD0** ; en J (pas d'objectif horaire) : #43DCD0 ; hauteur ∝ valeur / max de l'axe | — | — |
| Sceau sur barre | disque dentelé **111 px = 37 dp** = largeur de barre − 18 px (6 dp), décalé de **9 px = 3 dp** du haut de la barre, #5EF2E2, coche foncée | — | — |
| Graduations X | S/M/T… centrées sous chaque barre (W) ; en J : traits courts + 0 4 8 12 16 20 23 ; en M : 1 5 10 15 20 25 30 ; texte #C4C7C5, cap ≈ 36 px (12 dp) ; traits ≈ 8 px de long | — | — |
| Section liste : titre | « Oct 24–30 » (cap 55 px, même taille que la ligne période), colonne droite « Daily average » en M/3M (gras, aligné à droite à x = 1273) ; titre à y ≈ 1812 | — | — |
| Liste : rangées | **233 px = 77,7 dp** de haut, écart **6 px = 2 dp**, x = 48 → 1295 (16 dp de marge), fond #1E1F20 | — | — |
| Liste : rayons | **1re rangée : coins hauts 99,5 px (≈ 33 dp)**, tous les autres coins **26,5 px (≈ 9 dp)** (la dernière : coins bas grands, à vérifier) | — | — |
| Liste : texte | libellé cap 45 px (15 dp ⇒ em 21 dp) à x = 121 (retrait 24 dp) ; valeur chiffres 63,5 px (21 dp ⇒ em 29,6 dp), « cal » même taille, aligné à droite à x ≈ 1245 | — | — |
| Sceau vert liste | **51 px = 17 dp**, #82DA8A, à gauche de la valeur, écart ≈ 15 px | — | — |

### 3.2 Hub (fitness_6, carte pleine largeur « Steps »)

| Élément | Référence | PushBlock | Écart |
|---|---|---|---|
| Carte | x 50 → 1293 (marge ≈ 16 dp), **hauteur 461 px = 153,7 dp** (corrigé, voir §3.4), rayon **42,5 px ≈ 14 dp**, fond #1E1F20, écart entre cartes **24–25 px = 8 dp** | — | — |
| Titre « Steps » | cap 42 px (14 dp ⇒ em 19,6 dp) ; x = 97 (retrait 47 px ≈ 16 dp) ; cap top y = carte + 65 px (21,7 dp) | — | — |
| Valeur « 3,305 » | chiffres 81 px (27 dp ⇒ em 37,7 dp), cap top y = carte + 194 px | — | — |
| Ligne de contexte | « Today • 6,695 to go », cap 42 px (14 dp ⇒ em 19,6 dp), cap top y = carte + 350 px ; base du texte à 69 px (23 dp) du bas de la carte | — | — |
| Mini-graphique (7) | zone x 786 → 1247 (**154 dp**, retrait droit 46 px ≈ 16 dp) ; barres **48 px = 16 dp** de large, pas **66 px = 22 dp**, écart 18 px = 6 dp ; base y = carte + 339 px ; hauteur max ≈ 131 px (44 dp) ; barres basses en pilule aplatie (rayon = hauteur/2, 27 px mini) | — | — |
| Ligne d'objectif | 3 px = 1 dp, #38A39C, de x = 786 à 1247, y = carte + 218 px | — | — |
| Sceau | ≈ 40 px (13,3 dp), décalé de 6 px (2 dp) du haut ; barre atteinte #00867D ; autres #43DCD0 | — | — |
| Lettres jours | cap ≈ 35 px (11,7 dp ⇒ em 16,3 dp), centrées sous les barres, rangée y = carte + 355 → 412 (bas du disque à 48 px = 16 dp du bas de la carte) | — | — |
| Disque du jour | **56–58 px ≈ 19 dp**, #323636, lettre en gras blanche | — | — |
| Titre de section (« Daily activity ») | cap 43–44 px (≈ 14,5 dp ⇒ em 20,5 dp) à x = 75 (24 dp) | — | — |
| « Exercise days » (health_onglet_2) | 7 barres pleines (4 avec coche foncée sur #43DCD0, 3 vides #263E3B-ish), même rythme de pas | — | — |

### 3.3 Textes : fixes ou à l'échelle ?

Les tailles mesurées (em en dp à 1,3) ne tombent pas sur un multiple simple de 1,3 (ex. grand chiffre 46 dp ≈ 36 sp × 1,28 ; liste 29,6 dp ≈ 22–23 sp ; axe 14,4 dp ≈ 11 sp × 1,31 ; libellés 20–21 dp ≈ 16 sp × 1,3). Hypothèse de travail : **tous les textes suivent l'échelle** (sp), avec la mise à l'échelle **non linéaire d'Android 14** pour les grandes tailles (< 1,3× au-dessus de ~20 sp), ce qui explique les écarts de 1,28 vs 1,3. Seule exception probable : le texte des graduations/valeurs dans les barres (aucun texte dans les barres). Méthode (comme l'Accueil) : implémenter avec les sp candidats, comparer à 1,3 par capture, ajuster l'axe ; **la vérification à 1,0 se fait en `@Preview(fontScale=1.0f/1.3f)` seulement.** Risque à signaler : les aperçus Compose utilisent une conversion linéaire, donc un écart de ~2 % sur les gros chiffres peut apparaître entre aperçu et téléphone — je le mesurerai sur capture du téléphone (lecture seule).
Axes de police : `HealthDigit` (wght 460, ROND 100, opsz 24) pour le grand chiffre, `HealthValue` (445/100/12/wdth 90) pour valeurs de carte/liste, `HealthLabel` (550/50/12) pour libellés ; à confirmer par balayage sur les captures détail.

### 3.4 Hauteur des cartes du hub — méthode (correction)

Première mesure fausse : colonne de pixels à x = 60, à 10 px du bord de la carte, donc dans l'arrondi des coins (rayon 42,5 px) → 429 px (143 dp) au lieu de la hauteur réelle. Méthode retenue : colonne **x = 700** (milieu de la carte, bords rectilignes, hors texte à gauche et hors mini-graphique), masque « couleur = fond de carte #1E1F20 ± 6 », plus long segment vertical continu.
fitness_6 : Steps y 1264 → 1724 (461 px = **153,7 dp**) ; Distance 1749 → 2209 (461) ; Hourly activity 2234 → 2694 (461) ; carte précédente 635 → 1095 (461). Écart entre cartes 24 px = 8 dp.
fitness_5 : Energy burned 1199 → 1659 (461), RHR 714 → 1174 (461), VO2 max 2169 → 2629 (461). Même hauteur sur toutes les cartes pleine largeur (461 px ≈ 153,7 dp ; ta valeur 152 dp = 456 px, écart 1 %). Largeur : x 50 → 1293.

### 3.5 Jauge de la vue J (health_energy_j, px puis dp)

- Diamètre extérieur **234 px = 78 dp** (x 1056 → 1289), centre (1172,5 ; 871) ; haut du cercle y = 754, bord droit à 55 px (18 dp) du bord d'écran ; le centre vertical est à 871, soit ≈ au milieu de la zone chiffre + phrase (736 → 934 + 17 px).
- Épaisseur du trait **37 px ≈ 12,3 dp** (rayon extérieur 117 px, rayon de la ligne médiane 98,5 px = 32,8 dp), extrémités arrondies.
- Arc ouvert en bas : balayage de la piste **≈ 289° ≈ 290°**, symétrique autour de 6 h (départ à 7 h environ : angle Compose de départ ≈ 125° horaire depuis 3 h, balayage 290°). Sens horaire. Vérifié : avancement mesuré 1746 / 2591 = 67,4 % ↔ arc rempli 194° / 289° = 67,2 %.
- Couleurs : arc **#43DCD0**, piste **#1B3332** (teal sombre), fond #131314.
- Icône centrale : flamme contour, **≈ 16 × 20 dp** (47 × 60 px, y 840 → 900), #43DCD0, centrée (le sujet dit « icône en haut à droite » : c'est la jauge qui est en haut à droite ; l'icône est au centre de la jauge).

### 3.6 Titres de section / sous-titres de l'onglet (fitness_4, fitness_5)

| Élément | Mesure |
|---|---|
| « Key metrics » (titre de section) | capitale K **55 px (18,3 dp ⇒ em ≈ 25,6 dp)**, x = 77 (24 dp), ligne de base y = 1646, #E2E2E2 |
| « See all » (action à droite) | capitale 42 px (14 dp ⇒ em 19,5 dp), #AAC6FA, bord droit x = 1280 (retrait 64 px ≈ 21 dp), même ligne de base que le titre |
| « Cardio fitness » (sous-titre de groupe) | capitale ≈ 44 px (14,7 dp ⇒ em ≈ 20,5 dp), x = 74 (24 dp), ligne de base y = 1810, #E2E2E2 |
| Espacements | base « Key metrics » 1646 → capitale du sous-titre 1765 = 119 px (≈ 40 dp) ; base du sous-titre 1810 → haut de la carte 1873 = 63 px (21 dp) |
| « Weekly leaderboards » (autre titre de section, fitness_4) | cap 58 px, gras plus lourd (≈ titre de page) — non utilisé |

Dans PushBlock : « Temps d'écran » et « Activité » = style de « Key metrics » (sans « See all ») ; les noms de groupe n'ont pas de sous-titre supplémentaire.

## 4. Design et architecture proposés

- Fichiers : `progress/ProgressModel.kt` (périodes, plages, séries de barres, objectif atteint, phrases — tout pur et testé), `ui/components/ProgressChart.kt` (barres + ligne + sceau + axe), `ui/screen/ProgressDetailScreen.kt`, `ui/screen/ProgressHubScreen.kt` (ancien `ProgressScreen`/`ProgressLogic` supprimés en phase 3 quand plus rien ne les utilise).
- Métriques : `ScreenTotal`, `App(pkg)`, `PushUps`, `Streak` ; couleur = tuile Accueil (`PbTiles.Purple/Green/Teal/Orange`) : ton clair = non atteint, ton foncé + sceau = atteint.
- Navigation : état `progressRoute: (Metric, Period, origin)?` dans `MainShell` (écran plein par-dessus, `BackHandler` revient à l'origine : Accueil ou Progrès) ; plus de `ProgressFocus` ; tuiles : SCREEN_TODAY → (ScreenTotal, J), AVERAGE_SCREEN → (ScreenTotal, S), BLOCKED_APP → (App, J) *(même si non bloquée ; si bloquée on garde le défi — à confirmer)*, anneau Pompes jour / tuile Pompes → (PushUps, J), Pompes semaine → (PushUps, S), STREAK / BEST_STREAK → (Streak, S).
- En-tête du hub : identique à l'Accueil (`TopRow` avec chip flamme + titre, coin droit vide).
- Période : J = jour courant, S = 7 jours glissants se terminant au jour affiché, M = mois calendaire, 3M = 13 semaines (lun–dim) finissant à la semaine courante, A = 12 mois glissants ; navigation ‹ › par période, ↺ retour à la période courante, › grisé sur la période courante.
- « Atteint » (sceau) : écran/appli = jour **terminé** sous la limite (jamais le jour en cours) ; pompes = ≥ objectif ; série = jour validé.

## 5. Décisions validées (réponses phase 0)

1. Compteurs horaires à partir de maintenant, pour l'écran total et chaque appli surveillée, + **horodatage de chaque défi de pompes** (pompes par heure). Avant leur existence, la vue J = total + jauge + phrase, sans barres, avec « Pas de détail horaire pour ce jour ».
2. `KEEP_DAYS = 400`.
3. **Clôture de jour figée** : à la clôture de chaque jour on stocke les limites (écran total, par appli), l'objectif pompes et « jour validé » (série). Sceaux et série du passé = valeurs figées ; le jour en cours utilise les limites actuelles.
4. 3M = une barre par semaine, mois en libellés X (comme readiness_3m), géométrie de barres de A.
5. Tuile « Appli bloquée » : bloquée → défi ; non bloquée → détail de l'appli (J), qui remplace la feuille « temps restant ».
6. Données factices : build debug uniquement, source séparée en mémoire, jamais écrite dans les stats/série, activée par un interrupteur debug.
7. Polices : tout suit l'échelle (non-linéarité Android 14+). Référence de vérité = captures du téléphone à 1,3 (lecture seule) ; `@Preview` 1,0 seulement pour vérifier que rien ne casse.

## 6. Phase 1 — ce qui est fait (état au 30/10/2026)

**Données (`stats/`, `usage/UsageTracker`, `home/HomeLogic`)**
- `DayStats` : `screenHours` (ms par heure locale), `appHours` (par appli surveillée), `challengeLog` (horodatage + répétitions de chaque défi, blocage ou libre), `frozen` (`FrozenDay` : limite d'écran, limites par appli, objectif pompes, « jour validé »). Encodage : champs 10 à 13 en fin de ligne, anciennes lignes relues sans changement. `KEEP_DAYS = 400`.
- Les durées sont réparties par heure à l'ajout (`addHours` coupe un segment qui chevauche plusieurs heures ; ce qui dépasse minuit est borné au jour concerné).
- Clôture : `UsageTracker.freezePastDays()` (une fois par jour, **avant** le traitement de l'événement qui franchit minuit, pour que les assouplissements de minuit ne rétro-agissent pas ; aussi au chargement). `HomeLogic.underLimits` lit `frozen.validated` pour les jours clos ; `dayValid` = ancienne règle, réutilisée à la clôture.
- Tests : `StatsDataTest` (+ heures, minuit, journal, clôture), `ProgressModelTest` (plages, libellés, sceaux jour clos seulement, axe, M/3M/A, navigation) — suite complète verte.

**Modèle (`progress/ProgressModel.kt`)** : `DaySource` (valeur, objectif figé, heures, textes) → `DetailModel` (barres, axe en tiers ronds avec l'objectif inséré, libellés X, liste, phrase). `ScreenTotalSource` pour l'écran total. Écarts assumés par rapport à Health : l'axe est arrondi à des tiers « ronds » (minutes) au lieu de prendre le maximum exact, pour des graduations lisibles (« 1 h / 2 h / 3 h » plutôt que « 1 h 07 »).

**UI** : `ui/components/ProgressChart.kt` (barres en pilule, ligne d'objectif derrière les barres à 70 %, sceau dentelé 12 crans sur les barres ≥ 20 dp atteintes, colonne d'axe alignée à gauche, graduations X ; dimensions dans `ChartDims`), `ProgressGauge.kt` (290°, départ 125°), `ui/screen/ProgressDetailScreen.kt` (positions verticales par lignes de base : `paddingFromBaseline`, valeurs du §3 ; aperçus à 1,0 et 1,3), couleurs/polices (`HealthBody`, `HealthUnit`) ; `Screen.PROGRESS_DETAIL` ; point d'entrée provisoire : tap sur la carte « Écran total » de l'ancien Progrès (la navigation depuis l'Accueil = phase 3).
**Données factices** : `progress/ProgressDebug.kt`, interrupteur dans Outils développeur (7 appuis sur le titre de l'Accueil), debug seulement, en mémoire, jamais écrit.

**Polices, positions et tableau** : tailles initiales et axes d'abord supposés ; calibrés ensuite sur les captures, voir §7 (valeurs définitives).

## 7. Phase 1 — mesures finales (captures du téléphone à 1,3, données factices ; px, 3 px = 1 dp ; tolérance ±5 %)

Outils : `docs/ref/tools/measure_detail.py` (détection identique sur la référence et sur PushBlock, `--cmp ref pb`), `fit_font.py` (axes de police), `measure_chart.py`. Références : `health_energy_j/_s/_m/_a`, `health_sleep_s/_m/_3m` ; PushBlock : captures `adb screencap` de l'écran Écran total en J, S, M, 3M, A.

| Mesure | Référence | PushBlock | Écart |
|---|---:|---:|---:|
| Sélecteur : hauteur | 120.0 | 120.0 | +0.0 % |
| Sélecteur : largeur d'un segment | 244.8 | 244.8 | +0.0 % |
| Sélecteur : écart | 6.0 | 6.0 | +0.0 % |
| Sélecteur : rayon des coins intérieurs | 25.0 | 25.0 | +0.0 % |
| Sélecteur : rayon du segment actif | 60.5 | 60.5 | +0.0 % |
| Sélecteur : hauteur de capitale du libellé | 41.0 | 42.0 | +2.4 % |
| Titre : hauteur de capitale | 54.0 | 56.0 | +3.7 % |
| Titre : x de départ | 174.0 | 171.0 | -1.7 % |
| Flèche retour : hauteur | 48.0 | 48.0 | +0.0 % |
| Boutons ‹ › ↺ : largeur | 96.0 | 96.0 | +0.0 % |
| Boutons : hauteur | 120.0 | 120.0 | +0.0 % |
| Boutons : écart | 48.0 | 48.0 | +0.0 % |
| Boutons : bord droit | 1271.0 | 1271.0 | +0.0 % |
| Boutons : rayon | 49.5 | 49.5 | +0.0 % |
| Période : hauteur d'encre | 57.0 | 57.0 | +0.0 % |
| Période : ligne de base | 597.0 | 597.0 | +0.0 % |
| Grand chiffre : hauteur | 100.0 | 100.0 | +0.0 % |
| Grand chiffre : ligne de base | 835.0 | 835.0 | +0.0 % |
| Graphique : hauteur zone (graduation haute → 0) | 498.0 | 497.5 | -0.1 % |
| Graphique : centre graduation haute | 1096.5 | 1096.5 | +0.0 % |
| Graphique : centre graduation 0 | 1594.5 | 1594.0 | -0.0 % |
| Ligne d'objectif : épaisseur | 6.0 | 7.0 | +16.7 % |
| Libellés X : ligne de base (S) | 1669.0 | 1670.0 | +0.1 % |
| Libellés X : hauteur (S) | 35.0 | 36.0 | +2.9 % |
| Liste : hauteur de rangée | 233.0 | 233.0 | +0.0 % |
| Liste : écart | 6.0 | 6.0 | +0.0 % |
| Liste : rayon haut de la 1re rangée (ajusté, même fonction) | 85.5 | 85.5 | +0.0 % |
| Liste : rayon des autres coins (ajusté) | 13.0 | 13.0 | +0.0 % |
| Liste : hauteur d'encre du libellé | 45.0 | 47.0 | +4.4 % |
| Liste : hauteur d'encre de la valeur | 63.0 | 64.0 | +1.6 % |
| Liste : x du libellé | 121.0 | 122.0 | +0.8 % |
| Liste : bord droit de la valeur | 1242.0 | 1242.0 | +0.0 % |
| Barres 7 (S) : écart (pas − largeur) | 23,0 | 22,2 | −3,3 % |
| Barres 24 (J) : écart (pas − largeur) | 11,5 | 10,5 | −8,7 % (1 px, bruit d'anticrénelage : voir formule) |
| Barres 30 (M) : écart | 11,5 | 11,0 | −4,3 % |
| Barres 12 (A) : écart | 11,5 | 11,0 | −4,3 % |
| Pas des barres 7 (S) : mesuré / prédit par (x₀ axe − 35 − 72)/n | 152,0 / 152,1 | 162,3 / 162,6 | formule vérifiée des deux côtés (≤ 0,3 %) |
| Pas des barres 24 (J) | 46,5 / 46,5 | 44,5 / 44,6 | ≤ 0,3 % |
| Pas des barres 30 (M) | 35,5 / 35,5 | 38,0 / 37,9 | ≤ 0,3 % |
| Pas des barres 12 (A) | 88,5 / 88,6 | 95,0 / 94,8 | ≤ 0,3 % |
| Largeur des barres (pas − écart) 7 / 24 / 30 / 12 | 129 / 35 / 24 / 77 | 140 / 34 / 27 / 84 | écart = largeur de la colonne d'axe (« 3,087 » vs « 5h »), la formule est la même |
| Graduations X (J) : début / longueur / largeur | 1611 / 12 / 7 | 1611 / 12 / 7 | 0 % |
| Jauge J : diamètre / trait / haut / marge droite | 234 / 36 / 754 / 54 | 234 / 37 / 754 / 55 | 0 % / +2,8 % / 0 % / +1,9 % |
| Phrase : hauteur de capitale | 42 | 43 | +2,4 % |
| Sceau W (barre 128 → sceau) | 111 (0,867) | 121 (0,871) | proportion +0,5 % |
| Sceau A (barre 77 → sceau) | 61 (0,792) | 61 (barre 79 : 0,772) | −2,5 % |
| Tailles de police dp (em, ajustées par fit_font) : titre / période / grand chiffre | 24,6 / 25,0 / 43,9 | idem à ±2 % (hauteurs d'encre ci-dessus) | |

**Lecture** : tout est à ±5 % sauf deux lignes de bruit de mesure : l'épaisseur de la ligne d'objectif (6 px réf en S, 7 px réf en M et A ; PushBlock 7 px = 2 dp + anticrénelage) et l'écart des barres de J (1 px). La largeur des barres diffère entre Health et PushBlock **uniquement** parce que la colonne d'axe n'a pas la même largeur (« 3,087 » vs « 5h ») ; le pas suit la même formule des deux côtés. 3M n'a pas de référence en barres : géométrie des 13 barres selon la formule (écart 3,8 dp), libellés de mois comme `health_sleep_3m` (ticks hebdomadaires, nom du mois centré sous le tick de sa première semaine).

### Pas des barres : la zone du graphique dépend de la largeur des libellés de l'axe (démonstration)
Règle : bord droit de la zone = x₀ de la colonne des libellés − 35 px (11,7 dp) ; la colonne est alignée à gauche, son bord droit est à ≈ 51-52 px (17 dp) du bord de l'écran ; zone = de 72 px (24 dp) à ce bord ; pas = zone / nombre de barres. Mesure (masque gris #C6C6C6 des graduations, y < 1605 px pour exclure les traits X ; bord droit = début de la 1re case + n × pas) :

| Capture | libellé le plus long (largeur) | x₀ libellés | bord droit zone | écart zone → libellés | libellés → bord écran |
|---|---|---:|---:|---:|---:|
| Health energy_j | « 129 » (69 px) | 1224 | 1188,2 | 35,8 px (11,9 dp) | 51 px |
| Health energy_s | « 3,087 » (120 px) | 1172 | 1136,5 | 35,5 px (11,8 dp) | 52 px |
| Health energy_m | « 6,035 » (120 px) | 1172 | 1137,2 | 34,8 px (11,6 dp) | 52 px |
| Health energy_a | « 3,304 » (122 px) | 1170 | 1134,2 | 35,8 px (11,9 dp) | 52 px |
| Health sleep_s / _m / _3m (courbes : bande de l'objectif) | « 9h », « 16h », « 8h » | 1237 / 1218 / 1237 | bande ≈ 1200 / 1183 / 1200 (estimée sur l'image) | ≈ 36-39 px | 56-57 px (« h » sans jambage) |

L'écart zone → libellés est constant (35,5 ± 0,5 px) pour des libellés de 69 à 122 px de large, donc la zone **dépend bien** de la largeur de la colonne. Avec « 5h » (49 px) contre « 3,087 » (120 px), la zone de PushBlock s'étend de 71 px : pas prédit = (1245 − 35 − 72)/7 = 162,6 contre (1172 − 35 − 72)/7 = 152,1, soit **+6,9 %**, exactement l'écart mesuré (162,3 / 152). Écart accepté. Marge droite corrigée de 16 à 16,6 dp : sur les captures de la phase 2, les libellés sont à 52-53 px du bord de l'écran (Health : 51-52).

### Couleurs (RGB mesurés sur les captures, référence Health vs PushBlock)
| Élément | Référence | PushBlock |
|---|---|---|
| Sélecteur actif : fond / texte | #7FCFFF / #023256 | #7FCFFF / #023256 (bleu clair de Health conservé pour toutes les métriques) |
| Sélecteur inactif : fond / texte | #1E1F20 / #C6C6C6 | identique |
| Boutons ‹ › ↺ : fond | #1E1F20 | #1E1F20 |
| Boutons : icône active / grisée | #C6C6C6 / #5E5E5E | #C6C6C6 / #5E5E5E |
| Barre claire (objectif non atteint) | #43DCD0 | #845ABC (ton clair de la tuile Écran, violet) |
| Barre foncée (atteint) | #00867D | #5A3191 (ton foncé de la tuile) |
| Sceau sur barre : fond / coche | #5EF2E2 / foncé | #F0DAFF / #421379 |
| Ligne d'objectif (sur fond #131314) | #35A098 (clair à 70 %) | #63458A (clair à 70 %) |
| Étiquette d'objectif | #42DED2 | #865ABE (ton clair) |
| Graduations Y et X | #C6C6C6 | #C6C6C6 |
| Fond des rangées de liste | #1E1F20 | #1E1F20 |
| Sceau vert de la liste | #82DA8A | #82DA8A |
| Jauge : arc / piste / icône | #43DCD0 / #1B3332 / #42DED2 | #845ABC / #421379 / #865ABE |

Ce que donne le violet par rapport aux deux teals (rapport de contraste WCAG) : clair/foncé **1,83** (teal 2,63) ; clair/fond **3,69** (teal 10,95) ; foncé/fond **2,02** (teal 4,16) ; sceau/foncé **7,09** (teal 3,25). Les deux tons du violet sont donc moins distincts entre eux et la barre foncée se détache peu du fond, mais le sceau ressort davantage. Ce sont les tons déjà définis pour la tuile (décision validée) ; à revoir seulement si tu le demandes.

### Rayons (même fonction d'ajustement des deux côtés) : correction de mes valeurs de la phase 0
Mes rayons de phase 0 (33 dp / 9 dp / 8,5 dp) étaient trop grands : l'ajustement donne, à fonction identique, 85,5 px (1re rangée) et 13 px (autres rangées) sur Health, et PushBlock les atteint avec **28 dp** (coins hauts de la 1re rangée) et **4 dp** (autres coins) ; coins intérieurs du sélecteur **8 dp**. Valeurs de Material 3 (grand / très petit / petit).

### Polices (méthode de l'Accueil, `fit_font.py`)
Balayage opsz × wdth × wght × ROND d'un rendu PIL de la police variable, à hauteur d'encre égale, comparé en largeur et en masse d'encre à la capture. **ROND = 100 partout.** Retenu : corps `wght 440 / opsz 14 / wdth 100` (phrases, titre, libellés, graduations) ; période et titres de liste `500 / 16 / 100` ; grand chiffre `485 / 24 / 100` ; unités en gras (« par jour (moy.) ») `620 / 14 / wdth 95` ; valeur de liste `540 / 16 / 100`. Tailles : toutes suivent l'échelle ; non-linéarité Android 14 confirmée (45 sp ≈ ×1,0 à 1,3 ; 20 sp ≈ ×1,3) : grand chiffre **45 sp** (≈ 44 dp), période et titres de liste **22 sp**, titre **19,4 sp**, valeur de liste **27 sp**, unités en gras **16 sp**, phrase **14,6 sp**, sélecteur **14 sp**, graduations Y 11 sp / X 12 sp.
**Durées comme Sleep** : « h » et « m(in) » sont dans la même police que les chiffres, à ≈ 70 % de la taille (95 px contre 135 px mesurés sur « 7h 45m ») : 31,5 sp contre 45 sp ; idem en liste (19 sp contre 27 sp).

### Axe Y (règles de Health, vérifiées sur energy_*, sleep_*)
- **Durées** : maximum = plus grande valeur (ou l'objectif si plus grand) arrondie à l'**heure supérieure** ; sous une heure, à la **minute** supérieure ; graduations aux **tiers exacts** ; libellés **tronqués** à l'heure (« 16h », « 10h », « 5h », « 0h » comme sleep_m ; « 47min », « 31min », « 15min », « 0min » sous une heure).
- **Comptes** (pompes) : maximum exact, tiers exacts, libellés arrondis (energy : 6 035 / 4 023 / 2 012 / 0).
- **Étiquette d'objectif** (couleur de la métrique) : valeur exacte (« 3h », « 2h30 », « 150 ») ; elle **masque une graduation trop proche**. Seuil mesuré : masquée à 0,096 (energy_m : 2 012 près de 2 591) et 0,117 (energy_a : 2 203 près de 2 591) de la hauteur, affichée à 0,161 (energy_s : 3 087 et 2 058 autour de 2 591). Retenu : **0,139** (milieu de l'intervalle 0,117–0,161, soit 23 dp ≈ la hauteur d'une étiquette de 11 sp à 1,3 plus son interligne).

### Autres décisions de cette itération
- Mois en cours : du 1er à **aujourd'hui** (Health : « Oct 1–30 » le 30), donc 30 barres ; mois passé : en entier.
- Listes M et 3M : en-tête de colonne « **Moy. par jour** » (la forme longue « Moyenne par jour » chevauchait le titre de période en A) ; seconde ligne à droite « **Sous la limite 4 jours** » (hauteur 108,7 dp comme Sleep, valeur à 48,7 dp, seconde ligne à 85,4 dp). Pompes : « Objectif atteint 4 jours ».
- Une barre de valeur nulle n'est pas dessinée (heure sans usage).
- Données factices : désactivées ; les vraies stats n'ont pas été touchées (1 seul jour, 20756, fichier inchangé : même empreinte avant/après ; les compteurs horaires réels fonctionnent : « 18=441936 » = 7 min 22 à 18 h).

## 8. Phase 2 — détails applis, Pompes, Série (mesures sur le téléphone, données factices)

**Code** : `progress/ProgressSources.kt` (`AppSource`, `PushUpsSource`, `StreakSource`) sur le gabarit commun ; `DaySource` reçoit des réglages par défaut (`sealsToday`, `rowUnit`, `listHeader`, `rowSubtitles`, `aggregate`, `aggParts`, `metAgg`, `periodHeadline`, `axisLabelPrecise`) ; `DetailModel.binary` ; clés de métrique `screen`, `app:<package>`, `pushups`, `streak` ; entrées provisoires : taps sur les cartes de l'ancien onglet Progrès (le hub et l'Accueil = phase 3). Tests : `ProgressSourcesTest` (8 tests) ; suite complète verte.

**Règles par métrique**
- **Appli** : temps de l'appli (`perApp`), limite de l'appli figée à la clôture (jamais la limite actuelle pour un jour clos), heures d'après `appHours` (une appli non utilisée un jour où les compteurs horaires existent = 24 zéros). Couleurs de la tuile Appli (vert). Sceau : jour clos sous la limite.
- **Pompes** : valeur = pompes du jour, objectif figé à la clôture ; **sceau dès que l'objectif du jour est atteint, aujourd'hui compris** ; heures d'après l'horodatage des défis (`challengeLog`), pas de détail horaire avant le journal. Axe : maximum **exact**, tiers exacts, libellés arrondis, séparateur de milliers insécable ; étiquette d'objectif (« 150 ») masquant la graduation proche. En-tête de liste « Moy. par jour », seconde ligne « Objectif atteint N jours ». Couleurs de la tuile Pompes (teal).
- **Série** : jour oui/non. Jour clos : valeur figée (`validated`) ; aujourd'hui : règle actuelle, **non validé tant qu'une appli est bloquée** ; jours sans enregistrement depuis le premier jour de stats : validés (comme le calcul de la série). J : « Validé » / « Pas validé » et phrase, pas de graphique. S et M : barres **pleine hauteur**, claires + coche si validé, sombres sinon (`binary`, pas d'axe ni d'objectif). 3M et A : barres = nombre de jours validés de la semaine / du mois, axe en nombres exacts, sceau si tous les jours sont validés et la période est close. Grand chiffre « 4 sur 7 jours » ; phrase « Tu as validé 4 jours sur 7. Série actuelle : 3 jours, record : 5 jours. » ; listes « Jours validés » (« 6 sur 7 j »), pas de seconde ligne.
- Axe en durées trop court (max de 2 h : « 2h, 1h, 0h, 0h » avec la troncature à l'heure) : les étiquettes tronquées en double basculent sur des étiquettes précises (« 2h », « 1h20 », « 40min », « 0 »). Écart assumé avec la règle de troncature, voir questions.
- J sans donnée sur le jour (Pompes, jour de 0 pompe) : pas de graduation Y ; barre de valeur nulle : ni barre ni sceau.

**Vérification du gabarit (captures S de Pompes, Instagram, Série contre `health_energy_s`, même script `measure_detail.py`)** : toutes les lignes du §7 identiques (sélecteur, boutons, période, grand chiffre, liste, libellés X) ; écart maximal hors barres / axe / ligne : Pompes 4 % (hauteur d'encre du libellé de liste), Instagram 5 % (capitale du titre : « Instagram » contre « Energy Burned », formes de lettres), Série 6 % (encre de « Validé » : l'accent dépasse les chiffres, pas un écart de taille).

**Spécifique aux métriques (mesuré)**

| Mesure | Prédit / référence | PushBlock | Écart |
|---|---:|---:|---:|
| Pompes S : bord haut de la barre la plus haute (174 = maximum exact) | 1096,5 (haut de zone) | 1098 | +0,1 % |
| Pompes S : ligne d'objectif 150 (y du centre) | 1165,2 (calculé : 1594,5 − 150/174 × 498) | 1166 | +0,2 % |
| Pompes J (hier) : axe 174 → 87 / 58 / 29 / 0 | tiers exacts, comptes arrondis | 87 / 58 / 29 / 0 | exact |
| Pas des barres, formule (x₀ − 35,2 − 72)/n : Pompes S / M / A / 3M ; Instagram S / A ; Série 3M / A | prédits 160,0 / 37,3 / 93,0 / 85,8 ; 151,4 / 88,3 ; 89,2 / 95,1 | 159,5 / 37,5 / 93,0 / 86,0 ; 151,0 / 88,0 ; 89,0 / 95,0 | −0,4 à +0,5 % |
| Libellés d'axe → bord de l'écran (Pompes M / A / 3M ; Instagram ; Série) | 51-52 px (Health) | 52-53 px | +1 px |
| Barres Série S (7, sans colonne d'axe) : écart / hauteur / pas | 23 px (Health 7 barres) / 497,5 / (1344 − 50 − 35 − 72)/7 = 169,6 | 22,5 / 498 / 169,5 | −2 % / +0,1 % / 0 % (la zone s'étend jusqu'à la marge, faute de graduations) |

**Couleurs par métrique (RGB mesurés sur les captures)**

| Métrique | clair (non atteint) | foncé (atteint) | sceau | étiquette / ligne d'objectif | contraste clair/foncé | clair/fond | foncé/fond |
|---|---|---|---|---|---:|---:|---:|
| Écran total (violet) | #845ABC | #5A3191 | #F0DAFF | #865ABE / #63458A | 1,83 | 3,69 | 2,02 |
| Appli (vert) | #2E7D4F | #173F29 | #E6FFEE | #2E7E4E / #265E3D | 2,34 | 3,68 | **1,57** |
| Pompes (teal) | #1F8F86 | #0F4A45 | #E0FBF8 | #1E8E86 / #1C6A64 | 2,56 | 4,71 | 1,84 |
| Série (orange) | #9A4A00 | #5A2A00 | #FFE8D2 | sans objectif | 1,90 | 2,97 | 1,56 |
| Health (teal, référence) | #43DCD0 | #00867D | #5EF2E2 | #42DED2 / #35A098 | 2,63 | 10,95 | 4,16 |

Les tons foncés des tuiles (conçus comme fonds de tuile) se détachent peu du fond #131314 : 1,56 à 2,02 contre 4,16 chez Health ; la barre « atteint » du vert, de l'orange et du teal est à peine visible (le sceau, lui, ressort : 7 à 11 de contraste). Voir questions.

**Questions pour la suite**
1. Tons foncés : les éclaircir pour les barres (par ex. foncé = ton clair de la tuile assombri de 25 % au lieu du fond de tuile) afin d'approcher le contraste de Health (≥ 3), ou garder les tons des tuiles tels quels ?
2. Axe de durée court (max < 3 h) : garder les étiquettes précises quand la troncature à l'heure donnerait des doublons, ou strictement « 0h » en double ?
3. Pompes S : quand l'objectif est près du maximum, la graduation du haut (174) est masquée par l'étiquette d'objectif (règle mesurée sur Health) ; OK ?

## 9. Corrections de la phase 2 (réponses de l'utilisateur)

**Décisions** : (1) les graphiques n'utilisent plus les tons des tuiles (Health non plus) : palettes « graphique » séparées, les tuiles de l'Accueil ne changent pas ; (2) **écart assumé** : axe de durée court, étiquettes précises (« 2h », « 1h20 », « 40min », « 0 ») quand la troncature à l'heure donnerait des doublons (axe de 2 h : « 2h / 1h / 0h / 0h ») ; (3) graduation masquée par l'étiquette d'objectif : acceptée.

**Palettes de graphique** (`MetricColors` dans `ProgressChart.kt`). Pompes : teals exacts de Health. Violet, vert, orange : teinte de la tuile (violet 266°, vert 144°, orange 28°), saturation 0,85 pour le clair, 1,0 pour le foncé, 0,90 pour le sceau, 0,30 pour la piste, 0,96 pour la coche ; **luminance relative de Health** (clair 0,569, foncé 0,185, sceau 0,714, piste 0,028, coche 0,029). Ligne d'objectif = clair à 70 % sur le fond ; étiquette d'objectif et icône de jauge = clair. Couleurs mesurées sur les captures du hub (RGB identiques aux valeurs ci-dessous).

| Métrique | clair | foncé | sceau | piste jauge | étiquette obj. | ligne obj. (clair 70 %) | coche | clair/foncé | clair/fond | foncé/fond | sceau/foncé |
|---|---|---|---|---|---|---|---|---:|---:|---:|---:|
| Écran (violet) | #D6BBFA | #9749FF | #E6D5FD | #37284A | #D7BEFA | #9B89B5 | #3E038C | 2,62 | 10,92 | 4,17 | 3,25 |
| Appli (vert) | #13E46A | #008A3A | #61F79F | #1C3426 | #13E66B | #13A550 | #013918 | 2,63 | 10,91 | 4,15 | 3,26 |
| Série (orange) | #F5BC86 | #BE5B00 | #FBD5B2 | #3A2C1F | #F6BE8A | #B18964 | #4D2602 | 2,65 | 10,98 | 4,14 | 3,26 |
| Pompes (Health, exact) | #43DCD0 | #00867D | #5EF2E2 | #1B3332 | #42DED2 | #35A098 | #02363A | 2,63 | 10,95 | 4,16 | 3,25 |

**Sceau** (barres, listes, mini-graphiques, Objectifs de l'Accueil) : `ui/components/Seal.kt` (`SealGeometry`, `drawSealBadge`, `SealBadge`).
- Mesure sur `health_energy_s` (barre 111 px, liste verte 51 px) et `health_energy_a` (barre 61 px) : **12 pétales ronds** (pas des dents), rmin/rmax 0,71-0,73, coche **sombre à bouts arrondis** (#023632 sur le sceau teal, #023A22 sur le vert), trait ≈ 0,063 D (barre) et 4,5 px (liste), sommets de la coche (en unités de D depuis le centre) gauche (−0,24 ; 0), bas (−0,09 ; +0,16), droite (+0,21 ; −0,16), emprise 0,47 D × 0,34 D.
- Forme retenue (ajustement sur le profil polaire, écart quadratique 0,024) : rayon extérieur 1 ; 12 cercles de pétale de rayon 0,155 centrés à 0,845 ; disque central de rayon 0,775 ; pétales à k × 30° (haut, bas, gauche, droite). L'ancien sceau (12 ondulations sinusoïdales de 7 %, sans coche en liste) est supprimé partout.
- Coche : trait 0,044 D (au moins 1,1 dp), sommets (−0,19 ; 0), (−0,075 ; 0,115), (0,165 ; −0,125) du centre en unités de D, bouts et jointure arrondis.

| Mesure (même méthode, `seal.py`) | Health | PushBlock |
|---|---|---|
| Pétales | 12 | 12 |
| rmin / rmax, barre | 0,714 | 0,733 (+2,7 %) |
| rmin / rmax, liste | 0,731 | 0,692 (−5,3 %, 51 px : échantillonnage) |
| Coche, emprise / D, barre | 0,47 × 0,34 | 0,44 × 0,31 |
| Coche, emprise / D, liste | 0,47 × 0,34 | 0,46 × 0,35 |
| Coche, sommets (G / bas / D), barre | (−0,24 ; 0) / (−0,09 ; 0,16) / (0,21 ; −0,16) | (−0,23 ; 0) / (−0,10 ; 0,15) / (0,20 ; −0,15) |
| Coche, sommets (G / bas / D), liste | (−0,23 ; 0,01) / (−0,11 ; 0,16) / (0,21 ; −0,14) | (−0,24 ; 0) / (−0,11 ; 0,15) / (0,20 ; −0,15) |
| Épaisseur de la coche (mesure par transformée de distance, ±1 px) | 6,3 px (barre) / 4,5 px (liste) | 7,2 px / 4,5 px |
| Couleur de la coche (teal exact / vert de liste) | #023632 / #023A22 | #02363A / #023A22 |

L'épaisseur en barre reste à +14 % sur la mesure brute mais la précision de la mesure est de ±1 px (0,15 D) : le trait réglé (0,044 D) est celui qui donne 4,5 px en liste. Le sceau « atteint » des Objectifs de l'Accueil utilise le même composant (52 dp, #34A853, coche #0D1F12) ; non capturé sur le téléphone faute d'objectif atteint dans les données réelles (même code que le sceau de liste vérifié ci-dessus). Le morphe pilule → sceau des **tuiles** de l'Accueil (graphics-shapes) n'a pas été touché.

## 10. Phase 3 — hub et navigation (mesures sur le téléphone)

**Code** : `ui/screen/ProgressHubScreen.kt` (en-tête `TopRow` de l'Accueil, fond plat sans dégradé, titres de groupe « Temps d'écran » et « Activité », cartes), `ui/components/MiniBars.kt` (mini-graphique 7 jours glissants, lettres L M M J V S D, disque sur aujourd'hui, ligne d'objectif, sceaux ; Série : barres pleines avec coche / sombres), `progress/ProgressMetrics.kt` (résolution clé → source + palette, partagée par le hub et le détail ; `MetricInputs`). Supprimés : `ProgressScreen`, `ProgressLogic`, `UsageBarChart`, `ProgressFocus`, `ProgressLogicTest` (plus aucun usage). Test : `ProgressMetricsTest`.

**Cartes** : Temps d'écran = Écran total puis une carte par appli surveillée (liste dynamique) ; Activité = Pompes, Série. Valeur : chiffres 36 sp, unités petites (« 1h 18min », « 70 pompes », « 3 j ») ; ligne de contexte : « Aujourd'hui · 1 h 41 restantes », « … limite dépassée de 12 min », « … encore 150 pompes », « … objectif atteint », « Record : 5 j » ; « Pas de données » sans donnée. Le texte de contexte passe sur deux lignes quand il serait recouvert par le graphique. Tap : détail de la métrique (J pour les durées et les pompes, S pour la série).

**Navigation depuis l'Accueil (directe, sans passer par Progrès)** : Écran du jour → Écran total (J) ; Écran moy./jour → Écran total (S) ; Appli bloquée → défi si bloquée, sinon détail de l'appli (J), qui remplace la feuille « temps restant » ; anneau Pompes du jour → Pompes (J) ; anneau / tuile Pompes semaine → Pompes (S) ; Série et Meilleure série → Série (S). Retour : Accueil depuis une tuile, onglet Progrès depuis le hub (`Screen.PROGRESS_DETAIL`, `tab` inchangé). Vérifié sur le téléphone : Écran du jour → détail J puis retour à l'Accueil ; anneau Pompes → détail Pompes J puis retour.

**Mesures** (fitness_6 « Steps » et fitness_5 « Energy burned » ; PushBlock : cartes Pompes et Écran total du hub ; 3 px = 1 dp ; `measure_hub.py`) :

| Mesure | Steps (réf) | Pompes (PB) | Écart | Energy (réf) | Écran total (PB) | Écart |
|---|---:|---:|---:|---:|---:|---:|
| Hauteur de carte | 459 (461) | 459 | 0 % | 459 | 459 | 0 % |
| Rayon de carte (même fonction) | 47 | 47 | 0 % | 47 | 47 | 0 % |
| Ligne de base du titre | 106 | 106 | 0 % | 106 | 106 | 0 % |
| Ligne de base de la valeur | 273 | 273 | 0 % | 272 | 273 | +0,4 % |
| Hauteur d'encre des chiffres | 81 | 80 | −1,2 % | 79 | 80 | +1,3 % |
| Capitale du contexte | 43 | 44 | +2,3 % | 42 | 40 | −4,8 % |
| Zone du graphique : x₀ / x₁ / largeur | 738 / 1247 / 462 | 738 / 1247 / 462 | 0 % | 738 / 1247 / 462 | idem | 0 % |
| Marge droite de la carte | 48 | 48 | 0 % | 48 | 48 | 0 % |
| Pas des barres / 1re barre x₀ | 66 / 753 | 66 / 753 | 0 % | 66 / 753 | 66 / 753 | 0 % |
| Largeur de barre (à mi-hauteur) | 54 | 54 | 0 % | 54 | 54 | 0 % |
| Ligne de base des barres | 338 | 337 | −0,3 % | 338 | 337 | −0,3 % |
| Haut de la barre la plus haute | 207 | 207 | 0 % | 207 | 206 | −0,5 % |
| Disque du jour : diamètre / centre (x ; y) | 58 / (1024,5 ; 383,5) | 57 / (1026 ; 382) | −1,7 % | idem | idem | ≈ 0 % |
| Sceau : hauteur × largeur | 42 × 43 | 43 × 42 | ±2,4 % | 42 × 43 | 42 × 42 | −2,3 % |
| Capitale d'une lettre de jour | 34 | 34 | 0 % | | | |
| Couleur ligne d'objectif | #38A39C (teal 70 %) | #38A39C | 0 | | #9F8CB8 (violet 70 %) | |
| Couleurs : titre, valeur / contexte, lettres / lettre du jour / disque | #E2E2E2 / #C6C6C6 / #C6C6C6, #E2E2E2 / #333537 | identiques | 0 | | | |
| Titre de groupe (« Activité » ↔ « Daily activity » / « Cardio fitness ») : capitale / base → haut de carte / bas de carte précédente → base | 44-46 / 63 / 106 | 46 / 63 / 106 (16,6 sp) | 0 à +4 % | | | |

Géométrie du mini-graphique en dp : zone 154 dp, cases de 22 dp, barre 18 dp (écart 4 dp), hauteur max 43,7 dp, ligne de base à 44 dp du haut du canevas, barre mini 9 dp, ligne d'objectif 1 dp à 70 %, sceau = barre − 11 px, à 2 dp du haut de la barre.

**Limites connues**
- Le détail horaire du jour (vue J) ne couvre que le temps compté depuis l'installation des compteurs horaires : le total du jour peut être supérieur à la somme des barres (constaté : 1 h 33 au total, barres seulement sur la dernière heure).
- Titre de groupe : l'espacement avant « Temps d'écran » sous l'en-tête n'a pas de référence mesurable (l'en-tête est celui de l'Accueil) : 48 dp entre le bas de l'en-tête et la ligne de base.
- Pas de bulle au toucher sur une barre (comme demandé).

## 11. Corrections avant validation de la phase 3 (bugs de logique sur le détail Instagram)

**1. Cause exacte de la validation incohérente.** Le générateur de données factices fixait en dur une limite figée de **45 min** pour Instagram (`mapOf(APP to 45 * 60_000L)`) alors que la ligne d'objectif affichait la limite **actuelle** (2 h). Les barres et les sceaux utilisent la limite figée du jour (règle voulue) : seul le 24 (25 min) était sous 45 min ; « Hier » (46 min) était 1 min au-dessus. Ce n'était pas un bug de la logique mais des limites factices incohérentes avec les limites réelles. Corrigé : les jours factices sont désormais **clôturés par le même code que les vrais jours** (`StatsData.freezeBefore` avec `HomeLogic.dayValid`), avec les **limites et l'objectif actuels** (`FakeLimits` fourni par les réglages), donc toutes les limites figées sont égales à la limite actuelle. Les défis factices sont des défis libres (jours valides) ; ~1 jour sur 6 porte un défi de blocage (jour non validé, comme dans les vraies données) ; graine dispersée (les jours consécutifs donnaient des tirages corrélés : série de 29 jours irréaliste). Recapture : les 6 jours clos sous 2 h sont tous validés (« 6 jours sur 6 »).

**2. Audit de la logique de validation.** Un seul calcul pour tous les affichages : `ProgressModel.build` (`dayMet`, `counted`, `reachedAvg`) ; le détail, le hub (mini-graphique), les phrases et les secondes lignes appellent ce même modèle. Règles :

| Métrique / lieu | Règle exacte | Valeur de référence | Cas limites |
|---|---|---|---|
| Écran total, jour clos | validé ⇔ temps **<** limite figée (strict) | `FrozenDay.screenLimitMs` du jour ; limite actuelle seulement pour aujourd'hui (jour non clos) | pile à la limite : non validé ; limite − 1 min : validé ; + 1 min : non ; limite 0 (aucune) : jamais validé ; jour avant le 1er jour de données : ni barre ni validation ; jour sans enregistrement après : 0 min, validé ; **aujourd'hui : jamais** |
| Appli (chacune), jour clos | validé ⇔ temps de l'appli **<** limite figée de l'appli | `FrozenDay.appLimits[pkg]` ; limite actuelle si l'appli n'était pas dans le gel | idem ; limite d'écran sans effet ; à la limite l'appli est bloquée, donc non validé |
| Pompes, jour | validé ⇔ pompes **≥** objectif | `FrozenDay.pushGoal` (jour clos) ; objectif actuel pour aujourd'hui | pile à l'objectif : validé ; − 1 : non ; **aujourd'hui compris dès que c'est atteint** ; objectif 0 : jamais |
| Série, jour clos | `FrozenDay.validated`, figé à la clôture par `HomeLogic.dayValid` (aucun défi de blocage ni joker, aucune appli surveillée à sa limite avec les limites du jour) | valeur figée, jamais recalculée | un jour clos « non validé » le reste même si les limites actuelles le valideraient |
| Série, aujourd'hui | `HomeLogic.dayValid` avec les seuils actuels ; non validé si une appli est bloquée | seuils actuels | appli exactement à sa limite : non validé ; jours sans enregistrement après le 1er jour de stats : validés (comme le calcul de la série) |
| Agrégat de durée (ligne de liste S/M/3M/A, barre 3M et A) | **mis à jour (§12)** : moyenne par jour de **tous les jours avec données, aujourd'hui compris** (comme Health : energy_s 17 529 / 7 = 2 504) **<** limite ; sceau, barre foncée, grand chiffre et rangée utilisent cette même moyenne | limite figée du **dernier jour** de la période ; limite actuelle si la période est en cours | moyenne pile à la limite : non scellée ; période en cours scellée selon la même règle (comme « This month » de energy_a) ; aucun jour avec données : jamais scellée ; limite changée en cours de période : chaque jour garde la sienne pour ses barres, la période compare à la limite du dernier jour ; les jours pris individuellement gardent leurs règles (aujourd'hui jamais validé pour écran / appli) |
| Agrégat de pompes | moyenne des jours comptés (**aujourd'hui compris**) **≥** objectif | objectif figé du dernier jour | moyenne pile à l'objectif : scellée |
| Seconde ligne « Sous la limite N jours » / « Objectif atteint N jours » | N = nombre de jours où `dayMet` | idem jour | mêmes jours que les barres foncées de la période |
| Phrase « sous ta limite N jours sur M » | N = jours validés (`dayMet`), M = jours comptés (clos ; + aujourd'hui pour les pompes) | idem | « aucun jour » à 0 ; « Pour l'instant … » sans jour compté |
| Série, agrégats (3M, A, liste) | semaine / mois scellé si tous ses jours sont validés et la période est close | valeurs figées | — |

Décisions validées : (a) **« < » strict** pour les durées (à la limite l'appli est bloquée ; point de réglage unique `DaySource.met`) ; (b) **moyennes alignées sur Health** : grand chiffre, lignes de liste, barres et sceaux d'agrégat incluent le jour en cours et scellent la période en cours (voir §12) ; les jours pris individuellement gardent leurs règles.
Vérifié : barre foncée, sceau de barre, sceau de liste, mini-graphique du hub, phrase, seconde ligne et série passent tous par `dayMet` / `reachedAvg` ; les données factices passent par `freezeBefore` + `dayValid` comme les vraies (test `fake_days_are_frozen_with_the_current_limits_and_the_real_validation_rule`).

**Tests** (`ProgressValidationTest`, 13 tests, + 2 dans `ProgressModelTest` ; suite complète : 404 tests verts) : durée pile à la limite / − 1 min / + 1 min (écran total et appli) ; aujourd'hui jamais validé ; jour sans donnée ; changement de limite en cours de semaine (limite figée 2 h puis 1 h : 3 jours sur 4, ligne d'objectif = limite actuelle) ; limite de l'appli distincte de celle de l'écran ; pompes pile à l'objectif, − 1, aujourd'hui, objectif figé ; série figée vs aujourd'hui (bloqué, appli à sa limite, jour sans enregistrement) ; ligne de semaine pile à la limite, moyenne qui ignore aujourd'hui, période en cours scellée ; barres 3M / A même règle ; moyenne de pompes ; cohérence barres / rangées / phrase ; données factices clôturées comme les vraies ; 1 min d'usage = barre + axe en secondes ; format unique des durées.

**3. Vue J avec 1 min d'usage.** Cause réelle : pour Instagram, la minute avait été comptée avant les compteurs horaires ; aucune heure enregistrée, donc 24 valeurs nulles, ni barre ni axe. Désormais : valeur du jour > 0 sans aucune heure enregistrée → message « Pas de détail horaire pour ce jour » (capture réelle : `corrections/instagram_J_donnees_reelles.png`). Quand des heures existent, toute valeur > 0 a une barre minimale visible : plus petite barre de `health_energy_j` mesurée = **59 px (19,7 dp, 1,7 fois la largeur de barre de 35 px)**, retenue comme minimum (`ChartDims.MinBarDay`) ; l'axe d'un maximum de 3 min ou moins est en **secondes** (« 60s / 40s / 20s / 0 »), faute de quoi « 0min » se répéterait ; l'axe de 2 h précis reste en place (écart assumé, §9).

**4. Format des durées** : un seul format, `DurationText.plain` = les parties du grand chiffre : « 1h 58min », « 26min », « 3h », « 0min » ; utilisé par les phrases de coaching, « sur 3h », la ligne de contexte du hub et les listes. Seules les graduations d'axe gardent le format Health (« 5h », « 1h20 », « 40min », « 60s »), imposé par la règle d'axe.

**5. Icône d'appli** (`ui/components/AppIcon.kt`) : couche monochrome de l'icône adaptative (`AdaptiveIconDrawable.getMonochrome()`, Android 13+) rendue en bitmap et teintée (`SrcIn`) dans le ton clair de la métrique ; sans icône à thème (ou appli absente) : sablier de la tuile « Appli bloquée » (`Icons.Filled.HourglassTop`, cadre de 24 dp pour un glyphe de 20 dp de haut). Seul usage actuel : la jauge de la vue J (aucune autre icône d'appli dans Progrès). Mesure sur la capture : motif Instagram **60 × 60 px, centre (1171,5 ; 870,5)** ; flamme de `energy_j` : 47 × 60 px, centre (1172 ; 870) : même hauteur et même position. Le sablier de repli n'a pas pu être capturé (aucune appli surveillée sans icône à thème sur ce téléphone).

**6. Vert de graphique** (même teinte 144°, mêmes luminances de Health : contrastes clair/foncé 2,63, foncé/fond 4,16) ; l'interrupteur debug « Vert des graphiques » (Outils développeur) fait défiler les variantes ; captures `corrections/vert_variantes_detail_S.png`, `…_detail_J.png`, `…_hub.png` (actuel, A, B de gauche à droite) :

| Variante | clair | foncé | sceau | coche | piste | clair/foncé | foncé/fond | clair/fond |
|---|---|---|---|---|---|---:|---:|---:|
| Actuelle (saturation 0,85 / 1,0) | #13E46A | #008A3A | #61F79F | #013918 | #1C3426 | 2,63 | 4,15 | 10,91 |
| A (0,55 / 0,70) | #7ED9A4 | #188947 | #AAEAC5 | #0A381D | #1F3327 | 2,62 | 4,16 | 10,92 |
| B (0,38 / 0,50) | #9DD3B3 | #2D8753 | #BFE5CF | #123722 | #223329 | 2,64 | 4,16 | 10,97 |

Choix : variante A (fixée, interrupteur debug retiré, §12).

**Captures** (`docs/ref/progress/corrections/`, données factices, puis désactivées ; vraies stats : 1 seul jour, aucune donnée factice écrite) : `instagram_J.png`, `instagram_S.png`, `ecran_total_J.png`, `ecran_total_S.png`.

## 12. Retours sur les corrections : palettes, moyennes, Série

**1. Vert : variante A fixée** (`MetricColors.App` : clair #7ED9A4, foncé #188947, sceau #AAEAC5, coche #0A381D, piste #1F3327). L'interrupteur debug « Vert des graphiques » et `ProgressDebug.greenVariant` sont supprimés.

**2. « < » strict** : confirmé.

**3. Moyennes alignées sur Health.** Le grand chiffre « X par jour (moy.) », les lignes de liste S/M/3M/A, les barres 3M et A et leurs sceaux utilisent la moyenne de **tous les jours avec données, aujourd'hui compris** ; la période en cours est scellable (energy_s : 17 529 / 7 = 2 504 ; energy_a : « This month » scellé). Les jours pris individuellement gardent leurs règles (écran / appli : aujourd'hui jamais validé ; pompes : validé dès que l'objectif est atteint). Conséquences visibles : (a) la seconde ligne « Sous la limite N jours » et la phrase « N jours sur M » comptent toujours des jours individuels, donc sans aujourd'hui (M = jours clos) ; (b) aujourd'hui peut faire basculer un agrégat (ex. 4 jours clos à 1 h + aujourd'hui 8 h : moyenne 2 h 24 ≥ 2 h, période non scellée alors que 4 jours sont validés). Audit §11 mis à jour. Tests : `average_includes_today_and_current_week_is_sealed_like_health` (moyenne 1 h 48 avec aujourd'hui à 5 h : scellée, grand chiffre 1h 48min ; aujourd'hui à 8 h : 2 h 24, non scellée, « Sous la limite 4 jours »), `week_seals_only_closed_days_under_limit` (grand chiffre 2 h, total 8 h), `limit_changed_mid_week…` (total 7h 30min), `quarter_and_year_bars_follow_the_same_average_rule`.

**4. Série, orange.** Teinte 28,8° conservée, luminance relative du clair **0,569** (celle de Health), saturation 1,0 : le calcul donne **#FFB877**, pas #FFAD5C : #FFAD5C a une luminance de 0,519 (rapport clair/fond 9,6 au lieu de 10,95) ; je garde la luminance demandée, dis-moi si tu préfères la cible #FFAD5C. Autres tons recalculés aux mêmes luminances :

| Ton | avant | après |
|---|---|---|
| clair | #F5BC86 | #FFB877 |
| foncé | #BE5B00 | #BE5B00 (déjà saturé à 1,0) |
| sceau | #FBD5B2 | #FFD4AC |
| piste | #3A2C1F | #3A2C1F |
| ligne d'objectif (clair 70 %) | #B18964 | #B88659 |

Contrastes : clair/foncé 2,65 → 2,64, foncé/fond 4,14, clair/fond 10,98 → 10,94 (Health : 2,63 / 4,16 / 10,95). Captures avant / après : `docs/ref/progress/corrections2/orange_hub_avant_apres.png`, `orange_S_avant_apres.png`.

**5. Série, barres S et M : « Exercise days », sans sceau** (`drawDayCheck`, `MetricColors.DayCheck`). Mesure sur `health_onglet_2_cartes` (barres claires de 54 × 132 px) : coche **bleu marine #062E6E**, emprise **33 × 25 px** (0,61 de la largeur de barre), **trait 6 px** (0,11 de la largeur, mesure par distance 8 px), extrémités plates, jointure en pointe, centre à (−0,5 px ; 0) du centre de la barre, sommets (en largeur de barre depuis le centre) gauche (−0,31 ; −0,02), bas (−0,09 ; +0,22), droite (+0,28 ; −0,19) ; barre vide #263E3E (le « sombre » de la métrique chez nous). Les sommets de la ligne centrale sont (−14,5 ; −0,5), (−5 ; 9), (13 ; −9,5) px, mis à l'échelle 1,06 (première version 31 × 24 px, −6 %). Au-delà de 18 dp de large (détail S) la coche garde la taille d'une barre de 18 dp ; pas de coche sous 12 dp (M, 8 dp). Même rendu dans le hub. Les sceaux restent dans les listes.

| Coche (Exercise days) | Health | PushBlock (hub, Série) | Écart |
|---|---:|---:|---:|
| Emprise (px) | 33 × 25 | 33 × 25 attendu (31 × 24 avant l'échelle 1,06) | ≈ 0 % |
| Épaisseur (distance ×2) | 8 | 8 | 0 % |
| Centre / largeur ; / hauteur de barre | 0,48 ; 0,50 | 0,48 ; 0,50 | 0 |
| Couleur | #062E6E | #062E6E | 0 |
| Barre claire / barre vide | #43DCD0 / #263E3E | #FFB877 / #3A2C1F (ton de la métrique) | — |

**6. Série, vue J** (plus de « Validé sur 1 »). Grand chiffre = **série en cours ce jour-là** (jours validés consécutifs jusqu'à ce jour inclus, 0 si le jour est raté) : « 29 » + « jours » en petit + « de série » en gras petit. Phrase : « Jour validé : tu es resté sous tes limites. Record : 22 jours. » / « Jour non validé : une limite a été atteinte. Record : … » (aujourd'hui : « Tu es sous tes limites aujourd'hui : ta série continue. » / « … ta série est interrompue. »). Dessous, clone de « What impacted your score? » : sous-titre « Ce qui compte aujourd'hui » (« Ce qui a compté » pour un jour passé) puis une demi-carte par condition **réellement utilisée par `HomeLogic.dayValid`** : une par appli surveillée (limite figée du jour clos, actuelle pour aujourd'hui) et « Défis de blocage » (défis de blocage **et jokers** : `challenges > 0 || emergencies > 0` ; « Aucun défi de blocage », « 1 défi de blocage », « 2 jokers utilisés »). **L'écran total n'est pas une condition** (limite indicative, jamais bloquante : `dayValid` ne la lit pas) : il n'a pas de carte. États : coche verte si OK ; horloge ambre si > 80 % de la limite sans la dépasser ; croix rouge si raté (appli à sa limite = bloquée). Tap : détail de la métrique en vue J sur ce jour (appli → détail de l'appli ; défis → Pompes). Navigation : pile d'écrans détail (`ProgressRoute`) : un détail peut en ouvrir un autre, et le retour restitue l'état exact (Série, J, « Hier »). Pas de graphique en vue J pour la Série.

Mesures (`health_sleep_j` contre Série J d'hier ; px, 3 px = 1 dp) :

| Mesure | Health | PushBlock | Écart |
|---|---:|---:|---:|
| Demi-carte : largeur | 600 | 602 | +0,3 % |
| Demi-carte : écart entre les deux | 42 | 40 | −2 px |
| Demi-carte : hauteur (2 lignes) | 317 (105,7 dp) | 319 (106,3 dp) | +0,6 % |
| Icône : taille / centre x / centre y (rel. carte) | 60 / 83,5 / 158,5 | 60 / 83,5 / 159,5 | 0 / 0 / +0,6 % |
| Couleurs : OK / ambre / raté | #82DA8A / #FED68E / — | #82DA8A / #FED68E / #F28A82 | 0 |
| Texte : x de départ | 158 | 158 / 155 | −1,9 % |
| Titre : capitale | 43-45 | 44-46 | +2 % |
| Statut : capitale | 37 | 36-39 | ±5 % |
| Titre → statut (lignes de base, carte à 2 lignes) | 146 → 215 (pas 69) | 148 → 214 / 107 → 189 (pas 66 / 82 pour un titre sur 2 lignes) | −4 % |
| Sous-titre : x / capitale / ligne de base → haut de carte | 74 / 45 / 65 | 74 / 47 / 64 | 0 / +4,4 % / −1,5 % |
| Rayon des cartes (même fonction, carte gauche / droite) | 53 / 51,5 | 53 / 51,5 (19,3 dp ; 18 dp donnait 49,5 / 47,5, −7 %) | 0 % |

Tests (`StreakDayTest`, 5 tests ; suite complète : 409 tests verts) : série en cours un jour validé / raté / aujourd'hui ; grand chiffre, unités et phrase avec record ; conditions = limites figées d'un jour clos (60 min figés contre 4 h actuels), seuils actuels pour aujourd'hui, 80 % pile = OK, au-dessus = ambre, pile à la limite = raté ; défis et jokers ; titres du jour et d'un jour passé ; pas de conditions hors vue J.

**Captures** (`docs/ref/progress/corrections2/`, données factices puis désactivées) : `serie_S_M_J.png`, `serie_J.png` (aujourd'hui, jour raté, retour), `serie_J_aujourdhui.png`, `serie_J_jour_rate.png`, `cond_nav.png` (tap sur une condition), `orange_hub_avant_apres.png`, `orange_S_avant_apres.png`.

## 13. Retours suivants (code fait ; captures d'icônes en attente du téléphone)

**Règle** : jamais `am force-stop` ni kill de PushBlock (ajouté aux interdits en tête du plan).

**Orange de la Série : clair #FFAD5C** (luminance 0,519 au lieu de 0,569, écart accepté). Sceau recalculé avec la luminance de Health × 0,912 (rapport des luminances des clairs) : #FFC993 ; ligne d'objectif (clair à 70 % sur #131314) : #B87F46. Foncé #BE5B00, piste #3A2C1F, coche #4D2602 inchangés.

| | #FFB877 (précédent) | #FFAD5C (nouveau) | Health (teal) |
|---|---:|---:|---:|
| clair / foncé | 2,64 | 2,43 | 2,63 |
| clair / fond | 10,94 | 10,07 | 10,95 |
| foncé / fond | 4,14 | 4,14 | 4,16 |
| sceau / foncé | 3,26 | 2,99 | 3,25 |

**Coche des barres de la Série** : couleur = ton « coche » de la métrique (`MetricColors.onSeal`, #4D2602 pour l'orange), plus le bleu marine #062E6E ; taille, trait et bouts mesurés conservés (33 × 25 px, 6 px, extrémités plates). `MetricColors.DayCheck` supprimé.

**Carte « Défis de blocage »** : statut explicite selon la cause : « Aucun », « 1 défi de blocage », « 2 défis de blocage », « 1 joker utilisé », « 1 défi de blocage · 1 joker utilisé ». L'écran total n'est pas ajouté aux conditions de `HomeLogic.dayValid` (non demandé).

**Icône d'appli, essai** (`ui/components/AppIcon.kt`, ordre) : (1) icône à thème officielle (`AdaptiveIconDrawable.getMonochrome()`, Android 13+) ; (2) sinon silhouette du premier plan de l'`AdaptiveIconDrawable` (canal alpha seul, teinté dans le ton clair de la métrique) ; (3) sinon sablier. Repli sur le sablier si l'icône n'est pas adaptative, si le premier plan est vide, ou si le masque couvre plus de **70 %** de la zone de sécurité (disque de 66 dp de diamètre au centre de la couche de 108 dp, rendue à 2 px/dp, pixels d'alpha ≥ 50 %). Le motif (monochrome ou silhouette) est recadré sur ses pixels visibles (alpha ≥ 12 %) puis mis à l'échelle pour tenir dans 20 dp de haut au plus (la flamme d'energy_j : 16 × 20 dp). Branches nommées dans `IconBranch` (`MONOCHROME`, `SILHOUETTE`, `HOURGLASS_NOT_ADAPTIVE`, `HOURGLASS_TOO_BIG`, `HOURGLASS_EMPTY`, `HOURGLASS_MISSING`).
Écran d'essai debug « Icônes d'appli (essai) » (Outils développeur → `IconCheckScreen`) : une jauge de la vue J (même `ProgressGauge`, 78 dp) par appli lançable installée (`PackageManager.queryIntentActivities`, lecture seule ; aucune appli surveillée modifiée), avec la branche et le taux de couverture de la zone de sécurité ; le journal `IconCheck` (logcat) liste `package | nom | branche | couverture`.
**Essai fait (téléphone reconnecté, installation sans perte de l'accessibilité)** : 209 applis lançables, lecture seule. Tableau complet (nom, package, branche, couverture) : `docs/ref/progress/icones/tableau.md` ; captures de la jauge J de chaque appli : `docs/ref/progress/icones/planche_1.png` à `planche_5.png`.

| Branche | Applis |
|---|---:|
| icône à thème (monochrome) | 99 |
| silhouette du premier plan | 63 |
| sablier : masque > 70 % de la zone de sécurité | 28 |
| sablier : icône non adaptative | 18 |
| sablier : premier plan vide | 1 (Zombie Tsunami, 0 %) |

Constats : (a) l'icône à thème couvre près de la moitié des applis (Instagram, Chrome, WhatsApp, YouTube, Strava…) ; (b) les silhouettes à faible couverture (< 35 %) sont de vrais logos lisibles (Netflix, TikTok, Snapchat 53 %, Uber, ZARA) mais certaines très fines deviennent minuscules une fois mises à l'échelle (Amazon 7 %, BeReal. 9 %) ; (c) les silhouettes à forte couverture (55 à 67 % : Master Lock Vault, 2 Player Games, Undercover, Interval Timer, Plato, Translate, Authenticator Azure, Hungry Shark) sont des blobs presque pleins, peu lisibles : le seuil de repli à 70 % les laisse passer, un seuil autour de 55 % les enverrait au sablier ; (d) 28 applis passent au sablier à cause d'un aplat plein (73 à 100 % : Brawl Stars, Doctolib, Ma Banque, SNCF Connect, SEPHORA…), 18 parce que l'icône n'est pas adaptative (Armado, Auchan, CapCut, Intermarché, Izly, Orange Bank…).

## 14. Icônes d'appli : réglages après l'essai

- **Seuil de repli abaissé à 55 %** de couverture de la zone de sécurité (`AppIcons.MAX_SAFE_COVERAGE`). 8 applis passent de la silhouette au sablier : 2 Player Games (66 %), Authenticator Azure (57 %), Hungry Shark (56 %), Interval Timer (63 %), Master Lock Vault (67 %), Plato (62 %), Translate (60 %), Undercover (65 %). Nouveau décompte sur 209 applis : icône à thème 99, silhouette 55, sablier « masque > 55 % » 36, sablier « non adaptative » 18, sablier « premier plan vide » 1.
- **Logos fins** : le motif tient dans un cadre de **26 × 20 dp** (échelle = min(26 / largeur, 20 / hauteur)) au lieu de la hauteur seule. Amazon (7 %) passe de ≈ 13 dp de large à 26 dp : le sourire est lisible ; BeReal. (9 %) et Basic-Fit (10 %) lisibles aussi. Aucun logo ne reste illisible : pas de seuil bas de repli proposé (il n'aurait changé que Amazon, qui est devenu lisible). Avant / après : `docs/ref/progress/icones/amazon_avant_apres_cadre_26x20.png`, `bereal_basicfit_avant_apres.png`. Quelques icônes à thème fournies par les applis restent des carrés pleins (BERSHKA, DockWalls) : c'est leur couche monochrome officielle.
- **Écran d'essai** : `Screen.ICON_CHECK` est dans `DEV_SCREENS` (redirigé vers l'Accueil hors debug) et son bouton n'existe que dans les Outils développeur, eux-mêmes inaccessibles en release : debug uniquement.
- **Liste des applis, publication Play Store** : déjà conforme. Pas de `QUERY_ALL_PACKAGES` dans le manifeste ; une déclaration `<queries>` limitée à deux intentions : `MAIN` + `LAUNCHER` (applis lançables) et `MAIN` + `HOME` (lanceurs, pour la règle de premier plan). `PackageManager.queryIntentActivities(MAIN/LAUNCHER)` sert à l'écran des Réglages (choix des applis surveillées) et à l'écran d'essai ; `getApplicationIcon` / `getApplicationInfo(pkg)` ne s'appliquent qu'à des packages visibles par ces intentions. Un seul usage hors de ces règles : `SessionHistoryScreen` interroge des cibles de partage (`ACTION_SEND`), non déclarées dans `<queries>` (résultat filtré, non lié aux applis surveillées) ; rien n'est modifié.
- Planches recapturées : `docs/ref/progress/icones/planche_1.png` à `planche_5.png` (ancien seuil : `avant_seuil70/`) ; tableau mis à jour : `tableau.md`.
