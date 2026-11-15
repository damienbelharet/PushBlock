# Plan — Chantier Mouvement (étape 1 : inventaire)

Branche ui-5c. Pas de commit. **Aucun code d'application avant ta validation de ce plan.** Seul code écrit à ce stade : `app/src/test/.../mouvement/DoomscrollerBarOptionsTest.kt` (captures des 3 options, point 2). Mêmes interdits que les chantiers précédents (font_scale / wm density / wm size, réglages d'accessibilité par adb, appops, force-stop / kill, uiautomator dump, BACK / HOME, commit ; `mCurrentFocus` vérifié avant chaque tap ; accessibilité coupée → attendre 10 s puis `dumpsys accessibility`). Aucune mesure à l'œil : script `docs/ref/tools/measure_mouvement.py`.

## État

- [x] Lecture : STATE, DESIGN (« Mouvement — jetons »), PLAN_levelup, code de tous les écrans listés ci-dessous.
- [x] Inventaire (ce document) + captures Doomscroller (§1).
- [x] **Validation de Damien le 01/11/2026** — choix en §10. Phase 1 démarrée.
- Règle Gradle (ajoutée le 01/11/2026) : une seule session lance Gradle. Avant chaque exécution de tests : `pgrep -af gradle` ; si un autre test tourne, je m'arrête.

## 0. Trois constats qui changent ou précisent la demande

1. **Il n'y a pas d'écran de fin pour le défi de BLOCAGE.** `BlockActivity.onChallengeSuccess()` appelle `UsageTracker.completeChallenge` puis `finish()` : on retombe directement dans l'appli bloquée. Seul le défi libre a un écran de fin (`FreeChallengeResult`, `FreeChallengeFlow.kt:199`). Le point 5 s'applique donc tel quel au défi libre ; pour le blocage il faut **décider** (Q1).
2. **La « dernière valeur vue » existe déjà, mais seulement en mémoire** (`ShownXpMemory`, `ProcessShownXp / HomeXp / Rail` dans `Motion.kt`) : elle est perdue quand le processus meurt, et l'animation repart alors de 0. Le point 4 demande de la mémoriser pour de vrai → persistance DataStore (§3.3).
3. **Un autre `./gradlew testDebugUnitTest` tourne en parallèle** (PID 5564, lancé par une autre session Claude, journal dans un autre dossier de travail). Je n'y touche pas ; mes captures ont tourné pendant ce temps (PC de 7 Go : risque de mémoire). À toi de voir si cette session doit être arrêtée.

## 1. Doomscroller — barre d'XP (point 2) : à choisir

Captures ×1,3 (448 × 997 dp), la forme reste grise `#C4C7C5`. Chaque option montre la barre du badge de l'Accueil (4 dp, sous la forme), de l'en-tête du Parcours (10 dp) et de l'écran de fin (8 dp), à 15 / 40 / 85 %.

| Option | Barre | Fichier |
|---|---|---|
| A — blanc lumineux | `#FFFFFF` | `docs/ref/mouvement/doomscroller/option_A.png` |
| B — bleu XP | `#A8C7FA` | `option_B.png` |
| C — dégradé | `#C4C7C5 → #8FD8A0`, étalé sur **toute la piste** (la teinte dépend de la position : à 15 % presque gris, à 85 % presque vert) | `option_C.png` |

Comparaison des trois : `docs/ref/mouvement/doomscroller/comparaison.png` (la dernière ligne de C est coupée par la hauteur de l'écran ; voir `option_C.png`). Mon avis : **A** est le plus net sur la piste sombre sans ressembler à un état désactivé ; **B** se confond avec la barre du rang Civil (même `#A8C7FA`) ; **C** est joli mais ajoute un cas particulier de pinceau sur toutes les barres du rang 1-2. Le choix reste le tien. Option C : si tu préfères que le dégradé s'étale sur la partie remplie, dis-le (Q5).

## 2. Couleur du rang sur toutes les barres d'XP (point 1)

| Rang | Niveaux | Couleur de barre |
|---|---|---|
| Doomscroller | 1-2 | **blanc `#FFFFFF`** (option A choisie ; la forme reste grise `#C4C7C5`) |
| PNJ | 3-5 | `#8FD8A0` |
| Civil | 6-9 | `#A8C7FA` |
| Athlète | 10-19 | `#6FD8E8` |
| Machine | 20-29 | `#CDB4FF` |
| Master | 30-39 | `#FFB2BC` |
| Légende | 40-49 | `#F6C944` |
| Gigachad | 50+ | prisme `#A8C7FA → #CDB4FF → #FFB2BC → #F6C944` |

Mise en œuvre prévue : une seule fonction pure `RankBarStyle.of(rank)` → couleur ou pinceau (réutilise `rankColor` / `rankBrush`), et `XpBar` reçoit un `Brush`. `PbColors.XpAccent` n'est plus utilisé pour une barre d'XP (il reste pour les textes « +N XP », icônes, puces).

## 3. Inventaire des animations

### 3.1 Barres, anneaux, jauges d'XP (couleur du rang, départ = dernière valeur vue)

| # | Écran | Élément | Couleur actuelle → cible | Animation prévue | Jeton PbMotion |
|---|---|---|---|---|---|
| X1 | Accueil, rangée du haut | barre du badge de niveau (4 dp, `LevelBadge.kt`) | `XpAccent` → rang | remplissage depuis la dernière valeur vue (surface « Accueil ») ; montée de niveau pendant l'absence : barre jusqu'au bout puis 0 → valeur (une seule fois, sans « Niveau N → N+1 » : le grand écran LEVEL UP s'en charge) | `XpFill` (900 ms, `Decelerate`), `XpWrap` |
| X2 | Parcours, en-tête | barre 10 dp + « X / Y XP » (`ParcoursHeader`) | `XpAccent` → rang | barre + chiffres qui défilent depuis la dernière valeur vue (surface « Parcours ») | `XpFill`, `CountXp` |
| X3 | Parcours, carte de progression | barre 8 dp, « N % », « Encore N XP » | `XpAccent` → rang | idem X2 (même valeur partagée, même instant) | `XpFill`, `CountXp` |
| X4 | Parcours, rail | remplissage du rail jusqu'à `railPosition` + points « atteint » + extrémité niveau 50 | `XpAccent` → couleur de **chaque tronçon** (point 3) | remplissage du bas vers le haut jusqu'à la position exacte ; si la position a avancé : depuis l'ancienne ; couleur du tronçon = rang de sa ligne | `RailFill` (durée proportionnelle au nombre de lignes, plafonnée), `Decelerate` |
| X5 | Parcours, feuille de détail d'un niveau / de l'arène courante | barre 8 dp `barFraction`, lignes « X / Y XP », « +N XP » du jour | `XpAccent` → rang | barre : depuis 0 à chaque ouverture de la feuille (la feuille est une surface propre) ; chiffres : défilement depuis 0 | `XpFill`, `CountXp` |
| X6 | Fin de défi **libre** | barre 8 dp, « +N XP », « Niveau L · x / y XP » (`FreeChallengeResult`) | `XpAccent` → rang | **point 5** : de l'ancienne valeur (avant défi) à la nouvelle ; avec montée : tour par niveau, « Niveau 10 » → « Niveau 11 » avec rebond + bascule de couleur si changement de rang, accéléré > 3 niveaux | `XpFill`, `XpLevelTurn`, `Pop`, `Bounce`, `Color`, `CountXp` |
| X7 | Fin de défi **blocage** | — (n'existe pas) | — | selon Q1 | idem X6 |
| X8 | Badges, en-tête | « N / 23 », « +N XP gagnés avec les badges » | texte (inchangé) | chiffres : depuis la dernière valeur vue (XP) / depuis 0 (compteur de badges) | `CountXp`, `Count` |

Non concernés (textes sans barre) : snackbar « Badge · +N XP » (apparaît une seule fois), panneau développeur.

### 3.2 Barres, anneaux, jauges, chiffres hors XP (couleur de métrique conservée, départ = 0 à chaque apparition de l'écran)

| # | Écran | Élément | Couleur (inchangée) | Animation prévue | Jeton |
|---|---|---|---|---|---|
| G1 | Accueil, page 1 et 2 | anneau Pompes (jour / semaine, `RingGauge`) + chiffre central | teal `RingProgress` / bleu `RingProgressWeekly` | arc de 0 à la valeur ; chiffre 0 → N (`HealthDigit`, une valeur par image) | `GaugeFill` (800 ms), `CountUp` |
| G2 | Accueil | tuiles (`HomeTile`) : fond-remplissage, valeur, sceau | palette de la tuile (vert / jaune / orange / rouge, etc.) | fond de 0 à `fill` ; valeur numérique 0 → N quand elle est un nombre (« 12 min », « 3 / 4 ») ; sceau : pop existant (ressort) migré vers `Pop` | `GaugeFill`, `CountUp`, `Pop` |
| G3 | Accueil, « Temps restant » | barre par appli (8 dp), « N min / M min » ; barre Joker | vert / jaune / orange / rouge (`usageColor`), bleu Joker | barre de 0 à la valeur ; « N min » 0 → N. Le chrono du Joker (`m:ss`, 250 ms) **ne défile pas** : c'est une horloge qui avance | `GaugeFill`, `CountUp` |
| G4 | Accueil, « Objectifs » | `ObjectiveBars` (7 barres), `CountCircles` (1-2-3), sceau, sous-titre « N jours sur 7 » | bleu / rouge / gris | barres : montée depuis le bas avec léger décalage (30 ms) ; cercles : remplissage un par un ; sceau : `Pop` ; sous-titre : `CountUp` | `BarRise`, `Stagger`, `Pop`, `CountUp` |
| G5 | Accueil, rangée du haut | nombre de la série (flamme) | `StreakText` | 0 → N | `CountUp` |
| G6 | Progrès, hub | `MiniBars` (7 barres par carte) + valeur « 1h 33min » / « 70 pompes » / « 3 j » | couleurs de métrique | barres : montée depuis le bas, décalage ; valeur : 0 → N (durées : minutes entières interpolées, format `DurationText` à chaque image) | `BarRise`, `Stagger`, `CountUp` |
| G7 | Progrès, détail d'une métrique | `ProgressGauge` (arc 290°), grand nombre, `ProgressChart` (barres), lignes de liste | couleurs de métrique | arc 0 → valeur ; grand nombre 0 → N ; barres du graphique : montée. **Changement de période (J S M 3M A, ‹ ›)** : même montée à chaque changement (le graphique est nouveau) | `GaugeFill`, `CountUp`, `BarRise` |
| G8 | Progrès, détail d'objectif | `GoalCard` | idem G4 | idem G4 | idem G4 |
| G9 | Badges (liste) | médailles (pop existant `BadgesScreen:130`, ressort → `Pop`), barres de palier (6 dp, teal/orange de la famille), « N / seuil » | couleurs de famille | barres de palier 0 → valeur ; compteurs 0 → N | `GaugeFill`, `CountUp` |
| G10 | Défi (caméra) | anneau (`ChallengeRing`, 250 ms) + compteur géant 128 sp | teal → vert à la fin | anneau : l'existant (250 ms) passe sur un jeton ; **le compteur ne défile PAS** (un défilement de 128 sp à chaque pompe, ~1 par seconde, masquerait le chiffre au moment où l'utilisateur le regarde) : voir Q3 | `RingStep` (250 ms, `Out`) |
| G11 | Fin de défi libre | « +N min sur X », « N pompes · +N XP » | texte | N : 0 → N en même temps que la barre XP | `CountUp` |

Exclus volontairement (à confirmer, Q4) : boutons − / + des Réglages (changent à la main, parfois à 40 ms : un défilement les rendrait illisibles), chronos qui avancent seuls (repos entre séries, Joker, notification), compteurs de l'écran de test du détecteur et panneaux développeur.

### 3.3 Mémorisation de la dernière valeur vue (point 4)

- XP : `xp/XpShown.kt` (pur) + dépôt DataStore (même fichier « journey » que `level_seen`, clés `shown_<surface>`), une entrée par surface : **Accueil**, **Parcours**. Contenu : niveau + XP dans le niveau. Écriture **attendue puis publiée** (même garantie que `level_seen`), faite à la **fin** de l'animation (ou en sortie d'écran si l'utilisateur part avant) : fermer l'appli pendant l'animation ne la perd pas. La règle de départ : même niveau → de la valeur vue à la nouvelle ; niveau différent → barre jusqu'au bout puis de 0 (X1-X4) ; première installation / rien d'enregistré → pas d'animation (valeur posée) ; XP remise à zéro (valeur inférieure) → posée sans animation.
- Fin de défi (X6) : le départ est l'XP **avant le défi** (déjà dans `XpRepository.lastGain`, à confirmer : sinon j'ajoute `before` dans le gain), pas la mémoire des surfaces.
- Tout le reste (§3.2) : aucune mémoire, départ à 0 à chaque apparition de l'écran (à chaque entrée dans la composition de l'écran ; un simple changement de valeur pendant que l'écran est visible anime **de l'ancienne à la nouvelle**, jamais depuis 0).

## 4. Point 5 : séquence de fin de défi (fonction du temps)

Chronologie pure `mouvement/XpFillTimeline.kt` + cadre pur `XpFillFrame.kt` (même architecture que `LevelUpTimeline` / `LevelUpFrame` : `frameAt(t)`), l'écran ne garde aucun état d'animation.

- **Sans changement de niveau** : barre `from → to` (`XpFill` 900 ms, `Decelerate`), « +N XP » 0 → N et « x / y XP » `from → to` pendant la même durée (`CountXp`).
- **Avec changement de niveau, un niveau** : barre `from → 1` (durée proportionnelle à la part restante) ; « Niveau 10 » → « Niveau 11 » avec rebond (`Pop`, `Bounce` 380 ms) ; si le rang change, la couleur de la barre bascule (`Color` 300 ms) ; la barre repart de 0 jusqu'à `to`. « x / y » défile jusqu'à y, puis repart de 0 avec le nouveau y.
- **Plusieurs niveaux** : un tour par niveau (`XpLevelTurn`) ; au-delà de 3, tours accélérés (même règle que la montée de niveau : `Fast`). Le dernier tour garde sa durée normale.
- Le grand écran « LEVEL UP ! » reste affiché ensuite, au retour sur l'Accueil, **inchangé** (même hôte, mêmes règles).
- Appui sur l'écran de fin pendant l'animation : saute à l'état final (comme LEVEL UP). « Terminer » reste actif pendant l'animation.

