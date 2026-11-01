# Plan — Chantier Mouvement (étape 1 : inventaire)

Branche ui-5c. Pas de commit. **Aucun code d'application avant ta validation de ce plan.** Seul code écrit à ce stade : `app/src/test/.../mouvement/DoomscrollerBarOptionsTest.kt` (captures des 3 options, point 2). Mêmes interdits que les chantiers précédents (font_scale / wm density / wm size, réglages d'accessibilité par adb, appops, force-stop / kill, uiautomator dump, BACK / HOME, commit ; `mCurrentFocus` vérifié avant chaque tap ; accessibilité coupée → attendre 10 s puis `dumpsys accessibility`). Aucune mesure à l'œil : script `docs/ref/tools/measure_mouvement.py`.

## État

- [x] Lecture : PROJECT_STATE, DESIGN (« Mouvement — jetons »), PLAN_levelup, code de tous les écrans listés ci-dessous.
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
- **Phase 5 — Badges, défi, reste.** G9, G10, migration des animations existantes vers les jetons, mise à jour de DESIGN.md / PROJECT_STATE.md, relecture : plus aucune durée ni courbe en dur (test qui échoue si `tween(` avec un nombre littéral ou `spring(` apparaît hors `PbMotion`).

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