## 5. Point 3 : rail du Parcours

Chaque ligne a un rang : `Level` / `Progress` / `Reward` = le rang de leur niveau ; `Arena(rank)` = ce rang ; `Finale` = Gigachad (prisme). Le tronçon d'une ligne se dessine dans la couleur de son rang ; le remplissage va du bas jusqu'à `railPosition` et s'arrête **à la position exacte** (milieu de la ligne du joueur + part de ligne). Niveaux 1-2 : option §1 ; 3-5 vert ; 6-9 bleu ; etc. Les points « atteint » prennent la couleur de leur ligne ; l'extrémité niveau 50 (anneau) devient prisme une fois atteinte. Le tronçon d'arène : à vérifier dans `ParcoursRows.build` quelle ligne ouvre quel rang (l'ordre exact est lu dans le code en phase 1, avec un test « la couleur de chaque ligne = le rang de son niveau »). Prisme sur un tronçon vertical : dégradé vertical sur les 4 couleurs.

## 6. Jetons PbMotion à ajouter (aucune valeur en dur ensuite)

Valeurs **proposées**, à valider (celles de la maquette de montée de niveau restent intactes) :

| Jeton | Valeur | Usage |
|---|---|---|
| `Decelerate` (courbe) | cubic-bezier(0,05 / 0,7 / 0,1 / 1) (= `EmphasizedDecelerate` actuel) | tous les remplissages |
| `XpFill` | 900 ms (= `XP_FILL_MILLIS`) | barres d'XP |
| `XpWrap` | 450 ms | fin de barre avant un tour (X1, X6) |
| `XpLevelTurn` / `XpLevelTurnFast` | 620 / 70 ms (valeurs des pas de LEVEL UP) | tours de niveau |
| `GaugeFill` | 800 ms | anneaux, jauges, barres de métrique |
| `CountXp` / `CountUp` | 900 / 700 ms | défilement des chiffres |
| `BarRise` | 500 ms, `Decelerate` | barres de graphiques et d'objectifs |
| `Stagger` | 30 ms par barre, plafonné à 300 ms | décalage entre barres |
| `RailFill` | 40 ms par ligne, entre 600 et 1 400 ms | rail |
| `RingStep` | 250 ms, `Out` | anneau du défi (existant) |
| `Dot` | 200 ms | points de pagination (existant) |
| `Spring` : `PopSpring` | amortissement 0,55, raideur basse (existant) | sceaux, médailles, repère du joueur (existants, migrés) |

Existant à migrer vers les jetons : `Motion.kt` (`XP_FILL_MILLIS`, `EmphasizedDecelerate`, ressort du repère + respiration 1,2 s, `ArenaMotion`, `ShakeMotion`), `HomeTile` (3 ressorts, 4 `animateColorAsState`), `HomeWidgets` (points 20/8 dp), `RingGauge` (`animateFloatAsState` : aujourd'hui **ne s'anime pas à la première composition** — l'anneau apparaît déjà rempli), `BadgesScreen:130`, `BlockScreens:250`, `MainShell` et `PermissionsScreen` (`AnimatedContent`, transitions par défaut). `LocalMotionEnabled` et `MotionSettings` sont conservés tels quels.

Pur et testable : `Count.value(from, to, t)` (entier interpolé), `CountFormat` (applique `FrNumber.format` — espaces insécables — **à chaque image** ; durées via `HomeLogic` / `DurationText`), `Fill.at(t, from, to, duration, easing)`. Tout est une fonction du temps ; à l'écran un seul `withFrameNanos` par écran animé fait avancer `t` (même mécanisme que LEVEL UP). « Supprimer les animations » : `t` = fin dès la première composition, valeur finale posée.

## 7. Accessibilité, tests, mesures

- **TalkBack** : la valeur annoncée est toujours la valeur **finale** (`contentDescription` / `progressBarRangeInfo` / `stateDescription` calculés depuis l'état cible, jamais depuis la valeur affichée) ; les chiffres qui défilent sont `clearAndSetSemantics` ou portent la description finale ; test de sémantique par écran (`LevelBadge` le fait déjà : à conserver).
- **Tests JVM** : par famille, valeurs aux instants (début / milieu / fin) à horloge figée ; `FrNumber` à chaque image (espace insécable présent) ; départ (§3.3) ; couleurs de rang (table §2, rail §5) ; état « Supprimer les animations » **identique au pixel** à l'état final normal (Roborazzi, comparaison pixel à pixel, aux 4 échelles).
- **Captures Roborazzi** à horloge figée (début, milieu, fin) à ×1,0 / 1,3 / 1,5 / 2,0 par écran animé, dans `docs/ref/mouvement/<phase>/`.
- **Tableau Spec / PushBlock / écart (±5 %)** par script `docs/ref/tools/measure_mouvement.py` (couleurs lues sur les pixels de la barre ; longueur de remplissage lue sur les pixels contre la fraction attendue ; boîtes lues dans le JSON écrit par les tests). Limite déjà rencontrée en montée de niveau et qui restera : durées et valeurs de départ viennent des jetons (écart nul par construction) ; seuls couleurs, longueurs, positions sont mesurés sur pixels.
- **Téléphone, ×1,3 uniquement** : installation, `screenrecord` par écran animé (`docs/ref/mouvement/videos/*.mp4`, ignorés par git), fichier supprimé du téléphone après `adb pull`. `adb devices` doit montrer le téléphone au début de chaque phase : sinon je te demande de le brancher.
- Base : 725 tests au vert avant ce chantier.

## 8. Phases (un arrêt avec captures, tableau et vidéos à chacune)

- **Phase 1 — Fondations + barres d'XP.** Jetons, compteurs purs, `RankBarStyle`, mémorisation persistée, `XpBar` à pinceau. X1 à X5 : Accueil, Parcours (en-tête, carte, rail à tronçons colorés, feuilles). Vidéos : Accueil après gain d'XP, Parcours.
- **Phase 2 — Fin de défi.** Chronologie / cadre purs, X6 (et X7 selon Q1), chiffres qui défilent, tour par niveau, accélération, saut au toucher. Vidéos : sans montée, avec montée de niveau, avec montée de rang, 3+ niveaux (via le panneau développeur, sans XP réelle).
- **Phase 3 — Accueil.** G1 à G5.
- **Phase 4 — Progrès.** G6 à G8.
- **Phase 5 — Badges, défi, reste.** G9, G10, migration des animations existantes vers les jetons, mise à jour de DESIGN.md / STATE.md, relecture : plus aucune durée ni courbe en dur (test qui échoue si `tween(` avec un nombre littéral ou `spring(` apparaît hors `PbMotion`).

## 11. Bilan de la phase 1 (01/11/2026) — en attente de validation

- **Correction du §0.3** : le « autre test Gradle en parallèle » était un faux positif (un shell d'une autre session, vieux de 9 h, resté en vie avec sa boucle de mesure mémoire ; aucun test ne tournait). `pgrep -af gradle` matche aussi son propre `bash -c` : le contrôle fiable est `pgrep -af "gradlew|GradleWorkerMain"` sans la commande en cours.
- **Fait** : jetons `PbMotion` du §6 (`Decelerate`, `XpFill`, `XpFillMin`, `XpWrap`, `XpLevelTurn(Fast)`, `GaugeFill`, `CountXp`, `CountUp`, `BarRise`, `Stagger(Max)`, `RailFill*`, `RingStep`, `Dot`) ; chronologie pure `mouvement/XpFill.kt` (`XpPos`, `XpFillTimeline.frameAt(t)`, `XpFillFrame`, `Count`) ; mémoire persistée `xp/XpShownRepository.kt` (DataStore « journey », une entrée par surface HOME / PARCOURS, écriture attendue puis publiée, verrou) ; `ui/components/RankBarStyle.kt` (couleurs de rang, blanc pour Doomscroller, prisme Gigachad étalé sur la piste, fondu de 300 ms) + `XpBar` à pinceau ; `ui/components/XpFillState.kt` (`rememberXpFill`, `rememberXpFillAt`, `rememberTimedProgress`) ; `ParcoursRows.levelOf / rankOf / railPositionAt`.
- **Écrans branchés** : X1 badge de l'Accueil ; X2 en-tête du Parcours (barre + « x / y XP » qui défile) ; X3 carte de progression (barre, « N % », « Encore N XP ») ; X4 rail (chaque tronçon dans la couleur de SON rang, remplissage jusqu'à la position exacte, avance avec la barre quand le niveau change, extrémité niveau 50 en prisme) ; X5 feuille de détail (barre de 0 à chaque ouverture, chiffres et lignes « +N XP » qui défilent depuis 0). Ancienne mémoire de processus (`ShownXpMemory`, `ProcessShown*`, `rememberShownFraction`) supprimée.
- **Règles de départ implémentées** : même niveau → de la valeur vue à la nouvelle ; niveau plus haut → barre jusqu'au bout, pause `XpWrap`, puis de 0 (niveaux intermédiaires sautés, LEVEL UP les raconte) ; rien d'enregistré ou valeur enregistrée au-dessus (XP remise à zéro) → posée sans animation ; « Supprimer les animations » → valeur finale dès la première composition, mémorisée.
- **Tests** : `XpFillTest` (15), `HomeLevelAnimationTest` (7, réécrit), `Phase1CaptureTest` (24 : captures à horloge figée ×1,0 / 1,3 / 1,5 / 2,0, fin d'animation = animations coupées **identique au pixel** aux 4 échelles, sémantique TalkBack = valeur finale à chaque instant). Mesures : `docs/ref/tools/measure_mouvement.py` → `docs/ref/mouvement/phase1/tableau_phase1.txt` : **389 mesures, 0 hors tolérance** (écart maximal 0,8 point). Captures dans `docs/ref/mouvement/phase1/`.
- **Limites à connaître** : (1) durées et valeurs de départ viennent des jetons (écart nul par construction) ; seuls les couleurs, les longueurs de remplissage et les couleurs du rail sont mesurés sur les pixels ; (2) les lignes du rail sous le fondu du haut de la liste ne sont pas mesurables (couleur assombrie) et sont ignorées ; (3) la couleur d'un fondu est comparée aussi aux images voisines (±1-2 images de 16 ms) car la première image sert à lancer l'animation (indiqué dans le tableau) ; (4) au retour sur l'Accueil avec un LEVEL UP à jouer, la barre s'anime derrière le voile : elle sera finie quand l'écran se ferme (non traité, à décider si gênant) ; (5) `LevelUpHostTest.showsAtTheNextEntryOnTheHomeScreen_andMarksTheLevelSeen` a échoué UNE fois sur trois exécutions complètes (niveau vu 7 au lieu de 8), jamais seul, jamais sur le run suivant ; non lié à ce chantier à ma connaissance, à surveiller.
- **Reste pour clore la phase 1** : téléphone (`adb devices` est vide : à brancher), installation, validation ×1,3 et vidéos `screenrecord` (Accueil après gain d'XP, Parcours même niveau, Parcours avec changement de niveau/rang), accessibilité vérifiée 10 s après l'installation.

## 12. Corrections après la validation de la phase 1 (01/11/2026)

1. **« LEVEL UP ! » et la barre de l'Accueil.** `rememberXpFill(..., hold)` : tant qu'une montée est à jouer ou affichée (niveau actuel au-dessus du dernier niveau vu, chargement du « vu » en cours, ou écran de montée réel affiché ; les scénarios du panneau développeur ne comptent pas), la barre reste FIGÉE à l'ancienne valeur et dans l'ancienne couleur, rien n'est animé ni mémorisé. À la fermeture (« Continuer » ou retour) elle repart de 0 dans le nouveau niveau, à la couleur du nouveau rang, jusqu'à la nouvelle valeur ; la mémoire « dernière valeur vue » est écrite après cette animation. Test `HomeLevelAnimationTest.underALevelUpScreenTheBarStaysFrozen…` et captures `home_levelup_fige_*` (t = 0 et 1 500 ms sous le voile : identiques) / `home_levelup_ferme_*` (t = 32, 400, 1 000 ms). Limite : un gain d'XP qui franchit un niveau PENDANT que l'Accueil est déjà ouvert (crédit de minuit) laisse la barre figée jusqu'à la prochaine entrée sur l'Accueil, puisque c'est alors que « LEVEL UP ! » se joue.
2. **`LevelUpHostTest` instable : cause et correction.** 3 exécutions isolées du test (avant correction) : 3 passages ; l'échec n'est apparu qu'en suite complète. Cause : le test attend l'apparition de l'écran (`lu_announce`) puis lit immédiatement le dernier niveau vu. Or « vu » est écrit dès l'état final atteint (Q4 de la montée de niveau) mais de façon asynchrone : sans animations, `onFinal` lance `scope.launch { NonCancellable { acknowledge } }` au premier cadre, l'écriture DataStore se fait sur un thread d'E/S et n'est PUBLIÉE qu'une fois écrite. Sous charge (suite complète, 2 workers, Robolectric) l'écriture finit après l'apparition de l'écran : la lecture voit encore 7 au lieu de 8. Ce n'est pas une course du code (l'ordre « écrit puis publié » est voulu et garantit la durabilité), c'est une lecture trop tôt dans le test : il attend maintenant la publication (`waitUntil { lastSeen() == 8 }`, 5 s). Résultats des 30 + 30 exécutions : voir §13.
3. **Règle d'édition** : refus de `sed -i`, `perl -i`, `python3 -c` dans `.claude/settings.json` noté ; aucun contournement ; analyses de mesure par `python3 -I docs/ref/tools/measure_mouvement.py` (lecture seule).
4. **Cohérence à chaque image.** La chronologie bascule TOUT à un seul instant (`switchMs`) : forme, nom du rang, niveau, « Niveau N », chiffres « x / y XP », titre de la carte (« Vers le niveau N+1 »), pourcentage, puce de récompense, repère du joueur ; au même instant la barre repart de 0, la couleur fond vers le nouveau rang (`PbMotion.Color`, 300 ms) et le rail se met en mouvement. Avant : tout décrit l'ancien niveau, barre pleine et pause comprises (« PNJ · Niveau 5 · 125 / 125 »). Appliqué à l'Accueil (badge) et au Parcours ; l'écran de fin (phase 2) reprendra la même chronologie. Tests : `XpFillTest.everyFrameDescribesOneAndTheSameLevel` (7 trajectoires, toutes les 16 ms) et `Phase1CaptureTest.coherenceParcours*` (texte du nom, « Niveau N », chiffres, numéro dans la forme et couleur de barre lue sur les pixels, à chaque image clé, ×1,0 / 1,3 / 1,5 / 2,0).
5. **Rail : dégradé aux frontières de rang.** Dégradé vertical de 40 dp (`ParcoursDims.RailBlend`), 20 dp dans chaque ligne voisine, centré sur la frontière, mélange sRGB (même espace que le pinceau) ; sur la partie remplie. **La piste est d'un gris unique (#262728) pour tous les rangs : il n'y a rien à dégrader sur la piste** ; si tu veux une piste teintée par rang, dis-le. Mesures (frontières 1-2 → 3-5 et 5 → 6, ×1,3 et ×2,0) : largeur 40,0 dp, centre à 0,1 dp de la frontière, couleurs pures à ±30 dp exactes. Captures `rail_frontiere_*`. Le mélange avait d'abord utilisé `lerp` de Compose (Oklab) : milieu différent du milieu du dégradé ; remplacé par un mélange sRGB.
6. **Puces de l'en-tête (« Niveau 10 » et « Badges 0 / 23 »).** Pas dû à la phase 1 : le code des puces n'a pas changé (`git diff` : aucune ligne). Mesuré (`puces_x*.txt`, 448 dp de large) : côte à côte à ×1,0 et ×1,3 (même `top`), l'une sous l'autre à ×1,5 et ×2,0 : c'est le `FlowRow` voulu depuis la phase badges (« à partir de ×1,5 elles passent à la ligne »). La capture `parcours_niveau_5_6_x1_3_t900.png` les montre côte à côte. Avant le chantier : `5_01_parcours_entete.png` (téléphone) les montre l'une sous l'autre parce que la puce s'appelait « Récompense · niveau 10 » (texte long) ; le libellé est devenu « Niveau 10 » depuis, ce qui permet le côte à côte à ×1,3. Si ton écran les montre empilées à ×1,3, la largeur disponible est plus faible que 448 dp (taille d'affichage) : dis-moi la largeur.

## 13. Résultats après corrections (01/11/2026)

- `LevelUpHostTest.showsAtTheNextEntryOnTheHomeScreen_andMarksTheLevelSeen` : **30 exécutions de suite avec `--rerun` : 30 réussies** ; classe `LevelUpHostTest` entière : **30 exécutions de suite avec `--rerun` : 30 réussies**. Avant correction, 3 exécutions isolées étaient réussies (l'échec n'apparaît que sous la charge de la suite complète : je n'ai donc pas pu le reproduire isolément, la cause est établie par lecture du code, §12.2).
- Suite complète : **783 tests, 0 échec** (765 avant ces corrections). Deux exécutions précédentes ont été tuées par le système (code 137 = mémoire : démon Gradle 1,3 Go + démon Kotlin 1,4 Go + navigateur sur 7 Go) ; ce n'étaient pas des échecs de test ; après `./gradlew --stop` (démons arrêtés) la suite passe. À savoir pour la suite : arrêter les démons avant la suite complète.
- Mesures (`tableau_phase1.txt`) : **377 mesures, 0 hors tolérance** (±5), dont les frontières de rang (largeur du dégradé 40,0 dp, centre à 0,1 dp de la frontière, couleurs pures exactes). Limites : lignes sous le fondu du haut de la liste ignorées ; lignes voisines d'une frontière mesurées à part ; régression de la largeur du dégradé limitée à ±25 dp autour de la frontière (hors points et ombres) ; couleur d'un fondu comparée aussi aux images voisines.
- Toujours en attente : téléphone (`adb devices` vide), installation, validation ×1,3, vidéos.

## 14. Validation sur le téléphone, ×1,3 (01/11/2026) — captures et vidéos dans `docs/ref/mouvement/telephone/`

- Installation, accessibilité après 12 s : `Bound services` = PushBlock DEV, `Crashed services` vide (aussi vérifié après toute la séance). Police du téléphone à 1,3 (lue, jamais modifiée).
- Parcours 1 → 5 puis 5 → 6 via le panneau développeur (+50 XP, « XP = niveau suivant − 5 », +50 XP). **Accueil** (`video_accueil_5_6_x1_3.mp4`, 13 s ; captures 09-12) : « LEVEL UP ! » avec le badge figé dessous (niveau 5, vert) pendant tout l'écran ; après « Continuer », badge « 6 » bleu, barre repartie de 0. **Parcours** (`video_parcours_5_6_x1_3.mp4`, 10 s ; captures 13-14) : « PNJ · Niveau 5 · 125 / 125 XP » barre verte pleine, puis tout bascule ensemble vers « Civil · Niveau 6 · 42 / 150 » en bleu (fondu), barre qui repart de 0 jusqu'à 45 / 150. **Frontière de rang** sur le rail (capture 15) : dégradé bleu → vert entre la récompense 5 et l'arène Civil.
- **Remise à 0** (« Réinitialiser l'XP », captures 17-21) : la mémoire « dernière valeur vue » repart aussi à (niveau 1, 0) : code ajouté (`XpShownRepository.reset`, appelé par `XpRepository.debugReset` avant la publication, test `resettingTheXp…`). Avant cette correction, la mémoire gardait (6, 45) et n'était remise à 0 qu'à la première visite (valeur au-dessus de l'actuelle → posée). Résultat sur téléphone : Accueil et Parcours montrent « Doomscroller · niveau 1 · 0 / 25 » dès les premières images (captures prises 300 et 250 ms après l'ouverture), rien d'animé, aucun « LEVEL UP ! ».
- Suite complète après `./gradlew --stop` : **790 tests, 0 échec**.

## 15. Carte de progression : variantes à choisir (non appliquées)

`docs/ref/mouvement/carte_rang/` (JVM, ×1,3) : `comparaison_x1_3.png` (5 rangs) et une capture par rang ; à gauche l'actuelle (fond #284777), à droite la variante teintée (fond = couleur du rang à 16 % sur le fond de l'appli, comme la puce de rareté ; titre et pourcentage = couleur du rang mélangée à 80 % de blanc, texte secondaire à 60 %). Contraste des textes mesuré sur les pixels (`docs/ref/tools/measure_carte_rang.py`, `contrastes.txt`) : **teintée ≥ 10,8:1 sur tous les rangs** (exigé 4,5), actuelle 5,25:1. Doomscroller : fond gris neutre (#C4C7C5 à 16 %). Gigachad : n'a PAS de carte de progression dans l'appli (le chemin s'arrête à la finale) ; cas hypothétique montré avec un dégradé du prisme à 16 %. `ProgressCard` est devenue `internal` (seule modification de code de production pour ces captures).

## 16. Carte teintée appliquée, prisme, et PROPOSITION de la phase 2 (01/11/2026) — **validée par Damien, phase 2 codée (§17) et validée**

### 16.1 Fait avant la phase 2
- **Carte de progression teintée par le rang appliquée** (`ui/components/RankCardStyle.kt`, `ProgressCard`) : fond = couleur du rang à 16 % sur le fond de l'appli (prisme : 4 arrêts à 16 % en dégradé horizontal), titre et pourcentage = rang + 80 % de blanc, texte secondaire = 60 % ; Doomscroller gris neutre. Au changement de rang, la carte fond avec la barre (même image d'XP, `PbMotion.Color` 300 ms ; avec le prisme bascule à la moitié) et change de niveau au même instant que forme, nom et chiffres. Tests `RankCardStyleTest` : contraste ≥ 4,5:1 du titre et du texte secondaire sur le pire arrêt du fond, **pour chaque rang et pour chaque fondu entre deux rangs consécutifs (11 pas)** ; mesuré aussi sur les pixels de la vraie carte (`measure_carte_rang.py`) : **≥ 10,8:1 sur les 5 rangs** (ancienne carte 5,25:1).
- **Prisme de Gigachad sur la longueur totale de la piste** : c'était DÉJÀ le cas pour toutes les barres d'XP (`XpBar` : dégradé 0 → largeur de la piste, la partie remplie n'en montre que la portion atteinte). Vérifié par `PrismBarTest` sur les pixels : à 30 % de remplissage la barre va du bleu `#A8C7FA` au violet `#CDB4FF` (jamais jusqu'à l'or `#F6C944`), couleur lue à 3, 15 et 27 % de la piste à ±12 de l'attendu ; capture `docs/ref/mouvement/prisme/prisme_piste_complete_30pct.png`. Si tu as vu un dégradé « comprimé » quelque part, dis-moi où (la seule autre barre en prisme est le rail de l'extrémité du niveau 50, dessiné sur la hauteur de son bloc).

### 16.2 Ce que l'écran de fin affichera (défi libre)
Titre « +5 min sur Instagram » ; ligne « 10 pompes · +20 XP » ; bloc XP = **forme du rang (40 dp, niveau dedans) + nom du rang + « Niveau 11 · 40 / 275 XP » + barre** (la forme est AJOUTÉE : l'écran actuel n'a pas de forme, or « rang si changement de rang » demande de la voir changer) ; mentions « XP réduite après 50 pompes » / « Plafond du jour atteint » ; bouton « Terminer ». Valeurs de départ : XP **avant** le défi, lue juste avant `completeFreeChallenge` (`rememberSaveable`). « +N XP » = **variation TOTALE de l'XP** du défi (pompes + objectif du jour + badges déclenchés par ce défi), pour que le nombre et la barre disent la même chose (`XpGain.xp` ne compte que les pompes) — voir Q8.

### 16.3 Chronologie proposée (t = 0 à l'affichage de l'écran, tout est une fonction de t)

| Instant (ms) | Quoi | Jeton |
|---|---|---|
| 0 | écran posé aux valeurs de DÉPART : « +0 min », « 0 pompes · +0 XP », barre et « 20 / 275 XP » à l'ancienne valeur, « Terminer » actif | — |
| 200 | « +5 min sur Instagram » défile 0 → 5 | `ResultLead` 200, `CountUp` 700 (fin 900) |
| 400 | départ simultané : pompes 0 → N (`CountUp` 700) ; barre, « +20 XP » et « 40 / 275 XP » (`XpFill` 900, `Decelerate`) ; fin 1 300 pour un gain simple | `ResultStart` 400, `XpFill`, `CountXp` |
| fin du défilement des XP + 100 | mentions « XP réduite… » / « Plafond du jour atteint » en fondu | `ResultNoteGap` 100, `Fade` 200 |

« +N XP » et « x / y XP » avancent avec la barre : gagné(t) = XP absolue(image de la barre) − XP absolue de départ, donc ils s'arrêtent pendant la pause d'un changement de niveau. Sans animations : tout à t = fin dès la première composition. Aucune vibration. Tout le reste de l'écran (Terminer, retour) fonctionne dès t = 0.

**Changement de niveau** (même règle de cohérence qu'en phase 1 : un seul niveau décrit à chaque image) : la barre finit l'ancien niveau (`max(XpFill × part restante, XpFillMin 300)`), pause barre pleine `XpWrap` 450, puis **à l'instant de bascule** : forme, nom du rang, « Niveau N » (rebond `Pop`, `Bounce` 380 ms), chiffres « x / y XP » passent au nouveau niveau, la couleur de barre (et de la forme) fond sur `Color` 300 ms, et la barre repart de 0 jusqu'à la nouvelle valeur (`max(XpFill × part, 300)`).
- **Plusieurs niveaux : BUDGET (remplace le seuil « accéléré au-delà de 3 », ajustement du 01/11/2026).** Pour n niveaux franchis la barre fait n tours avant le dernier : tour 0 = finir l'ancien niveau (`max(XpFill × part restante, XpFillMin)`) + pause `XpWrap` 450 ; tours 1 à n−1 = niveau intermédiaire plein `XpLevelTurn` 620 + pause `XpTurnPause` 150. **Chaque tour dure min(durée normale, `XpTurnsBudget` / n)**, avec `XpTurnsBudget` = **3 000 ms** ; le reste de la division est réparti (+1 ms sur les premiers tours) pour que la somme plafonnée vaille exactement le budget ; **le dernier tour (jusqu'à la nouvelle valeur) garde toujours sa durée normale**. La durée totale ne diminue donc jamais quand n augmente : elle croît puis se plafonne à `ResultStart` 400 + budget 3 000 + dernier tour. Aux tours raccourcis les couleurs de rang intermédiaires changent d'un coup (seule la dernière bascule fond sur 300 ms), comme sur l'écran « LEVEL UP ! » qui, lui, n'est pas touché. Code et test : `mouvement/XpTurns.kt`, `XpTurnsTest` (5 tests, dont « croissante puis plafonnée » pour 1 à 60 niveaux et toutes les durées de première / dernière course). La première version du budget perdait le reste de la division entière (3 696 ms à 7 niveaux au lieu de 3 700) : le test l'a trouvé, corrigé.

| Niveaux franchis | Tours normaux (ms) | Tour plafonné à | Barre seule | Depuis l'affichage (+400) |
|---|---|---|---|---|
| 1 | 750 | 3 000 | 1 050 | **1 450** |
| 2 | 750 + 770 | 1 500 | 1 820 | **2 220** |
| 3 | 750 + 770 × 2 | 1 000 | 2 590 | **2 990** |
| 4 | 750 + 770 × 3 | 750 | 3 300 | **3 700** |
| 6 | 750 + 770 × 5 | 500 | 3 300 | **3 700** |
| 10 | 750 + 770 × 9 | 300 | 3 300 | **3 700** |

(Cas de référence : première course 300 ms = ancien niveau presque plein, dernière course 300 ms = départ proche du début du niveau ; le plafond est `400 + 3 000 + dernière course`, soit 3 700 à 4 300 ms selon la dernière course.)
- **Fin de l'écran** « LEVEL UP ! » : inchangée, jouée au retour sur l'Accueil (hôte existant). La mémoire « dernière valeur vue » de l'Accueil n'est pas touchée (cet écran n'utilise pas `XpShownRepository`).

Durées depuis t = 0 : gain simple 20 XP au niveau 11 : 1 300 ms (+ mention : 1 600) ; 9 → 10 : bascule à 1 150, fin 1 450 ; autres nombres de niveaux : tableau ci-dessus (budget).

**Captures de l'état final, avant / après (Q9)** : `docs/ref/mouvement/fin_defi/avant_apres_{gain_simple,rang_9_10}_x{1_3,2_0}.png` (deux écrans de 448 × 997 dp côte à côte : à gauche l'écran actuel, à droite le prototype avec forme 40 dp, nom du rang, barre à la couleur du rang). Le prototype n'est qu'un test (`FinDefiCaptureTest`) : l'écran de l'appli n'est pas modifié ; seule la fonction de dessin a été extraite (`FreeChallengeResultContent`, sans changement visible) pour pouvoir capturer l'écran actuel.

**Interactions** : « Terminer » (et le geste retour) actifs à tout moment ; un appui ailleurs sur l'écran pendant l'animation saute à l'état final (t = fin, pas de fermeture). **TalkBack** : l'annonce est calculée sur les valeurs FINALES (« Défi libre réussi : +5 minutes sur Instagram, 10 pompes, +20 XP. Niveau 11, 40 sur 275 XP. » ; avec rang : « Nouveau rang : Athlète ») ; les textes qui défilent sont muets pour TalkBack (description finale posée sur le conteneur), `progressBarRangeInfo` = valeur finale.

### 16.4 Panneau développeur (sans toucher à l'XP réelle)
Section « Écran de fin du défi libre (debug) » : 5 boutons qui ouvrent cet écran par-dessus le panneau (même mécanisme que « LEVEL UP ! » : état global lu par un hôte à la racine, jamais d'écriture) — **Gain simple** (niveau 11, 20 → 40 sur 275, +5 min Instagram, 10 pompes), **Changement de niveau** (7, 140 → 8, 25), **Changement de rang** (9, 200 → 10, 20), **Plusieurs niveaux** (5, 100 → 9, 30 : 4 niveaux, accéléré), **Plafond du jour atteint** (gain 0, « 0 min (plafond atteint) », mention « Plafond du jour atteint »).

### 16.5 Tests et mesures prévus
Chronologie pure à horloge figée (instants des 5 cas, bascule unique, jamais de retour, « +N XP » monotone et exact à la fin, exact aux deux bouts) ; cohérence niveau / forme / couleur / chiffres à chaque image clé (texte du nom, « Niveau N », « x / y », numéro de la forme, couleur de barre lue sur les pixels), comme `Phase1CaptureTest.coherence*` ; « Supprimer les animations » identique au pixel à l'état final ; TalkBack = valeurs finales à chaque image ; saut au toucher ; captures Roborazzi ×1,0 / 1,3 / 1,5 / 2,0 (début, milieu, fin) et `measure_mouvement.py` étendu (longueur et couleur de barre, valeurs des textes aux images clés) ; téléphone ×1,3 via le panneau, vidéo `screenrecord`.

### 16.6 Questions
- **Q8.** « +N XP » = variation totale de l'XP du défi (pompes + objectif + badges) plutôt que `XpGain.xp` (pompes seules) ? (oui : le nombre et la barre concordent ; les mentions de réduction restent celles de `XpGain`)
- **Q9.** Ajouter la forme du rang (40 dp, niveau dedans) et le nom du rang dans le bloc XP de l'écran de fin ? (oui, sinon un changement de rang n'est visible que par la couleur de la barre)
- **Q10.** Nouveau jeton `XpTurnPause` 150 ms entre deux bascules (1 à 3 niveaux) ; `ResultLead` 200, `ResultStart` 400, `ResultNoteGap` 100 : OK ? (oui)
- **Q11.** Un appui « ailleurs » saute à l'état final sans fermer ; un second appui ne fait rien (seul « Terminer » / retour ferme) ? (oui)

## 17. Phase 2 — écran de fin du défi libre (01/11/2026) — codée, en attente de la validation sur le téléphone

**Décisions appliquées** : captures avant / après validées (forme 40 dp + nom + barre en couleur du rang) ; Q8 (« +N XP » = variation totale), Q10, Q11 oui ; budget des tours (3 000 ms) ; police.

- **Police de l'écran de fin** : tout est en Google Sans Flex, mêmes familles que le Parcours et l'Accueil, **tailles et mise en page inchangées** : titre `HealthListValue` 32 sp / 38, sous-titre `HealthBody` 16 sp / 23 (`PbText.Subtitle` avec la famille), mention et « Niveau N · x / y XP » `HealthBody` 15 sp / 20 (`PbText.Label`), nom du rang `HealthListValue` 20 sp, « Terminer » `HealthBody` avec son style de bouton principal (couleurs, forme, hauteur inchangées : `PbPillButton` reçoit un paramètre optionnel `fontFamily`, nul par défaut = aucun autre écran touché). Testé : `ResultScreenTest.everyTextOfTheScreenUsesGoogleSansFlexLikeTheRestOfTheApp` lit la famille réellement appliquée à chaque texte.
- **Chronologie** : `mouvement/ResultTimeline.kt` (pure, une fonction de t), tours sous budget `XpTurns`, jetons `ResultLead` 200 / `ResultStart` 400 / `ResultNoteGap` 100 / `XpTurnPause` 150 / `XpTurnsBudget` 3 000. À chaque bascule : forme, nom du rang, « Niveau N » (rebond 1 → 1,28 → 1, `Bounce` 380 ms), « x / y XP » et départ de la barre depuis 0 ensemble ; seule la dernière bascule fond la couleur (300 ms) ; « +N XP » = XP absolue de l'image de la barre − XP de départ (s'arrête pendant les pauses). Aucune vibration. La mémoire « dernière valeur vue » de l'Accueil n'est pas utilisée.
- **Écran** : `ui/screen/FreeChallengeResultScreen.kt` (horloge d'images unique ; appui hors « Terminer » = saut à l'état final sans fermer ; « Supprimer les animations » = état final dès la première composition). Flux réel (`FreeChallengeFlow`) : XP d'avant lue juste avant `completeFreeChallenge` (`rememberSaveable`), XP d'arrivée figée à la première composition de l'écran (un crédit asynchrone ultérieur ne relance pas l'animation). Le blocage n'a toujours pas d'écran de fin (Q1).
- **Panneau développeur** : section « Écran de fin du défi libre (debug) », 5 boutons (gain simple 11 : 20 → 40 / 275 ; niveau 7 : 140 → 8 : 25 ; rang 9 : 200 → 10 : 20 ; plusieurs niveaux 5 : 100 → 9 : 30 ; plafond atteint). Hôte `ResultPreviewHost` (debug uniquement) ; test : aucune écriture (XP, dernier niveau vu, mémoire d'XP vue).
- **Tests** : `ResultTimelineTest` (11 : instants, bascule unique, XP monotone et exact aux deux bouts, cohérence à chaque image, budget, format français à chaque image, mention), `ResultScreenTest` (12 : police, TalkBack = valeurs finales à 7 instants, saut au toucher, « Terminer » dès t = 0, départ aux valeurs de départ, « Supprimer les animations » identique AU PIXEL à la fin normale, cohérence nom / niveau / portée / numéro de forme / couleur de barre à chaque image clé à ×1,3 et ×2,0 et pour 4 niveaux, aucune écriture des scénarios), `XpTurnsTest` (5). Captures `docs/ref/mouvement/fin_defi/{gain_simple,niveau_7_8,rang_9_10,niveaux_5_9,plafond}_{debut,milieu,fin}_x{1_0,1_3,1_5,2_0}.png` (60). Tableau `tableau_phase2.txt` (`docs/ref/tools/measure_fin_defi.py`) : **528 mesures, 0 hors tolérance** (longueur et couleur de barre lues sur les pixels ; nombres et nom du rang lus dans l'interface contre la chronologie pure ; l'image voisine t ± 16 ms est retenue et signalée).
- **Piège trouvé** : `MainTestClock.advanceTimeBy(ms)` arrondit chaque avance à un nombre entier d'images de 16 ms : des avances répétées de 100 ms accumulent ≈ +130 ms après 11 pas (l'écran paraissait « en avance » sur la chronologie nominale). Les tests de cohérence utilisent maintenant `ignoreFrameDuration = true`. Les mesures de la phase 1 portaient la même erreur, absorbée par leurs fenêtres de tolérance (±150 ms autour des bascules).
- **À faire pour clore** : installation et validation ×1,3 sur le téléphone via le panneau développeur, vidéo `screenrecord` (le téléphone n'était plus branché à ce stade : `adb devices` vide).

### 17bis. Validation sur le téléphone, ×1,3 (01/11/2026) — `docs/ref/mouvement/telephone_phase2/`
- Installation ; accessibilité 12 s après : `Bound services` = PushBlock DEV, `Crashed services` vide (aussi après toute la séance). Police du téléphone lue à 1,3 (jamais modifiée). Chaque tap précédé d'un contrôle de `mCurrentFocus`.
- Les 5 cas du panneau développeur joués : **gain simple** (+5 min, 10 pompes, +20 XP, Niveau 11 · 40 / 275, captures 10_*), **changement de niveau** (7 → 8, +60 XP, Niveau 8 · 25 / 200, 20_*), **rang 9 → 10** (30_rang_fin, vidéo), **plusieurs niveaux 5 → 9** (40_niveaux_fin, vidéo), **plafond atteint** (« 0 min (plafond atteint) », « 10 pompes · +0 XP », mention « Plafond du jour atteint », barre immobile, 50_*). « Terminer » ferme chaque cas et ramène le panneau (11_, 60_).
- **Vidéos** (lues image par image sur planches de vignettes) : `video_rang_9_10_x1_3.mp4` — « +N min » 0 → 12, pompes 0 → 20, « +N XP » 0 → 25, barre pleine « Civil · Niveau 9 · 225 / 225 » pendant la pause, puis tout bascule ensemble : « Athlète · Niveau 10 · 19 / 250 XP », forme cyan, barre cyan qui repart de 0, « +44 XP » (45 final) ; `video_niveaux_5_9_x1_3.mp4` — « PNJ · Niveau 5 » barre verte pleine, puis Civil 6, 7, 8, 9 à la suite (chaque niveau : forme, nom, « Niveau N · x / y », portée et barre cohérents), « +N XP » qui monte jusqu'à 580, rebond visible à chaque bascule, durée totale ≈ 3 700 ms comme dans le tableau du budget.
- Limite : les captures d'écran ADB prennent ~0,5 à 1 s chacune ; les vignettes des vidéos (5 à 6 images par seconde) servent à juger la chronologie, pas à la mesurer (les mesures chiffrées restent celles du script sur les captures JVM). Aucune vibration ressentie ni attendue (aucun code d'haptique dans l'écran).

## 18. Audit des polices (01/11/2026) — CORRIGÉ depuis (étape 2 Typographie ; tableau ci-dessous = état AVANT correction, voir §19.1)

Comptes par fichier (lecture seule : `Text(` / références aux familles `Health*` / usages de `PbText.*` ou `MaterialTheme.typography`, dont la famille est `FontFamily.Default` = Roboto sur ce téléphone). `PushBlockTypography` et `PbText` définissent TOUS leurs styles avec `FontFamily.Default`. Indicatif (un `Text` peut recevoir sa famille autrement), mais la tendance est nette.

| Fichier / écran | `Text(` | familles `Health*` | styles par défaut | Constat |
|---|---|---|---|---|
| Parcours (`JourneyScreen`), Badges, Progrès (détail, hub), Détail d'objectif | 34 / 12 / 17 / 5 / 7 | 32 / 15 / 17 / 10 / 2 | 0 | Google Sans Flex |
| Tuiles, anneau, mini-graphiques, snackbar, arènes (composants) | — | oui | 0 | Google Sans Flex |
| **Accueil (`HomeScreen`)** : « Temps restant », « Objectifs », boutons Défi libre / Joker, phrase, noms d'applis | 8 | **0** | 4 | **Roboto** (les tuiles et l'anneau, eux, sont en Google Sans Flex) |
| **Cartes d'objectifs (`HomeModules`)**, `AlertCard`, `EditHomeScreen` | 4 / 4 / 9 | 0 / 0 / 0 | — | **Roboto** |
| **Flux du défi libre (`FreeChallengeFlow`) hors écran de fin** : feuille de choix, choix de l'appli, repos entre séries | 16 (avant l'écran de fin) | 0 | 8 | **Roboto** |
| **Écran de blocage et de défi (`BlockScreens`)** | 13 | 0 | 8 | **Roboto** |
| **Onboarding (`PermissionsScreen`)** | 9 | 0 | 9 | **Roboto** |
| **Réglages (`SettingsScreen`)** | 37 | 0 | 20 | **Roboto** |
| **Boutons partagés (`PbPillButton`, `PbWideButton`, `PbCard`…)** | 4 | 0 | 4 | **Roboto** (sauf « Terminer » de l'écran de fin) |
| `ComingSoonScreen`, `IconCheckScreen`, `MainShell` (libellés de la barre du bas) | 2 / 3 / 1 | 0 | — | **Roboto** |
| Écrans développeur (`UsageDebugPanel`, `DeveloperToolsScreen`, `DetectorTestScreen`, `SessionHistoryScreen`) | 41 / 9 / 34 / 19 | 0 | — | Roboto (outils de test : sans importance visuelle) |
| `LevelUpScreen` | 10 | via `flex()` propre | 0 | Google Sans Flex (axes du code de la maquette) |

## 10. Choix de Damien (01/11/2026)

- **Q1** : rien pour le blocage (retour direct sur l'appli bloquée) ; la barre s'animera à la prochaine ouverture de PushBlock. X7 supprimé.
- **Q2** : oui ; mémoire persistée dans le DataStore, écritures attendues avant publication (même garantie que `level_seen`).
- **Q3, Q4, Q6, Q7** : choix par défaut (compteur de pompes sans défilement ; exclusions du §3.2 ; jetons du §6 ; pas de haptique à chaque niveau de l'écran de fin).
- **Q5** : option A, blanc `#FFFFFF` pour la barre de Doomscroller ; la forme reste grise ; le tronçon 1-2 du rail du Parcours aussi en blanc.

## 9. Questions (mon choix par défaut entre parenthèses) — réponses en §10

- **Q1.** Défi de blocage : pas d'écran de fin aujourd'hui. (a) en créer un court avec la barre d'XP et le « +N XP » avant de rendre la main à l'appli bloquée, ou (b) ne rien changer : la barre animera la prochaine fois que tu ouvres PushBlock (départ = dernière valeur vue) et LEVEL UP jouera alors comme aujourd'hui. **(b)** : l'écran de blocage est un passage obligé et rapide, et ajouter une étape dans ce flux est une décision de produit.
- **Q2.** Mémoire de la « dernière valeur vue » : une par surface (Accueil, Parcours), donc chaque écran montre la progression la première fois que tu l'ouvres après un gain ? (oui) — sinon une seule valeur commune : le second écran ne s'animerait plus.
- **Q3.** Compteur de pompes du défi en direct : pas de défilement (la bague a déjà son 250 ms) ? (oui)
- **Q4.** Exclusions du §3.2 (boutons − / + des Réglages, chronos qui avancent, écrans développeur) ? (oui)
- **Q5.** Doomscroller : A, B ou C ? Et pour C : dégradé étalé sur la piste (comme sur la capture) ou sur la partie remplie ? (A ; piste)
- **Q6.** Valeurs des jetons du §6 (900 / 800 / 700 / 500 ms, décalage 30 ms) ? (oui)
- **Q7.** Un léger retour haptique à chaque « Niveau N → N+1 » de l'écran de fin (comme LEVEL UP) ? (non : l'écran de LEVEL UP vibre déjà juste après)

## 19. Phase 3 — Accueil (G1 à G5) : vérifications et PROPOSITION (09/11/2026) — **validée par Damien et codée ; phase 3 VALIDÉE sur téléphone le 10/11/2026 (§22)**

### 19.1 Vérifié dans le code (ce qui confirme, précise ou contredit tes décisions)

| Point | Constat | Effet sur la phase |
|---|---|---|
| Structure de l'Accueil | `Column` + `verticalScroll` (pas de lazy) : TOUT est composé d'emblée, y compris les cartes hors écran. | Un simple `LaunchedEffect` ferait partir les cartes hors écran tout de suite : il faut un suivi de visibilité (≥ 50 % de la carte dans la zone défilante) qui déclenche leur départ. |
| Cartes de la cascade | Rangée du haut (badge + flamme), module principal (carrousel), « Temps restant », 3 cartes « Objectifs ». La bannière d'alerte et la rangée de boutons n'ont rien à animer : elles ne comptent pas dans l'ordre. | Indices 0, 1, 2, 3, 4, 5 → retards 0 / 60 / 120 / 180 / 240 / 300 ms (le plafond de 360 ms ne joue qu'avec 8 cartes ou plus). Si « Temps restant » est absent (aucune appli), les indices se resserrent. |
| Carrousel | `HorizontalPager`, `beyondViewportPageCount` = 0 : la page 2 n'est composée qu'au premier balayage, mais le pager la **précompose** juste avant, hors écran ; une page qui sort est **détruite** (retour = nouvelle composition). | Départ d'une page = quand elle est visible à ≥ 50 % (pas à sa composition) ; registre « pages déjà jouées » tenu au niveau de `HomeModules` pour ne pas rejouer au retour. |
| `RingGauge` | Confirmé : `animateFloatAsState(ring.fraction)` sans valeur de départ → l'anneau apparaît déjà rempli ; le chiffre central est `ring.value.toString()` (ni `FrNumber`, ni animation). | Réécrit : arc et chiffre = fonction d'un même avancement. |
| Polices (§18) | **Corrigé** : `PushBlockTypography` et `PbText` sont en `PbFontBody` / `PbFontDisplay`, l'appli est sous un `Surface` (donc `LocalTextStyle` = Google Sans Flex) et `TypographieTest.noHardcodedDefaultFamily…` interdit Roboto. Le titre du §18 était périmé (mis à jour). | Aucun obstacle ; tous les textes animés gardent `tnum`. |
| Apparition | `MainActivity` remplace tout le `MainShell` quand on ouvre un sous-écran : le retour recompose bien l'Accueil ; l'onglet passe par `AnimatedContent` (glissement + fondu ≈ 300 ms) : l'Accueil est composé dès le début de la transition. L'Accueil n'écoute que `ON_RESUME` (permissions), jamais `ON_START`. | `LifecycleEventEffect(ON_START)` à ajouter ; il reçoit aussi le « rattrapage » du cycle de vie à la première composition : à dédoubler (sinon double départ), avec un test. Dialogues et feuilles (ON_PAUSE seul) ne rejouent rien. |
| « LEVEL UP ! » | `holdForLevelUp` existe déjà (barre d'XP figée). | Réutilisé : tant qu'il est vrai, l'horloge d'apparition ne part pas (tout à l'état de départ) ; elle part à la fermeture du voile avec la barre d'XP. |

**Points de tes décisions qui ne s'appliquent pas tels quels :**
1. **« Chiffre dérivé de la valeur de la barre »** : pour « Écran du jour », la barre montre le budget RESTANT (`1 − usé / limite`) alors que le chiffre est le temps USÉ ; au dépassement la barre est plafonnée mais pas le chiffre. Je ne dérive donc pas le chiffre de la fraction : un seul avancement `p(t)` (`GaugeFill`, `Decelerate`) commande les deux : barre = `p × fraction finale`, chiffre = `arrondi(p × valeur finale)`. Même durée, même courbe, même image : le résultat est celui que tu décris.
2. **Format des durées** : `HomeLogic.durationLabel` donne aujourd'hui « 1 h 12 » (sans « min », minutes sur 2 chiffres) et « 45 min ». Tu demandes « 1 h 58 min » : je change ce format (tuiles « Écran du jour » et « Écran moy./jour », tests de `HomeLogicTest`) ; les autres appelants seront listés avant de coder.
3. **`TileUiState.value` est un `String`** : rien à interpoler. J'ajoute un `TileValue` structuré (minutes / compteur / « n / total » / texte fixe) ; le texte final en est calculé par la même fonction pure, avec un test « texte final = texte actuel » pour toutes les tuiles.
4. **Largeur de texte qui change pendant le défilement** (risque, pas une contradiction) : la flamme est centrée d'après la largeur du nombre (« 0 » → « 12 » la ferait bouger) ; `TileText` règle sa taille par auto-size sur le texte (« 5 min » → « 1 h 58 min » ferait varier la taille à chaque image) ; l'anneau réduit son chiffre selon le nombre de chiffres. Règle : mise en page et taille calculées sur le texte FINAL, le texte animé est dessiné dedans, aligné à droite (compteur).
5. **Variations continues** (`UsageTracker` à ~1 s, Joker à 250 ms) : « de l'ancienne à la nouvelle » à chaque tick donnerait un saccadé arrêt-départ. Proposition : variation de barre < 2 % ou Joker en cours → suivi direct sans animation ; au-delà, animation `GaugeFill` de l'ancienne à la nouvelle, sans cascade (Q4).

### 19.2 Éléments, fichiers, chronologie

**Chronologie pure** (`t` = ms depuis le début de l'apparition ; tout est une fonction de `t`, tests à horloge figée) :
- `mouvement/HomeCascade.kt` : retard d'une carte `min(i × CardStagger, CardStaggerMax)` ; départ d'une carte = retard si elle est visible à l'apparition, sinon l'instant où elle devient visible à ≥ 50 % pour la première fois (sans retard), jamais rejoué ; départ d'une page du carrousel = idem, sans cascade ; état « figé » tant que l'apparition est retenue (LEVEL UP).
- `mouvement/GaugeFrames.kt` : `Fill.at(t, départ, durée, courbe)`, `Count.value(p, N)`, `DurationFrame` (minutes entières, « 1 h 58 min » à chaque image, seul le numérateur défile), `FrNumber` à chaque image, cadres purs : `RingFrame` (arc + chiffre), `TileFrame` (fond, valeur, sceau), `BarsFrame` (barre par appli), `GoalFrame` (7 barres, cercles, sceau, sous-titre), `FlameFrame` (nombre). Valeur 0 : posée ; dépassement : barre plafonnée à 100 %, chiffre jusqu'à la vraie valeur ; couleur d'usage finale dès `t = 0`.

**Jetons ajoutés à `PbMotion`** : `CardStagger` = 60 ms, `CardStaggerMax` = 360 ms, `RevealVisible` = 0,5 (part visible), `CircleStep` = 120 ms (cercles 1-2-3, Q3). Réutilisés : `GaugeFill` 800, `CountUp` 700, `BarRise` 500, `Stagger` 30 (max 300), `Pop` + `PopBadge` (sceaux), `Decelerate`, `Color`.

**Éléments et séquence dans chaque carte (Stagger 30 ms entre éléments, ordre de lecture)** :
| Carte (retard) | Éléments |
|---|---|
| Rangée du haut (0) | G5 nombre de la flamme `CountUp` 0 → N (badge/barre d'XP : phase 1, inchangés, même instant) |
| Module principal (60) | G1 anneau + chiffre (+0), puis 3 tuiles G2 (+30, +60, +90) : fond `GaugeFill`, valeur chiffrée au même avancement, sceau en `Pop` à la fin du remplissage |
| Temps restant (120) | G3 une ligne par appli (+30 chacune) : barre + « N min » (numérateur seul) ; barre Joker remplie à l'apparition puis suivie en direct, chrono `m:ss` sans défilement |
| Objectifs ×3 (180 / 240 / 300) | G4 : 7 barres `BarRise` montée depuis le bas (seuls « validé » / « raté » montent ; « aujourd'hui » contour, « à venir » gris : posés), cercles 1-2-3 remplis un par un (`CircleStep`), sceau `Pop` au départ de la carte, « N jours sur 7 » `CountUp` |

**Fichiers** : nouveaux `mouvement/HomeCascade.kt`, `mouvement/GaugeFrames.kt`, `ui/components/Appearance.kt` (horloge unique `withFrameMillis`, déclencheurs composition + `ON_START` dédoublonné, registre des pages jouées, retenue LEVEL UP, `LocalMotionEnabled` faux → `t` final), `ui/components/Reveal.kt` (suivi de visibilité ≥ 50 % par rapport à la zone défilante). Modifiés : `PbMotion.kt`, `RingGauge.kt`, `HomeTile.kt`, `HomeModules.kt` (pager, `GoalCard`, `ObjectiveBars`, `CountCircles`), `WeekObjectiveViews.kt`, `HomeScreen.kt` (`TimeLeftCard`, flamme, fournisseur d'apparition, `holdForLevelUp`), `PbComponents.kt` (`PbProgressBar` reçoit une fraction déjà animée), `home/HomeTiles.kt` (`TileValue`), `home/HomeLogic.kt` (format des durées). L'aperçu de l'écran d'édition et `HomePreviews` restent POSÉS (apparition par défaut = état final, pas d'animation).
L'horloge s'arrête quand plus rien n'est en cours et repart à chaque départ de carte ou de page ; le nombre animé est lu dans un petit composable enfant (l'Accueil entier ne se recompose pas à chaque image).

### 19.3 Tests, captures, mesures, vidéos
- **JVM purs** : retards 60 / plafond 360, indices avec cartes absentes ; règles de départ (visible, hors écran ≥ 50 %, jamais rejoué, page du carrousel, retour sur une page) ; déclencheurs (composition, `ON_START`, pas `ON_PAUSE`, rattrapage dédoublonné) ; retenue LEVEL UP ; cadres à `t` = début / milieu / fin pour chaque élément ; `FrNumber` à chaque image (espace insécable) ; durées « 1 h 58 min » monotones ; valeur 0 posée ; dépassement ; changement visible (de l'ancienne à la nouvelle, sans cascade, suivi direct < 2 %) ; couleur finale dès `t = 0` ; image finale = texte actuel de toutes les tuiles.
- **Sémantique TalkBack** : valeur FINALE à chaque instant (anneau, tuiles, lignes « Temps restant » et sous-titres d'objectifs passés en `clearAndSetSemantics`) ; test « Supprimer les animations » identique au pixel à l'état final, aux 4 échelles.
- **Captures Roborazzi ×1,0 / 1,3 / 1,5 / 2,0** (`docs/ref/mouvement/phase3/`) : par échelle, une classe de test, 4 éléments cadrés (module principal, « Temps restant », « Objectifs », rangée du haut) × 3 instants (début, milieu, fin) = 12 images par échelle, 48 en tout, jamais de plein cadre en boucle ; + 1 capture plein écran à l'état final par échelle (comparaison avec « Supprimer les animations »).
- **Mesures par script** (`docs/ref/tools/measure_mouvement.py`, mode `home`) : balayage de l'arc lu sur les pixels contre `p × fraction`, longueur du fond de tuile, longueur des barres, hauteur des barres d'objectifs, couleur dès `t = 0`, retards de cascade lus dans le JSON écrit par les tests ; tableau Référence / PushBlock / écart (±5 %).
- **Vidéos téléphone ×1,3** (`docs/ref/mouvement/telephone_phase3/*.mp4`, hors git, effacées du téléphone après `adb pull`) : ouverture de l'Accueil + changement d'onglet ; défilement vers « Objectifs » (carte hors écran qui part au seuil de 50 %, rien ne se rejoue au deuxième défilement) ; carrousel page 2 puis retour sans rejouer ; retour d'un sous-écran ; « LEVEL UP ! » (panneau développeur) puis cascade à la fermeture du voile ; retour au premier plan (`ON_START`) : écran éteint puis rallumé par toi (le bouton latéral n'est pas dans mes outils autorisés).

### 19.5 Réalisation (10/11/2026) — codée, en attente de validation de Damien
- Code : `mouvement/HomeCascade.kt` (retards, suiveur de révélation, retenue LEVEL UP, déclencheur `ON_START`, suivi direct), `ui/components/Appearance.kt` (horloge unique, `Reveal`, `rememberGauge`, `rememberSeal`, `revealCard`), `home/TileValue.kt`, jetons `CardStagger` / `CardStaggerMax` / `RevealVisible` / `CircleStep` / `FollowDirect`, `HomeLogic.durationLabel` = format unique « 1 h 58 min ». `RingGauge`, `HomeTile`, `HomeModules`, `ObjectiveBars`, `TimeLeftCard`, flamme réécrits ; aperçus et écran d'édition restent posés.
- Tuiles touchées, taille EFFECTIVE de la valeur après auto-size (sp, `docs/ref/mouvement/phase3/tuiles_avant.json` / `tuiles_apres.json`, captures `tuiles_avant|apres_x*.png`) : ×1,0 23,64 → 23,91 · ×1,3 18,19 → 18,39 · ×1,5 15,76 → 15,94 · ×2,0 11,69 → 11,95 (= taille maximale, +1,1 %, aucun rétrécissement même pour « 10 h 58 min »). Le « avant » était 1 pas d'auto-size sous le maximum ; le nouveau calcul (sur le texte final) pose la valeur à la taille maximale.
- Tests : `HomeCascadeTest` (règles pures), `HomeAppearanceUiTest` (dont la retenue LEVEL UP seulement au début, puis suivi des valeurs ; sémantique TalkBack = valeur finale), `Phase3PixelIdentityTest` (animations coupées = état final, identique au pixel, 4 échelles, 4 éléments), `Phase3CaptureTest` (48 captures + JSON). Suite complète : 930 tests, 0 échec (251 s ; pic du processus de test 2,2 Go ; mémoire disponible minimale 1 251 Mo).
- Mesures : `docs/ref/tools/measure_accueil.py` → `docs/ref/mouvement/phase3/mesures_phase3.txt` : 264 mesures, 0 hors tolérance (arc, fonds de tuile, barres, hauteurs, cercles, sceau ; textes exacts).
- Téléphone ×1,3 (`docs/ref/mouvement/telephone_phase3/`, vidéos hors git) : ouverture à froid, défilement vers « Objectifs » et carrousel page 2 vus ; à juger par Damien : sensation de la cascade dans le glissement d'onglet (Q5), retour au premier plan (`ON_START`, à faire par Damien), « LEVEL UP ! » (non rejoué).
- Limites : les changements de valeur écran visible utilisent un `Animatable` (déterministe mais pas une fonction pure du temps) ; la détection de visibilité par `onGloballyPositioned` n'est vérifiée que sur téléphone (pas en test JVM). Le plein cadre de l'Accueil n'est pas capturé en JVM. Les images de référence `docs/ref/typographie/*` de l'Accueil ont été régénérées par la suite (format des durées).

### 19.6 Règle modifiée le 10/11/2026 : cascade UNE fois par session, plus de rejeu sur `ON_START` (§21 : codé depuis, §21.6 ; ce qui est décrit en §19.5 sur `ON_START` est périmé)

### 19.4 Questions (mon choix par défaut entre parenthèses)
- **Q1.** Les cartes elles-mêmes restent posées (seuls barres, anneaux et chiffres partent de 0) : pas de fondu ni de glissement de carte ? (oui)
- **Q2.** Durées : « 1 h 58 min », « 1 h » à l'heure pile (règle actuelle), « 45 min » ; le format change aussi pour la tuile « Écran moy./jour » ? (oui)
- **Q3.** Cercles 1-2-3 : pas de 120 ms entre deux cercles (30 ms serait quasi simultané) ? (oui)
- **Q4.** Suivi direct, sans animation, des variations de barre < 2 % et du Joker en cours ? (oui)
- **Q5.** La cascade part dès la composition (le fondu de l'onglet couvre le début) plutôt qu'après la fin du glissement de l'onglet (≈ 300 ms) ? (dès la composition, à juger sur la vidéo)
- **Q6.** Sceau « Objectif atteint » d'une carte d'objectif : `Pop` au départ de la carte (il n'y a pas de remplissage à attendre) ? (oui)
- **Q7.** Les sceaux de tuile passent du ressort actuel à la courbe `Pop` (fonction pure du temps, `PopBadge` 480 ms), y compris quand l'objectif est atteint pendant que l'écran est ouvert ? (oui)

## 21. Phase 3, règle « une cascade par session » (10/11/2026) — PROPOSITION — **validée par Damien et codée (§21.6), VALIDÉE le 10/11/2026 (§22)**

### 21.1 Vérifié dans le code
- **Le processus survit** : `AndroidManifest.xml` déclare le service d'accessibilité ET un service de premier plan (`MonitorForegroundService`, `specialUse`). Fermer l'appli depuis les récentes détruit l'activité mais pas le processus ; les singletons de processus (`XpShownRepository`, `LevelSeenRepository`, `UsageTracker`…) gardent leurs valeurs et ne marquent PAS la fin d'une session. Non vérifié sur le téléphone (hors ligne à cet instant) : à confirmer par `pidof` après fermeture depuis les récentes.
- **Le ViewModel d'activité convient** : `MainActivity` a déjà `settingsVm` et `challengeVm` (`by viewModels()`), pas de `configChanges` (rotation / police : activité recréée, ViewModel conservé) ; il est vidé quand l'activité est détruite pour de bon. `HomeViewModel` est déjà à l'échelle de l'activité ; il n'y a pas de navigation Compose : l'Accueil est recomposé à chaque onglet / sous-écran.
- Cas limites : (1) Android 12+ : « retour » sur l'Accueil met la tâche en arrière-plan sans finir l'activité → pas de rejeu (voulu) ; (2) si le système détruit une activité en arrière-plan pour de la mémoire alors que le processus vit, le ViewModel est vidé → cascade rejouée à la réouverture ; (3) mort du processus : idem.

### 21.2 Conception
**`HomeSessionViewModel`** (activité principale, `by viewModels()` ; ni singleton ni `rememberSaveable`) porte :
1. l'`Appearance` de la session (horloge, suiveur des cartes et pages démarrées, verrou « parti » de la retenue LEVEL UP), plus recréée à chaque composition : rentrer dans l'Accueil (onglet aller-retour, sous-écran, retour du fond) retrouve les cartes déjà parties = posées. Si l'on part en pleine cascade, l'horloge reprend là où elle s'est arrêtée ;
2. les **dernières valeurs affichées** par élément (clé stable : anneau jour / semaine, tuile par `HomeTileId`, ligne « Temps restant » par paquet, objectif par `GoalKind` avec l'état de chaque jour, cercles, sceaux), mises à jour à chaque valeur posée.

Changements de code :
- **Retrait de `ON_START`** : `AppearanceTrigger`, `LifecycleEventEffect(ON_START)`, `appearanceId` et le test « premier ON_START = rattrapage » disparaissent. La retenue LEVEL UP reste valable pour la première apparition de la session (verrou dans le ViewModel).
- **`rememberGauge`** reçoit la valeur de départ de l'élément : 0 à la cascade de session ; ensuite la dernière valeur affichée. Inchangée = posée ; changée = CET élément seul glisse de l'ancienne à la nouvelle (`GaugeFill`, `Decelerate`, sans cascade ; suivi direct sous 2 % de barre conservé). Barres d'objectifs : seule la barre dont l'état a changé monte ; cercles : seul le cercle nouvellement rempli ; sceau : `Pop` seulement s'il vient d'être atteint.
- **Carrousel et cartes jamais vues** : une page ou une carte hors écran jamais affichée pendant la session (page 2 jamais balayée, « Objectifs » jamais défilée) part la première fois qu'elle s'affiche, une seule fois par session (registre dans le ViewModel), puis reste posée.

### 21.3 Flamme (G5)
- Jamais de défilement depuis 0. Nouvelle clé `streak_seen` dans le DataStore « journey », lue au démarrage dans le ViewModel, écrite par un dépôt `StreakSeenRepository` calqué sur `XpShownRepository` / `LevelSeenRepository` (écriture suspend, attendue, verrou, puis seulement publiée).
- Première apparition de la session : série > valeur vue (4 → 5) = animation 4 → 5 UNE fois (`CountUp`, un seul avancement), puis la nouvelle valeur est écrite (à la fin de l'animation, ou à la sortie si l'on part avant, comme l'XP). Valeur inchangée, série retombée ou rien d'enregistré = posée, et la valeur courante est mémorisée (retombée à 0 puis remontée à 1 : animera 0 → 1).
- Sous « LEVEL UP ! » : retenue comme le reste, jouée à la fermeture du voile. Fermer / rouvrir l'appli ne rejoue pas (valeur persistée) ; une série qui change pendant la session (minuit, appli ouverte) glisse de la dernière valeur affichée à la nouvelle, puis est mémorisée.

### 21.4 Tests
JVM purs : règles de départ (cascade de session / posée / glissement), registre des cartes et pages, verrou de retenue à la première apparition seulement, flamme (de → vers, posée si inchangée, retombée, rien d'enregistré). Compose (Robolectric, `ViewModelStore` fourni à la main) : onglet aller-retour sans rejeu ; sous-écran et retour sans rejeu ; valeur changée entre deux apparitions = glissement de cet élément seul ; nouvelle activité (nouveau `ViewModelStore`) = cascade rejouée ; flamme 4 → 5 joue une fois, puis nouvelle activité, onglet aller-retour et retour du fond ne la rejouent pas (DataStore de test vidé à la fin). Captures et mesures du §19.3 refaites ; vidéos téléphone : relance depuis les récentes (cascade), onglet aller-retour et retour du fond (rien), valeur changée.

### 21.6 Décisions de Damien et réalisation (10/11/2026) — codée, en attente de validation
- Validé : `HomeSessionViewModel`, retrait de `ON_START`, `StreakSeenRepository`, tests avec `ViewModelStore` à la main, Q8 à Q11 : oui. **Q12 : non** (quitter en pleine cascade : ce qui est parti est posé au retour, ce qui n'a jamais été visible joue à sa première apparition). **Retenue « LEVEL UP ! »** étendue : au début de TOUTE entrée où une montée est en attente (cascade ou glissements ; cas type : défi libre → pompes + montée → l'anneau glisse après « Continuer »), jamais sur une valeur qui change écran visible.
- Code : `ui/screen/HomeSessionViewModel.kt` (apparition de session, mémoire des dernières valeurs, flamme), `xp/StreakSeenRepository.kt`, `ui/components/Appearance.kt` (`ProvideAppearance`, `LocalHeld`, `GaugeMemory`, `rememberGauge(key, …)` à mémoire, `rememberSeal`), `AppearanceTrigger` supprimé, clés de mémoire sur anneau / tuiles / lignes « Temps restant » / barres, cercles, sceau et compteur des objectifs, flamme.
- Tests (`HomeSessionUiTest`, 15) : onglet aller-retour, sous-écran et retour du fond sans rejeu ; valeur changée = glissement de cet élément seul ; nouvelle activité (ViewModelStore neuf) = cascade rejouée ; cascade interrompue (posé / jamais vu joue) ; retenue sur la première entrée, sur une entrée suivante (glissements retenus puis joués), jamais sur une valeur qui change écran visible ; flamme 4 → 5 une fois puis ni nouvelle activité, ni onglet, ni retour du fond ; inchangée / retombée / rien d'enregistré posées et mémorisées ; flamme retenue sous « LEVEL UP ! » (rien d'écrit tant que rien n'est montré). Captures et mesures refaites (264, 0 hors tolérance ; la flamme part de 9 → 12 dans les captures).
- Limites : cascade interrompue = reprise à l'état final (Q12) ; si le système détruit l'activité en arrière-plan alors que le processus vit, la cascade rejoue à la réouverture ; `pidof` après fermeture depuis les récentes à vérifier par Damien ; le comportement réel de `onGloballyPositioned` reste à voir sur téléphone ; build non installé depuis cette étape.

### 21.7 Revue du 10/11/2026 (corrections)
- **Glissements** : plus d'`Animatable` ; `mouvement/Glide.kt` (`FloatGlide`, `Fill.at(t, départ, arrivée, début, durée, courbe)`) + `GaugeGlide` : fonctions pures du temps, seul l'instant des images est un état (`GlideTest`, 6 tests à horloge figée). Restent des `animateColorAsState` pré-existants sur `HomeTile` (migration en phase 5).
- **Visibilité ≥ 50 %** : `HomeVisibilityUiTest` (vrais défilements) : carte à 40 % pas partie, à 60 % part sans retard de cascade, pas de rejeu au second défilement ; carrousel page 2 → 1 → 2 sans rejeu. Le test a révélé un VRAI défaut : `boundsInWindow()` est rogné par la zone défilante, donc une carte à moitié visible comptait pour entière ; `revealCard` mesure désormais position + taille (cadre complet).
- **Texte invisible superposé retiré** (anneau, flamme) : la largeur du texte final est mesurée (`TextMeasurer`), un seul texte à l'écran ; c'était lui que le détecteur de chevauchement de Typographie relevait (« chevauche:«0» » dans `inventaire_apres.tsv`).
- **Références `docs/ref/typographie/*`** : la suite les réécrivait (`roborazzi.test.record = true`, jamais de comparaison). Les 4 tests typographie (`TypographieCaptureTest`, `TypographiePlanchesTest`, `TabLabelCapMeasureTest`, `TypographieTest`) écrivent maintenant dans `app/build/typographie` ; `TypographieCaptureTest` échoue si l'inventaire contient une ligne « chevauche » absente de `docs/ref/typographie/inventaire_apres.tsv`. Références régénérées le 10/11/2026 sur demande de Damien (19 fichiers : `apres/` accueil, personnalisation_accueil, reglages_info, reglages_x2_0, barre_du_bas_progres_x2_0, planches, `inventaire_apres.tsv` : plus aucune ligne « chevauche »). D'AUTRES tests écrivent encore dans `docs/ref` (mouvement, parcours, levelup : `LevelBadgeTest`, `ParcoursScreenTest`, `CarteRangCaptureTest`, `DoomscrollerBarOptionsTest`, `RankCardStyleTest`, `Phase1/2/3CaptureTest`, `Phase3TuilesTailleTest`, `LevelUpCaptureTest`).
- **Les 14 lignes « chevauche » disparues (tuiles ×1,5 / ×2,0)** : artefact de la méthode de capture, pas un correctif visuel. La capture change l'échelle de police dans UNE composition ; l'ancien texte en auto-size gardait une taille périmée plus grande et son cadre empiétait sur l'étiquette. Une composition fraîche à ×2,0 sur le code du `HEAD` donne la même encre que le nouveau code (valeur 54 px, étiquette identique) et aucun chevauchement. Les captures commitées d'avant (×1,3 / ×1,5 / ×2,0 de l'Accueil) montraient donc un texte de tuile trop grand. Étiquette de tuile : même traitement que la valeur (taille fixe réglée sur son texte, plus d'auto-size) ; taille effective inchangée (7,63 sp à ×2,0, 10,17 / 11,74 / 15,26 sp à ×1,5 / ×1,3 / ×1,0) ; « 2 restants » / « Jokers » : encre séparée (valeur 1536-1583, étiquette 1626-1649 à ×2,0), cadres désormais séparés aussi (`etiquettes_avant_apres_x2_0.png`, `tuiles_etiquettes_*.json`).

### 21.5 Questions (mon choix par défaut entre parenthèses)
- **Q8.** Carte ou page jamais affichée pendant la session : elle joue à sa première apparition (puis posée) ? (oui)
- **Q9.** Valeur changée depuis le dernier affichage : garder le suivi direct sous 2 % de barre ? (oui)
- **Q10.** Flamme : mémoriser aussi la valeur quand elle est posée ? (oui)
- **Q11.** Écriture de `streak_seen` à la fin de l'animation (et à la sortie si l'on part avant) ? (oui, comme l'XP)
- **Q12.** Cascade interrompue (onglet quitté à mi-course) : elle reprend à son avancement au retour ? (oui ; **réponse de Damien : non**, voir §21.6)

## 22. Bilan de la phase 3 — VALIDÉE par Damien sur téléphone (10/11/2026)
- **Validé à l'œil** : processus vivant après fermeture depuis les récentes (`pidof`) ; aucun rejeu (onglets, retour du fond, volet) ; visibilité ≥ 50 % et carrousel ; glissement d'un seul élément après un défi ; retenue « LEVEL UP ! » ; **Q5** : la cascade ne se perd pas dans la transition d'onglet (pas besoin de la décaler).
- **Livré** : cascade de session (`HomeSessionViewModel`, `Appearance.kt`), glissements en fonctions pures (`mouvement/Glide.kt`), flamme persistée (`StreakSeenRepository`, `streak_seen`), `TileValue`, durées « 1 h 58 min » par `HomeLogic.durationLabel`, texte de tuile (valeur et étiquette) à taille fixe réglée sur le texte final, jetons `CardStagger` / `CardStaggerMax` / `RevealVisible` / `CircleStep` / `FollowDirect`. Suite : 949 tests, 0 échec. Mesures : 264, 0 hors tolérance.
- **Les vidéos de `docs/ref/mouvement/telephone_phase3/` datent d'avant la règle « une cascade par session »** : elles montrent un rejeu à chaque apparition ; ne pas s'y fier pour le comportement validé.
- **À retenir pour la suite** : (1) valeur des tuiles de l'Accueil à ≈ 23,9 dp à toute échelle de police (taille fixe en dp, 11,95 sp à ×2,0 / 18,39 sp à ×1,3 / 23,91 sp à ×1,0) : sujet du chantier « grandes polices » ; (2) **phase 5** : les 4 `animateColorAsState` de `HomeTile` (fond, clair, forme, icône) sont à migrer vers `PbMotion` (les 3 ressorts d'origine ont déjà été remplacés par des fonctions pures) ; (3) les captures du chantier sont maintenant écrites dans `app/build/docs-ref/…` (jamais dans `docs/ref`) : à un arrêt de phase, on copie dans `docs/ref` celles à montrer ; les scripts `docs/ref/tools/measure_*.py` lisent par défaut ce dossier de build.
- **Prochaine étape** : phase 4 (Progrès, G6 à G8) : détail proposé et validé en §23.

## 23. Phase 4 — Progrès (G6 à G8) : décisions de Damien (11/11/2026) et réalisation de la 4a
**Découpage** : 4a = durées + hub (G6) ; 4b = détail + objectif (G7, G8). Un arrêt à chacune.
**Décisions** : Q1 un seul ViewModel de session (`HomeSessionViewModel`, `progressAppearance`, clés « progres/… ») ; « LEVEL UP ! » PEUT recouvrir le hub (`onHome` vaut pour tout `MainShell`, quel que soit l'onglet) : retenue conservée (`rememberLevelUpHold`, partagée avec l'Accueil). Q2 durées « 1 h 58 min » (espaces insécables) via `HomeLogic.durationLabel` partout ; axe « 5 h » et objectif « 2 h 30 » (espace fine insécable U+202F). Q3 détail : de 0 à chaque ouverture, retour sur un détail déjà ouvert = posé, donnée qui change = glisse. Q4 changement de période : graphique de 0, arc et grand nombre glissent. Q5 pas = min(Stagger, plafond / (n − 1)) (`BarStagger`). Q6 OK (7e barre à 180 ms, 680 ms par carte). Q7 Série et Pompes défilent de 0.
**4a réalisée** : `HomeLogic.durationLabel` (NBSP) ; `DurationText` (parts / plain / axe / objectif) ; `mouvement/ProgressFrames.kt` (`BarStagger`, `BarsFrame`) ; `progress/HubValue.kt` ; `ui/components/StableText.kt` (mise en page sur le texte final, sémantique = texte final) ; `MiniBars` animé (montée décalée, sceau/coche en `Pop` à la fin de la barre, glissement d'une barre qui change) ; `ProgressHubScreen` (`ProgressHubBody`, cascade de session, retenue) ; `rememberGauge(followDirect)`, `rememberSeal(afterMs)`.
**Appelants (lecture seule, avant de coder)** — `DurationText` : `ProgressModel` (source écran, phrases), `ProgressSources` (source appli, phrases, conditions), `WeekObjective.short`, `ProgressHubScreen` (phrase du bas). `durationLabel` : `TileValue.Duration` (tuiles de l'Accueil), `SettingsScreen` (limite d'écran), `AppSettings` (changements en attente), `DurationText.plain`.
**Points non tenus ou à signaler** : voir le rapport de la 4a (tnum élargit les chiffres du hub ; étiquette « N min » du temps restant de l'Accueil garde une espace ordinaire ; U+202F à vérifier sur téléphone ; cartes du hub au-delà de 7 : plafond de retard de carte inchangé à 360 ms).

## 24. Phase 4b — détail (G7) et objectif (G8) : réalisation (11/11/2026) — VALIDÉE par Damien et commitée le 11/11/2026
**Contenu corrigé d'abord** : `DurationText.overLimit` (hub et détail, « Limite atteinte » si l'excès est < 1 min, strict) ; `NiceAxis` (axe = 3 pas ronds : durées 5 s … 12 h dont 1 h 30 ; nombres 1-5, 10/20/25/30/40/50 × 10^k) ; heures J 0/6/12/18 ; singulier « pompe » pour 0 et 1 (hub, listes, « pompe par jour », phrases).
**G7** : `DetailMotion(open, chart, epoch)` + `rememberDetailAppearance` (horloge à une carte, `ui/components/DetailMotion.kt`). Ouverture : arc + grand nombre de 0 (un seul avancement, `rememberGauge` sans clé donc sans mémoire) ; graphique de 0, décalage `BarStagger`, sceaux en `Pop` ; ligne d'objectif, axe Y, libellés X et liste posés. Changement de période (J S M 3M A, ‹ ›, présent) : `epoch++` → graphique rejoué de 0 (nouvel exemplaire, aucune file), arc et nombre glissent. Donnée qui change : barres et nombre glissent. Retour sur un détail déjà ouvert : `ProgressRoute.played` → posé. Grand nombre en `tnum` + `StableText` (TalkBack = texte final) ; `DetailModel.bigNumber/bigFormat`.
**G8** : `GoalCard(reveal = rememberDetailAppearance(...))`, sans mémoire, de 0 à CHAQUE ouverture (retour d'un détail de jour compris).
**Mesures** : `docs/ref/tools/measure_detail_mouvement.py` (barres sur pixels J ×4 échelles, S et M ×1,3) : 360 mesures, 0 hors ±5 %. Limites : arc et sceaux non mesurés sur pixels ; barres de valeur nulle absentes (6/7, 10/11) ; téléphone non encore vu.
**Correction du 11/11/2026 (G8)** : seule une OUVERTURE du détail d'objectif repart de 0 ; le retour d'un détail de jour le retrouve posé (`goalSettled` dans `MainActivity`, `GoalDetailScreen(settled)`), comme pour le détail d'une métrique. Mesures : arc sur pixels (125°, 290°) ajouté à `measure_detail_mouvement.py` (J ×4 échelles ; la donnée de capture dépasse la limite, l'arc final est donc plein) ; captures 3M et A ×1,3 (axes 0 / 1 h 30 / 3 h / 4 h 30). Téléphone vu : ouverture, J→S→M→J, ‹ ×3 rapides, retour de l'objectif posé.

### Liste de la phase 5 (ajout du 11/11/2026)
- Libellé de `WeekObjective` (« a dépassé » dès 1 ms) : le faire passer par la même fonction que le hub et le détail (`DurationText.overLimit` : « Limite atteinte » sous 1 min de dépassement).
- « 0 pompes » de l'Accueil, du Défi et des Badges : une seule fonction de pluriel (`pompes(n)`).
- Mesure d'arc (4b) : jour sous la limite (arc 60 %), aux 4 échelles, écart −0,4 pt (ajouté le 11/11/2026).

## 25. Phase 5 — badges, défi, migration vers `PbMotion`, tests-gardes : PROPOSITION (11/11/2026) — **décisions validées le 11/11/2026 (§25.7) ; 5a VALIDÉE par Damien le 14/11/2026, commitée en 96b2fe4 ; 5b en cours**
Tout ce qui suit est lu dans le code (lecture seule) ; `fichier:ligne` relatifs à `app/src/main/kotlin/com/pushblock/app/`.

### 25.1 Inventaire vérifié
**Écarts avec le plan d'origine (à lire d'abord)**
- **X8 n'a été traité dans aucune phase** (confirmé). Et le texte n'est pas celui du plan : l'écran Badges affiche « N paliers sur 23 » (`journey/BadgeText.kt:10`, utilisé `ui/screen/BadgesScreen.kt:~99`) et « +N XP gagnés avec les badges » (`BadgeText.kt:12`). « Badges N / 23 » (`BadgeText.kt:15`) est la PUCE de l'en-tête du Parcours, hors écran Badges.
- Aucune mémoire de « dernière valeur vue » pour l'XP des badges : `XpShownRepository` ne stocke que niveau + XP dans le niveau, par surface `HOME` / `PARCOURS` (`xp/XpShown*.kt:16-25`). `xp.badgeXp` (X8) n'y est pas.
- G9 : aujourd'hui les barres de palier (`BadgesScreen.kt:~211`, `XpBar` fixe) et les « N / seuil » (`BadgeText.progressLine`, utilisé `BadgesScreen.kt:~158` et `~203`) ne s'animent pas ; la seule animation est le rebond de la médaille (`BadgesScreen.kt:131-137`, ressort 0,35 / `StiffnessLow`, 0,82 → 1, une fois, pour une famille qui a un palier jamais vu). Les médailles de la feuille ne bougent pas.
- G10 : `ChallengeRing` (`block/BlockScreens.kt:248-251`) : `animateFloatAsState(target, tween(250))` = 250 ms, **courbe par défaut FastOutSlowIn**, alors que le jeton prévu (§6) est `RingStep` « 250 ms, `Out` » : ce n'est PAS la même courbe (Q4).

**Comptes par catégorie**
| Catégorie | Nb | Éléments |
|---|---|---|
| G9 (badges) | 4 | rebond de médaille `BadgesScreen:131-137` ; barre de palier `:~211` ; « N / seuil » (tuile `:~158`, ligne de palier `:~203`) ; « N sur M paliers » de la feuille `:~178` |
| X8 | 2 | `BadgeText.summary` (compteur de paliers) ; `BadgeText.xpEarned` (XP) |
| G10 | 1 | `ChallengeRing` `BlockScreens:251` (compteur géant : ne défile pas, décidé) |
| `tween(` | 6 | `Motion.kt:85` (respiration 1 200 ms, FastOutSlowIn) ; `:124` (zoom d'arène 300 ms, `Decelerate`) ; `:125` (halo 400 ms, FastOutSlowIn par défaut) ; `:132` (révélation 700 ms, délai 250, FastOutSlowIn) ; `:159` (tremblement 300 ms, linéaire) ; `BlockScreens:251` (250 ms, FastOutSlowIn par défaut) |
| `spring(` | 2 | `Motion.kt:78` (repère du joueur, amortissement 0,4, `StiffnessLow`) ; `BadgesScreen:136` (0,35, `StiffnessLow`) |
| `infiniteRepeatable` | 1 | `Motion.kt:84-85` (respiration du repère, absente sans animations) |
| `animate*AsState` sans spec | 5 | `HomeTile.kt:156-159` ×4 (`animateColorAsState`, ressort par défaut) ; `HomeWidgets.kt:34` (`animateDpAsState`, ressort par défaut) |
| `animate*AsState` avec spec | 1 | `BlockScreens:251` (déjà compté dans les `tween(`) |
| Transitions par défaut cachées | 3 | `MainShell.kt:127-132` et `PermissionsScreen.kt:111-117` : `slideIn/OutHorizontally` + `fadeIn/Out` **sans spec** (= ressorts `StiffnessMediumLow`) et `SizeTransform` par défaut ; `EditHomeScreen.kt:96` `animateScrollToPage` (ressort `MediumLow` par défaut). Les `HorizontalPager` (`HomeModules:115`, `EditHomeScreen:121`) : défilement au doigt, aucune spec écrite. |
| `AnimatedVisibility` / `Crossfade` / `animateContentSize` / `ObjectAnimator` / `ValueAnimator` | 0 | rien dans `main` |
| `delay(` d'animation | 0 | les `delay(` sont des minuteurs : repos `FreeChallengeFlow:191` (1 s), compte à rebours `BlockScreens:146` (10 s), bips `BlockScreens:212`, sondage `HomeViewModel:78`, services, `UsageDebugPanel:73`. Seul `delayMillis = 250` (`Motion.kt:132`) est de l'animation. |
| Internes à Material (aucune spec exposée) | 8 | `PbSnackbarHost`, `PbSheet` (`ModalBottomSheet`, `PbComponents:205`), `AlertDialog` ×4 (`EditHomeScreen`, `DetectorTestScreen`, `BlockScreens:150`, `SessionHistoryScreen`), `Switch` ×2 (`DeveloperToolsScreen:47`, `DetectorTestScreen:496`) : non migrables, listés pour que le garde ne les prenne pas pour un oubli |
| Déjà en fonction pure sur `PbMotion` | — | LEVEL UP, `Glide`, `XpFill`, `ProgressFrames`, etc. : hors jeu |

**Accords de « pompe(s) » faits à la main (inventaire de départ ; après la 5a : 24 appels de `pompes(n)` / `pompesCount(n)`, sur 22 lignes de 12 fichiers)**
- Aide existante, mais `internal` et limitée aux `Long` / au mot seul : `progress/ProgressSources.kt:16` `pompes(n)` (utilisée `:91`, `:94`, `:105`, `:107`).
- Accord inline `if (n > 1) "s"` : `ProgressSources.kt:99-101` (3), `ui/screen/ProgressHubScreen.kt:192` (1), `progress/HubValue.kt:45` (1, suffixes pluriel / singulier).
- Aucun accord (« pompes » en dur, faux pour 0 et 1) : `home/HomeTiles.kt:35` (TalkBack de la tuile Pompes de l'Accueil : « 0 pompes sur 100 »), `block/BlockScreens.kt:107` (Défi : « $required pompes ») et `service/BlockOverlay.kt:89` (surcouche), `ui/screen/FreeChallengeFlow.kt:76`, `GoalDetailScreen.kt:98` et `:103`, `mouvement/ResultView.kt:17` (fin de défi), `SettingsScreen.kt:218` / `:224` (suffixes).
- Autres mécanismes de pluriel, hors « pompes » (listés, non comptés) : `BadgeFamily.thresholdText` (`xp/BadgeFamilies.kt:38`), `GoalCoaching.plural` (`home/GoalCoaching.kt:44`, privé), `HomeLogic.jokersLabel`, `BadgeText.summary` / `chipDescription` (« palier(s) »), `WeekObjective.short` (jokers, défis).
- « 0 pompes » dans Badges : introuvable dans le code actuel (aucun mot « pompes » accolé à un nombre dans `BadgesScreen` ; `thresholdText` donne « 100 pompes »). À re-vérifier sur capture ; pas d'élément compté.

**Libellés de durée hors `HomeLogic.durationLabel` / `DurationText` (espace ordinaire, minutes seules)**
- `block/FreeChallenge.kt:25` (`gainLabel`, « +12 min », « 0 min (plafond atteint) ») et `:30` (`remainingLabel`, « Encore 25 min… ») ; utilisés par `GoalDetailScreen:98/103` et `FreeChallengeFlow`.
- `ui/screen/FreeChallengeFlow.kt:101` (« N min restantes », arrondi au-dessus) et `:211` (« +N min sur Instagram », fin de défi).
- `mouvement/ResultView.kt:15` (« +N min sur X », fin de défi libre) et `:49` (cas de test « 0 min (plafond atteint) »).
- `SettingsScreen.kt:191` (« → N min demain »), `:193` (« N min »), `:251` (suffixe « min » du stepper du Joker).
- `ui/components/HomePreviews.kt:72-102` : 8 libellés en dur (« 1 h 12 », « 10 min », « 4 min », « 2 h 05 », « 1 h 40 »), aperçus seulement.
- Hors périmètre : horloges `m:ss` (`HomeLogic.kt:210`, `MonitorNotificationModel.kt:53`, `UsageDebugPanel.kt:191`) et le panneau dév. (`UsageDebugPanel.kt:141`).
- `WeekObjective` : **2 sites** n'appliquent pas la règle de `DurationText.overLimit` (`progress/ProgressModel.kt:423`, « Limite atteinte » quand l'excès arrondi à la minute est 0) : `progress/WeekObjective.kt:136` (`over > 0` → « Instagram +N min » dès 1 ms ; `short` n'a pas la forme « Limite dépassée de … » : il faut une variante courte de `overLimit`) et `:146` (« a dépassé sa limite » dès `usedMs > limitMs`, même de 1 ms ; doit dire « a atteint » quand l'excès arrondi est 0).

### 25.2 Découpage : il tient, avec un déplacement
- **5a = contenu + badges** : `pompes(n)` (24 appels), durées restantes (`FreeChallenge`, `FreeChallengeFlow`, `ResultView`, `SettingsScreen`, aperçus : une seule fonction), `WeekObjective` (2 sites), puis G9 + X8. Contenu d'abord, animation ensuite, comme en 4a / 4b.
- **5b = G10 + migration de tout le reste + tests-gardes + DESIGN.md / STATE.md.**
- Réserve : le garde des durées (et celui de pluriel) dépend de 5a ; je propose de les livrer en 5a pour verrouiller ce qu'on vient de corriger, et de garder le garde d'animations pour 5b.

### 25.3 Migration : aucune durée ni courbe ne change
Jetons à ajouter dans `PbMotion` (valeurs = celles du code actuel, pas celles du §6 quand elles diffèrent) :
| Existant | Jeton | Valeur exacte |
|---|---|---|
| `tween(250)` anneau du défi | `RingStep` (déjà là, 250) + courbe `Standard` = FastOutSlowIn (0,4 / 0 / 0,2 / 1) | **250 ms, FastOutSlowIn** (≠ `Out` du §6 : Q4) |
| respiration du repère | `MarkerBreath` | 1 200 ms, `Standard`, `RepeatMode.Reverse`, 1 ↔ 1,05 |
| ressort du repère | `MarkerSpring` | amortissement 0,4, `StiffnessLow` |
| ressort de la médaille | `BadgeBounceSpring` | amortissement 0,35, `StiffnessLow` (départ 0,82) |
| arène : zoom / halo / révélation | `ArenaZoom` 300 + `Decelerate` ; `ArenaHalo` 400 + `Standard` ; `ArenaReveal` 700, délai 250, `Standard` | les `ArenaMotion.*_MILLIS` deviennent des alias |
| tremblement d'une ligne | `RowShake` 300, `Linear` | `ShakeMotion.MILLIS` alias (≠ `PbMotion.Shake` 420 du cadenas de LEVEL UP : autre usage) |
| `animateColorAsState` ×4, `animateDpAsState` | `DefaultSpring` = `spring()` de Compose (amortissement 1, raideur `StiffnessMedium`, seuil de visibilité par type) | nommée et passée explicitement ; équivalent exact au défaut |
| `AnimatedContent` MainShell / Permissions | `SlideSpring`, `FadeSpring`, `SizeSpring` (`StiffnessMediumLow`, seuils `IntOffset` / `IntSize(1,1)`) | valeurs par défaut de Compose, écrites en jetons |
| `animateScrollToPage` | `PageScroll` = `spring()` (amortissement 1, `StiffnessMedium`) | défaut réel de `animateScrollToPage`, établi par la preuve pixel du 14/11/2026 (`StiffnessMediumLow` écartait 2 M de pixels à 150 ms) |
- **Impossible à garder identique (listé)** : (1) les 8 composants internes à Material ; (2) `PbMotion.Dot = 200` existe comme **durée** alors que le point de pagination actuel est un ressort par défaut : migrer vers `tween(200)` changerait la courbe, donc le point passe sur `DefaultSpring` (Q5) ; (3) le ressort de la médaille et celui du repère ne sont pas des `Pop` (cubic-bezier) : les remplacer par `Pop`, comme le suggère §3.2 G9, change la forme du rebond : je garde les ressorts nommés (Q3) ; (4) les défauts de Compose peuvent changer avec une montée de version : un test compare chaque jeton `…Spring` à sa valeur littérale pour que ça casse bruyamment.
- `LocalMotionEnabled` : inchangé ; état « sans animations » identique au pixel pour chaque élément migré (tests existants + un par élément).

### 25.4 Tests-gardes (modèle : `TypographieTest.kt:80`, balayage de `src/main/kotlin`, commentaires et chaînes retirés avant recherche)
**(a) Animations** — échoue si, hors `ui/theme/PbMotion.kt`, `mouvement/` et `levelup/` :
- motif interdit : `\btween\(`, `\bspring\(`, `\bkeyframes\b`, `\binfiniteRepeatable\(`, `\bsnap\(`, `\b(FastOutSlowInEasing|LinearEasing|CubicBezierEasing|FastOutLinearInEasing|LinearOutSlowInEasing)\b`, `delayMillis\s*=`, `durationMillis\s*=` ;
- **specs implicites** : tout `animate(Color|Dp|Float|Int|Offset|Size|Value)AsState(` doit porter `animationSpec =` ou un 2e argument `PbMotion.…` ; idem `animateTo(`, `animateScrollTo*(`, `animateItem`, et chaque `slideIn…` / `slideOut…` / `fadeIn` / `fadeOut` / `scaleIn` / `expand…` / `shrink…` d'un `transitionSpec` ; `AnimatedVisibility(`, `Crossfade(`, `animateContentSize(` interdits sans spec jeton ; `AnimatedContent(` exige un `transitionSpec` ET `contentSizeTransform`/`SizeTransform` explicite ;
- dossiers / fichiers exclus : `app/src/test`, `service/`, `ui/screen/UsageDebugPanel.kt`, `DetectorTestScreen.kt`, `DeveloperToolsScreen.kt` (outils, pas de design) ; liste blanche des 8 composants Material internes, chacun avec une phrase de raison ;
- faux positifs : commentaire ou KDoc qui cite `tween(` (retirés avant recherche) ; appel sur plusieurs lignes (lecture jusqu'à la parenthèse fermante équilibrée) ; `snapTo(` n'est pas `snap(` (frontière `\b` + `\(`). Faux négatifs connus : un `AnimationSpec` passé par une variable (exiger qu'elle vienne de `PbMotion.`) et le comportement par défaut de Material (liste blanche).
**(b) Durées** — échoue si, hors `home/HomeLogic.kt` et `progress/ProgressModel.kt` (`DurationText`), une chaîne littérale contient :
- un nombre interpolé ou un chiffre suivi de « min » ou « h » : `(\$\{[^}"]*\}|\$\w+|\d)\s?(min|h)\b` ; ou `/ 60_?000`, `% 60`, `/ 3_?600` dans une expression qui construit une chaîne ;
- exclus : `UsageDebugPanel.kt`, `DetectorTestScreen.kt` (ms, degrés, « Alignement min »), horloges `m:ss` (`HomeLogic.kt:210`, `MonitorNotificationModel.kt:53`) ; les suffixes `" min"` des `IntStepperRow` ne sont PAS exclus (à remplacer par `durationLabel`) ;
- faux positifs probables : « min » de « Alignement min » (écran déjà exclu), « h » d'un identifiant ou d'un `"%02d h"` d'axe ; le motif exige une frontière de mot et un chiffre ou une interpolation juste avant. Risque : moyen ; liste blanche courte et commentée si besoin.
**(c) Pluriel** (à ta décision, un seul test) — échoue si `\$\w+ pompes` / `\} pompes` / `\bpompes"` apparaît dans une chaîne précédée d'un nombre interpolé, hors `Plural.kt` et outils. Risque : bas.

### 25.5 Validation de 5b sur le téléphone (×1,3 uniquement, `/valider-telephone`)
- **Un vrai défi libre à la caméra**, de bout en bout (non rejoué depuis la phase 2) : choix du défi, comptage de 3 à 5 pompes réelles (pas le panneau dév.), écran de fin animé (XP, minutes, libellés corrigés), « Terminer », retour sur l'Accueil sans cascade parasite.
- Défi de blocage : anneau (`RingStep`) sur 2 à 3 pompes, passage au vert à la fin, texte « N pompe(s) ».
- Une vidéo par élément migré et visible : onglets (`MainShell`), onboarding (`PermissionsScreen`), tuile (couleurs), points de l'Accueil, repère du joueur (respiration), arène, tremblement d'une ligne verrouillée. Comparaison avec l'état AVANT migration (captures prises en début de 5b sur le même appareil) ; critère unique : aucun changement visible, sinon on reprend.
- Règles de CLAUDE.md : pas de `force-stop`, pas de `KEYCODE_BACK` / `HOME`.

### 25.6 Questions (mon choix par défaut entre parenthèses)
- **Q1. Badges : animés une fois par session** (comme l'Accueil et le hub, clés « badges/… » dans `HomeSessionViewModel`) **ou de 0 à chaque apparition ?** (**une fois par session** : on rouvre souvent la page depuis la puce du Parcours ; le retour de la feuille d'une famille ne rejoue pas ; un palier gagné pendant la session glisse de l'ancienne à la nouvelle valeur, comme G6.)
- **Q2. Départ des chiffres de X8.** « N paliers sur 23 » : de 0 (**de 0**). « +N XP gagnés » : de 0 (**de 0, sans nouvelle persistance** : `badgeXp` change rarement ; « depuis la dernière valeur vue » demande `XpSurface.BADGES`, une clé `shown_badges_*` et son test).
- **Q3. Rebond des médailles** : ressorts actuels en jetons nommés (**oui**) ou `Pop` comme §3.2 G9 (changement visible).
- **Q4. Courbe de l'anneau du défi** : `RingStep` avec la courbe actuelle FastOutSlowIn (**oui**) ; le `Out` du §6 serait un changement visible.
- **Q5. Jeton `Dot` (200 ms)** : le supprimer, remplacé par `DefaultSpring` (**supprimer**).
- **Q6. Durées restantes** (« Encore N min », « N min restantes ») : passer par `durationLabel`, arrondi au-dessus gardé à l'appelant (**oui**).
- **Q7. Gardes** : durées + pluriel livrés en 5a, animations en 5b (**oui**) ; garde de pluriel (**oui**).
- **Q8. `Plural.kt`** : seulement `pompes(n)` en 5a, les autres accords listés mais non touchés (**oui**).
- **Q9. Panneau dév. et écrans d'outils** exclus des gardes (**oui**).

### 25.7 Décisions de Damien (11/11/2026)
- **Q1 à Q9** : mes choix par défaut, tous retenus.
- **Garde (a)** : seul `ui/theme/PbMotion.kt` est exclu. `mouvement/`, `levelup/` et `service/BlockOverlay.kt` sont balayés ; les littéraux qu'ils contiennent sont listés pour la 5b (§25.8).
- **Garde (b)** : uniquement le motif sur les chaînes littérales ; aucune détection d'arithmétique (`/ 60000`, `% 60`).
- **5b, « aucun changement visible »** : prouvé par captures JVM à horloge figée (début, milieu, fin) avant / après migration, comparaison pixel à pixel, 0 pixel différent. Les vidéos du téléphone complètent, elles ne décident pas.
- **Garde (a), littéraux à traiter en 5b (§25.8)** : balayage de `mouvement/`, `levelup/` et `service/BlockOverlay.kt` (recherche faite à la main avant la 5b) : AUCUN `tween(` / `spring(` / `animate*AsState` / durée en dur ; seul résultat : un commentaire de `levelup/LevelUpFrame.kt:189` (« keyframes CSS »), que le garde retire avant recherche. `BlockOverlay.kt` n'a aucune animation.
- **5a seulement d'abord** : contenu (`Plural.kt`, durées, `WeekObjective`), gardes (b) et (c), G9 + X8 (une fois par session, clés « badges/… », retour de la feuille posé, palier gagné = glissement, X8 de 0, rebond via `BadgeBounceSpring`).
