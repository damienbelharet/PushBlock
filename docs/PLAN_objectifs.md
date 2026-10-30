# Plan Objectifs — snackbar, « 7 jours sous tes limites », chip flamme

Branche ui-5c, base 54197aa. Pas de commit. Mêmes interdits que `PLAN_progress.md` (font_scale, wm density/size, réglages d'accessibilité, appops, `am force-stop`/kill de PushBlock). **INTERDIT aussi : `uiautomator dump`** (il déconnecte le service d'accessibilité) : pour repérer un élément, mesurer sur une capture (`screencap`) avec les scripts de `docs/ref/tools/`. Tests adb : premier plan vérifié avant chaque tap/swipe, jamais BACK ni HOME, `am start` autorisé. Si l'accessibilité se coupe : s'arrêter et dire « réactive l'accessibilité ». Captures 1344×2992, 3 px = 1 dp, font_scale 1,3 (lecture seule).

## État

- [x] Exploration + ce plan — **validé** (réponses §7)
- [x] Phase 1 — chip flamme + snackbar — **validée avec corrections (§8bis, faites)**
- [x] Phase 2 — logique de l'objectif + tests + rapport sur les vraies données — **validée** (§10)
- [x] Phase 3 — UI de la carte + écran détail — **codée et mesurée sur le téléphone (§11), en attente de validation**
- [ ] Phase 3 — carte + écran détail

Téléphone branché (44091FDJG00280). La cause de « plus atteignable » (§2.2) sera confirmée sur les vraies données avant de coder la phase 2.

## 1. Snackbar à la place du toast du Joker

### 1.1 Code actuel
- `HomeScreen.kt:160` : `askJoker()` → `Toast "Aucune appli bloquée à débloquer"` quand `jokerTarget == null`. Le bouton « Joker (N) » (`PbPillButton`, `filled = jokerReady`, `enabled = jokerReady`) est **désactivé** dans ce cas : `PbPillButton` met `clickable(enabled = false)`, donc **le toast n'est atteint que par la tuile Jokers** (`HomeTileId.JOKERS → askJoker()`), pas par le bouton. À confirmer sur le téléphone : si c'est bien le cas, un tap sur le bouton grisé ne fera rien. Pour que le bouton déclenche la snackbar, il faut le laisser cliquable en apparence grisée (même `alpha 0,38`, `enabled` visuel seulement) → **Question Q1**.
- `MainShell` : `Column { Box(weight 1f, consumeWindowInsets(navigationBars)) { AnimatedContent(onglet) }; PbNavigationBar }`. Un `SnackbarHost` aligné en bas **dans ce `Box`** se place automatiquement au-dessus de la barre du bas, jamais par-dessus.
- Thème : `darkColorScheme` sans `inverseSurface`/`inverseOnSurface` explicites → valeurs par défaut M3 sombre (fond clair, texte sombre). **Piège** : `PushBlockShapes.extraSmall = 10 dp` alors que la forme du conteneur de snackbar M3 est « extra small » = **4 dp** ; sans forme explicite elle hériterait de 10 dp. Je passe donc la forme de la spec (4 dp) explicitement.

### 1.2 Composant
- `ui/components/PbSnackbar.kt` : `PbSnackbarState` (enveloppe un `SnackbarHostState`, `show(message)` annule la snackbar précédente puis affiche en `SnackbarDuration.Short`, sans action), `PbSnackbarHost` (`SnackbarHost` + `Snackbar` M3 standard : `containerColor = inverseSurface`, `contentColor = inverseOnSurface`, forme 4 dp, élévation de la spec, texte `bodyMedium` avec `HealthBody` : wght 440 / opsz 14 / wdth 100 / ROND 100, suit l'échelle de police) et `LocalPbSnackbar` (CompositionLocal fourni par `MainShell`, `show` appelable depuis n'importe quel écran de l'onglet).
- Dimensions : **lues dans les tokens de `compose-material3` de la BOM du projet (`SnackbarTokens` / source de `Snackbar`)**, pas estimées : hauteur mini 1 ligne / 2 lignes, marge latérale, padding du texte, rayon, élévation. Je les reporte dans le tableau de la phase 1 avec la version de la bibliothèque. Le texte tient sur 1 ou 2 lignes selon l'échelle ; la hauteur suit (mini 1 ligne → 2 lignes).
- Position : bas du `Box` de contenu de `MainShell` (au-dessus de la barre du bas) ; marge basse de la spec.
- Texte : « Aucune appli bloquée. Garde tes jokers pour plus tard. » ; pas d'action ; durée courte (`Short` = 4 s ; l'accessibilité peut l'allonger via `recommendedTimeoutMillis`).
- Le bouton garde son apparence ; les autres toasts de l'Accueil ne changent pas sans accord.

### 1.3 Tous les `Toast` de l'appli (grep exhaustif sur `*.kt`)

| # | Fichier : ligne | Texte | Contexte | Proposition |
|---|---|---|---|---|
| 1 | `HomeScreen.kt:160` | « Aucune appli bloquée à débloquer » | tuile / bouton Joker, aucune appli bloquée | **→ snackbar** (nouveau texte) |
| 2 | `HomeScreen.kt:161` | « Plus de joker aujourd'hui » | idem, jokers épuisés | → snackbar (même geste, même composant) |
| 3 | `HomeScreen.kt:177` | « Aucune appli surveillée » | tuile « Appli bloquée » sans appli | → snackbar |
| 4 | `HomeScreen.kt:272` | « Encore $left appui(s) pour les outils développeur » | titre « PushBlock », **debug seulement** | garder le Toast (outil debug) |
| 5 | `EditHomeScreen.kt:156` | « Plus d'emplacement libre sur cette page » | écran Modifier l'accueil (`Screen.EDIT_HOME`, hors `MainShell`) | snackbar **si** un hôte est ajouté à cet écran ; sinon Toast |
| 6 | `EditHomeScreen.kt:179` | « Pas d'emplacement d'anneau libre sur cette page » | idem | idem |
| 7 | `FreeChallengeFlow.kt:148` | « Défi réussi » | fin d'un défi libre (`Screen.CHALLENGE`, plein écran, caméra) | garder le Toast (écran plein sans barre du bas ; message transitoire) |
| 8 | `SessionHistoryScreen.kt:62` | message du ViewModel, `LENGTH_LONG` (export / partage de sessions) | historique des sessions (Réglages) | garder le Toast (message long, dynamique) ; à revoir si tu veux |

Les points 2 et 3 sont dans le même `when` que le point 1 : je recommande de les passer aussi (sinon l'Accueil mélange deux styles). 5 et 6 demandent un `PbSnackbarHost` dans `EditHomeScreen` : **Q2**.

## 2. Objectif « 7 jours sous tes limites »

### 2.1 Code actuel
- `home/WeeklyGoals.kt` : `compute()` → `WeeklyGoal(kind, done, target, days: List<Boolean>)`. `underLimitsDays()` : par jour de la semaine, `false` si `day > today` ou `day < first` (premier jour de stats), `false` si `day == today && blockedNow`, sinon `HomeLogic.dayUnderLimits()` (= frozen.validated d'un jour clos, sinon `dayValid` avec les seuils actuels). `done = days.count { it }`.
- `WeeklyGoal.subtitle` : « Encore $remaining jours » avec `remaining = target − done`, **sans tenir compte de la faisabilité**.
- `home/GoalCoaching.kt` : `reachable(goal, ctx) = done + daysLeft + 1 >= target` avec `daysLeft` = jours **après** aujourd'hui (`HomeViewModel`). Phrase « …ne sont plus atteignables cette semaine » si `!reachable`.
- `ui/screen/HomeModules.kt:GoalCard` + `DayBars` : 7 barres 12 × 38 dp, écart 5 dp, `AccentBlue` (#A8C7FA) si vrai, `Track` (#333537) sinon ; sceau vert si atteint.
- `ui/screen/GoalDetailScreen.kt` : carte, coaching, « Défis suggérés », « Ta progression » ; **un seul écran pour les 3 objectifs**.
- Navigation : `Screen.GOAL_DETAIL`, `goalKind` dans `MainActivity`. `PROGRESS_DETAIL` revient toujours à `Screen.HOME` (pas à `GOAL_DETAIL`).

### 2.2 Pourquoi la carte dit « Encore 7 jours » et l'écran « plus atteignable » (lecture du code, à confirmer sur le téléphone)
Deux contrôles indépendants qui ne regardent pas la même chose :
1. Le sous-titre de la carte = `target − done` : il ne sait pas si l'objectif est encore atteignable. `done = 0` donne « Encore 7 jours ».
2. L'écran appelle `reachable` : `0 + daysLeft + 1 >= 7`. Le vendredi 30/10 (`daysLeft = 2`) : `3 < 7` → « plus atteignables ».
3. Pourquoi `done = 0` un vendredi : `underLimitsDays` met `false` pour **tous les jours d'avant le premier jour de stats** (`day < first`). D'après le §2 de `PLAN_progress.md`, le téléphone n'avait qu'**un jour** de stats (le 30/10) : lundi → jeudi (26 → 29) comptent donc **comme ratés** alors qu'il n'y a simplement pas de données. Et aujourd'hui ne compte pas s'il y a un joker, un défi de blocage, une appli à sa limite ou une appli bloquée en ce moment.
4. Défaut en plus : `done` inclut aujourd'hui quand il est « bon » et `reachable` ajoute `+ 1` pour aujourd'hui → **double comptage** (l'objectif paraît atteignable un jour de trop).

### 2.3 Écarts entre le code et la règle demandée (à valider)

| Règle demandée | Code actuel | Décision proposée |
|---|---|---|
| Semaine lundi → dimanche | `usage.weekStart` mémorisé par le minuteur (n'avance qu'au vrai minuit, insensible à un changement d'horloge) | **Garder** ce lundi (comme les autres objectifs) ; `mondayOf(today)` seulement s'il est inconnu |
| Jour validé = `HomeLogic.dayValid`, figé à la clôture | Idem pour les jours clos (`frozen.validated`), mais seuils **actuels** si le jour n'est pas encore figé | Identique ; la nouvelle logique appelle la même fonction (§2.4) |
| **Aujourd'hui n'est jamais validé avant minuit** | Aujourd'hui compte comme réussi s'il est « bon » | **Changer** : aujourd'hui = `EN COURS`, jamais compté dans N |
| Jours sans données | Avant le 1er jour de stats : ratés ; après : validés (aucun usage) | Avant le 1er jour de stats : **« Pas de données »**, ni validé ni raté (voir Q3) ; après : validé comme la Série |
| Écran total non compté | Écran total absent de `dayValid` | Inchangé |
| États EN COURS / MANQUÉ / ATTEINT | Pas d'état, `reached` seulement | Nouveau (§2.4) |
| ATTEINT (7/7) | **Impossible** : dimanche n'est validé qu'à minuit, c'est-à-dire quand la semaine suivante commence | **Question bloquante Q4** |

### 2.4 Logique pure : `progress/WeekObjective.kt`
Entrées : `StatsData`, `weekStart`, `today`, seuils actuels (`thresholdsMs`), `blockedNow`. Sortie `WeekObjective` :
- `days: List<ObjectiveDay>` (7) : `day`, `state` ∈ `VALID`, `FAILED`, `TODAY`, `FUTURE`, `NO_DATA`, `reasons: List<ObjectiveReason>`, `warn` (pour `TODAY` : une appli dépasse 80 % de sa limite sans l'atteindre, même seuil que la Série J).
- `status` ∈ `IN_PROGRESS` (aucun jour clos raté), `MISSED` (≥ 1 jour clos raté), `REACHED` (7 jours validés) ; `validatedCount` (N, jours clos validés), `daysLeft` (M, aujourd'hui compris), `firstFailed`.
- Pas de duplication de règle : j'extrais de `HomeLogic.dayValid` une fonction `failures(d, limits): List<DayFailure>` (`AppOverLimit(pkg, overMs)`, `Emergency(n)`, `BlockChallenge(n)`, `TotalOverMin` pour les anciennes lignes sans détail par appli) et `dayValid = failures(...).isEmpty()`. Un test garantit l'équivalence sur de nombreux cas. Un jour clos figé prend `frozen.validated` **et** les limites figées (`frozen.appLimits`) pour expliquer la raison ; un jour clos non figé prend les seuils actuels (comme la Série).
- Raisons, dans cet ordre : applis (plus gros dépassement d'abord) « Instagram +12min » (dépassement exactement nul : « Instagram limite atteinte »), « 1 joker » / « 2 jokers », « 1 défi de blocage » / « 2 défis de blocage » ; séparées par « · ». Durées avec `DurationText.plain` (« 12min », « 1h 05min »).
- Phrase de MANQUÉ : « Objectif manqué : mardi, Instagram a dépassé sa limite. Nouvel essai lundi. » / « …un joker a été utilisé… » / « …un défi de blocage a été lancé… » ; plusieurs raisons le même jour : jointes par « et » (2) ou « , … et » (3+) — **Q5**.
- `WeeklyGoal` (carte de l'Accueil) reçoit l'état et `days: List<ObjectiveDay>` à la place de `List<Boolean>` ; `reachable` / coaching de ce seul objectif sont remplacés par les phrases demandées. Les deux autres objectifs ne changent pas.
- Tests `WeekObjectiveTest` : EN COURS (aucun jour raté), MANQUÉ (1 raison / raisons multiples / premier jour raté parmi plusieurs), ATTEINT (7/7), aujourd'hui jamais validé (même s'il est « bon »), jour sans données (avant le 1er jour de stats ; trou au milieu), changement de limite en cours de semaine (limite figée ≠ limite actuelle), joker seul, défi de blocage seul, application pile à sa limite, passage dimanche → lundi (voir Q4), jours à venir, accord au singulier, `dayValid` ≡ `failures().isEmpty()`.

### 2.5 Rapport sur les vraies données (fin de phase 2, téléphone requis)
Lecture seule comme en phase 0 (`run-as … cat` du fichier DataStore « stats », décodage par script, rien d'écrit), puis exécution de `WeekObjective` sur ces données : pour chaque jour de la semaine du 26/10 → état, raison, limites figées, et la cause exacte de « plus atteignable ». Sans téléphone je ne peux que répéter l'hypothèse du §2.2.

### 2.6 UI (phase 3)
**Carte** (`GoalCard`, même carte pour l'Accueil et la tête de l'écran détail)
- Sous-titre : EN COURS « N sur 7 · encore M jours » (« encore 1 jour » au singulier) ; MANQUÉ « Manqué cette semaine » ; ATTEINT « Atteint » (sceau vert actuel conservé).
- 7 barres, même forme (12 × 38 dp, rayon 6 dp, écart 5 dp) : validé = `AccentBlue` #A8C7FA (remplissage actuel) ; raté = `UsageRed` #F28B82 (couleur déjà utilisée par les croix de la Série J ; ta valeur #F28A82 diffère d'un niveau, je réutilise la constante existante) ; à venir = `Track` #333537 (gris actuel) ; **aujourd'hui = barre grise `Track` + disque `Track` #333537 derrière la lettre, comme le jour courant du mini-graphique du hub** (aucune nouvelle couleur) ; jour sans données = barre grise.
- Lettres L M M J V S D sous les barres : pas de 17 dp (12 + 5). Police `HealthBody`, ~10 sp (≈ 13 dp d'em à 1,3), « M » ≈ 11 dp de large < 17 dp : tient. Coût en hauteur ≈ 4 dp d'écart + ≈ 17 dp de ligne = **+ ≈ 21 dp sur ≈ 82 dp (+ 26 %)**. Proposition : les mettre sur la carte de l'Accueil et du détail si la capture confirme la largeur ; sinon seulement sur le détail. Mesures en phase 3 (tableau).
- Disque du jour sous la lettre : Ø 19 dp comme le hub (mesure de référence §10 de `PLAN_progress.md` : 56-58 px).

**Écran détail** (refonte pour cet objectif)
- ← + titre « 7 jours sous tes limites » (en-tête de `ProgressDetailScreen`, même style) ; carte en tête ; phrase principale (EN COURS / MANQUÉ / ATTEINT, textes de ta demande, « N jours validés » / « 1 jour validé » / « Aucun jour validé pour l'instant… »).
- Liste des 7 jours lundi → dimanche : rangées du détail Progrès (233 px = 77,7 dp, écart 2 dp, fond #1E1F20, 1re rangée coins hauts 28 dp, autres 4 dp ; je factorise la rangée aujourd'hui privée de `ProgressDetailScreen` pour la réutiliser). Gauche : icône d'état de la Série J (`ConditionIcon` : coche #82DA8A, croix #F28B82, horloge #FED68E pour aujourd'hui si une appli dépasse 80 %) ; **aujourd'hui sans alerte : rond neutre contour `Outline`/`TextSecondary` avec point central** (ou horloge `TextSecondary`) — à proposer visuellement en capture (Q6). Libellé « Lundi 26 oct. » ; seconde ligne = raison (« Sous tes limites », « Instagram +12min · 1 joker », « En cours », « À venir », « Pas de données »), 2 lignes max.
- Tap : jour passé ou aujourd'hui → `ProgressRoute(STREAK, DAY, décalage)` (Série J de ce jour, « Ce qui a compté ») ; à venir et « Pas de données » non cliquables. Le retour revient à l'écran de l'objectif : nouvel état d'origine dans `MainActivity` (aujourd'hui `PROGRESS_DETAIL` revient à `Screen.HOME`).
- Supprimés : « Défis suggérés », « Ta progression ». Aucune couleur nouvelle.
- Pour les deux autres objectifs (défis libres, jours sans joker) : `GoalDetailScreen` actuel conservé tel quel (Q7).

## 3. Chip flamme (Accueil et hub Progrès)

- Code : `TopRow` (`HomeScreen.kt`, partagé par l'Accueil et `ProgressHubScreen`) : `PbBadge` (rayon 10 dp, padding 5 × 10, flamme 16 dp) dans une rangée de **40 dp**, sans clic, `contentDescription` « Série de N jours ».
- Tap → `onOpenProgressDetail(ProgressMetricKey.STREAK, Span.DAY)` (jour courant, offset 0) : détail Série vue J sur aujourd'hui (« Ce qui compte aujourd'hui »). Le retour restitue l'origine (Accueil ou onglet Progrès : mécanisme déjà en place pour les tuiles, §10).
- Ripple : `Modifier.indication(source, ripple())` sur le chip clippé à sa forme (10 dp) ; la zone tactile est une `Box` de **48 × 48 dp minimum** autour du chip (`clickable(indication = null)` + `interactionSource` partagée) : le chip ne change pas de taille visuelle. La rangée passe de 40 à 48 dp pour contenir la zone tactile (hit-test limité aux bornes du parent) et le `padding(top)` des deux appelants baisse de 4 dp pour que le chip et le titre « PushBlock » ne bougent pas d'un pixel (vérifié par capture avant/après).
- `contentDescription` « Série : N jours. Voir le détail » (« Série : 1 jour. Voir le détail », « Série : 0 jour. … »), `Role.Button`. Remplace l'ancien « Série de N jours ».
- Tests : libellé d'accessibilité (0 / 1 / N) en test unitaire ; clic vérifié sur le téléphone.

## 4. Tableaux de mesure (à remplir à la fin de chaque phase, tolérance ± 5 %)

**Phase 1 — snackbar** (référence = tokens M3 de la BOM, lus dans la bibliothèque)

| Mesure | Référence | PushBlock | Écart |
|---|---|---|---|
| Hauteur 1 ligne / 2 lignes | tokens | — | — |
| Rayon du conteneur | 4 dp | — | — |
| Marge latérale / marge sous la snackbar (au-dessus de la barre) | tokens | — | — |
| Padding horizontal du texte | tokens | — | — |
| Taille de police / interligne | bodyMedium 14 sp / 20 sp (×1,3) | — | — |
| Couleurs fond / texte | inverseSurface / inverseOnSurface | — | — |
| Position : bord bas de la snackbar − bord haut de la barre du bas | ≥ 0 | — | — |

**Phase 1 — chip** (référence = chip actuel, avant modification)

| Mesure | Avant | Après | Écart |
|---|---|---|---|
| Position du chip (x, y), taille | — | — | — |
| Position du titre « PushBlock » | — | — | — |
| Zone tactile | 30 dp env. | ≥ 48 dp | — |

**Phase 3** : colonnes Référence / PushBlock / écart pour la carte (hauteur, barres, pas, lettres, disque) vs carte Objectifs actuelle et mini-graphique du hub ; rangées de la liste vs rangées de Progrès ; icône d'état vs `ConditionIcon` de la Série J (60 px de côté, centre à 83,5 px du bord de la demi-carte).

## 5. Fichiers prévus
`ui/components/PbSnackbar.kt` (nouveau), `ui/screen/MainShell.kt`, `ui/screen/HomeScreen.kt` (snackbar, chip), `ui/screen/ProgressHubScreen.kt` (padding du `TopRow`), `home/HomeLogic.kt` (`failures`, `dayValid`), `progress/WeekObjective.kt` (nouveau) + `WeekObjectiveTest.kt`, `home/WeeklyGoals.kt` / `GoalCoaching.kt` (objectif « sous tes limites » seulement), `ui/screen/HomeModules.kt` (carte), `ui/screen/GoalDetailScreen.kt` (refonte), `ui/screen/ProgressDetailScreen.kt` (rangée extraite), `MainActivity.kt` (origine du retour).

## 6. Questions avant de coder

1. **Q1 — Bouton Joker.** Quand aucune appli n'est bloquée, il est **désactivé** : un tap n'appelle rien aujourd'hui (seule la tuile Jokers y arrive). Je le laisse visuellement grisé mais cliquable pour qu'il affiche la snackbar ? (recommandé)
2. **Q2 — Autres toasts.** OK pour passer 2 et 3 (Accueil) en snackbar ? Pour 5 et 6 (Modifier l'accueil) : ajouter un hôte à cet écran, ou garder le Toast ? Les 4, 7, 8 restent des Toast.
3. **Q3 — Semaine d'installation.** Les jours d'avant le premier jour de stats sont « Pas de données » : ni validés ni ratés. L'objectif reste alors EN COURS mais ne peut plus atteindre 7/7. Qu'affiche la carte ? Je propose : MANQUÉ avec la phrase « Pas assez de données cette semaine. Nouvel essai lundi. » (à ta main).
4. **Q4 — ATTEINT (bloquant).** Dimanche ne peut être validé qu'à minuit, quand la semaine suivante commence : « 7/7 » n'existe donc jamais dans la semaine en cours. Options : **(a, recommandée)** le lundi, la carte garde la semaine qui vient de se terminer avec son résultat final (ATTEINT ou MANQUÉ) jusqu'à la fin du lundi, puis repart sur la nouvelle semaine ; **(b)** dimanche compte « validé » dès qu'il est encore bon à 23 h 59 (hors règle) ; **(c)** le sceau n'apparaît que par une célébration/notification le lundi à 00 h, la carte du lundi montrant la nouvelle semaine.
5. **Q5 — Phrase de MANQUÉ.** Plusieurs raisons le même jour : toutes ou seulement la première ? Je propose toutes, jointes par « et ».
6. **Q6 — Aujourd'hui sans alerte.** Icône neutre : rond contour gris avec point central, ou horloge grise ? Et aujourd'hui **déjà raté** (joker, défi de blocage, appli bloquée) : je propose de le laisser « En cours » avec l'icône croix rouge et la raison, mais **sans** passer l'objectif à MANQUÉ avant minuit (règle demandée) — ou MANQUÉ tout de suite ?
7. **Q7 — Les deux autres objectifs** gardent leur écran actuel (défis suggérés, progression) ; seul « 7 jours sous tes limites » est refondu. OK ?
8. **Q8 — Rouge.** Tu écris #F28A82, la constante `UsageRed` vaut #F28B82 (et sert aux croix de la Série J). Je garde la constante ?

## 7. Décisions validées (réponses au §6) — elles remplacent le texte du §2 / §3 en cas de différence

1. **ATTEINT** : le lundi, la carte et l'écran montrent la semaine finie avec son résultat jusqu'à la fin du lundi, puis la nouvelle semaine.
2. **Jour sans données = jamais un jour raté** (corriger aussi l'atteignabilité). Barres et liste : gris, « Pas de données ». Si la semaine contient ≥ 1 jour sans données : état **PREMIÈRE SEMAINE** : sous-titre « Première semaine · N validés », phrase « Ta première semaine complète commence lundi. N jours validés pour l'instant. » (accord, 0 : « Aucun jour validé pour l'instant. »). ATTEINT impossible cette semaine-là ; un jour raté met quand même MANQUÉ.
3. **Aujourd'hui déjà raté** (joker, défi de blocage, limite atteinte) : MANQUÉ immédiatement, croix rouge sur aujourd'hui, phrase « Objectif manqué : aujourd'hui, <raison>. Nouvel essai lundi. » Aujourd'hui n'est jamais *validé* avant minuit, mais peut être *raté*. Même liste de causes que `dayValid` (`HomeLogic.failures`). **À signaler : les causes d'aujourd'hui dépendent des limites par appli *actuelles* (modifiables en cours de journée).** Un échec du jour peut donc disparaître si la limite est relevée (les assouplissements de minuit sont déjà différés, mais une limite relevée à la main l'est tout de suite). Les jokers et défis de blocage, eux, ne disparaissent pas.
4. Bouton Joker : grisé mais cliquable, le tap affiche la snackbar, `contentDescription` cohérent (pas « désactivé »).
5. Toasts passés en snackbar : `HomeScreen` 160, 161, 177 et `EditHomeScreen` 156, 179 (hôte ajouté à cet écran). Restent des Toast : `HomeScreen` 272 (debug), `FreeChallengeFlow` 148, `SessionHistoryScreen` 62.
6. Raisons multiples : toutes ; liste « a · b », phrase « a et b ».
7. Aujourd'hui sans alerte : horloge grise #C6C6C6, même dessin que l'horloge ambre.
8. Seul « 7 jours sous tes limites » est refondu.
9. Rouge : constante `UsageRed` #F28B82.
10. Snackbar : coins 4 dp **explicites** ; dimensions = tokens M3 lus dans le bytecode de `material3-android-1.4.0.aar` (le cache Gradle ne contient pas de jar de sources) : aucune valeur estimée.

### Tokens M3 lus (material3 1.4.0)
| Token | Valeur |
|---|---|
| `SnackbarTokens.SingleLineContainerHeight` / `TwoLinesContainerHeight` | 48 dp / 68 dp |
| `SnackbarTokens.ContainerShape` | `CornerExtraSmall` = 4 dp (`ShapeTokens`) — le thème PushBlock le redéfinit à 10 dp : forcé à 4 dp |
| `SnackbarTokens.ContainerElevation` | `ElevationTokens.Level3` = 6 dp |
| `ContainerColor` / texte | `InverseSurface` / `InverseOnSurface` |
| `SupportingTextFont` | `BodyMedium` = 14 sp / interligne 20 sp |
| `SnackbarKt` : largeur max / hauteur jusqu'à la 1re ligne / espacement horizontal / padding vertical | 600 dp / 30 dp / 16 dp / 6 dp |
| Marges extérieures | **aucun token** : la bibliothèque n'en met pas (`SnackbarHost` est nu). Choix PushBlock : 16 dp sur les côtés (`ScreenMargin`), 8 dp au-dessus de la barre du bas — à signaler comme non issu de la spec |

## 8. Phase 1 — faite (en attente de validation)

**Code** : `ui/components/PbSnackbar.kt` (`PbSnackbarState`, `rememberPbSnackbarState`, `LocalPbSnackbar`, `PbSnackbarHost`, forme 4 dp explicite, `HealthBody`), hôte dans `MainShell` (au-dessus de `PbNavigationBar`) et dans `EditHomeScreen` ; `HomeScreen` : les 3 toasts passent en snackbar, le bouton Joker est grisé mais cliquable (`PbPillButton(dimmed = …)`, plus de `enabled = false`, donc pas d'état « désactivé » pour l'accessibilité) ; `EditHomeScreen` : les 2 toasts passent en snackbar ; chip flamme : `TopRow(…, onStreak)`, zone tactile ≥ 48 dp, ondulation clippée à la forme du chip, `contentDescription` « Série : N jours. Voir le détail » ; rangée du haut 48 dp, `padding(top)` 10 → 6 dp, espace sous la rangée − 4 dp (Accueil et hub) pour que rien ne bouge. Suite de tests : verte (aucun test ajouté, voir limites).

**Mesures** (captures du téléphone, font_scale 1,3, 3 px = 1 dp ; `docs/ref/objectifs/`)

| Mesure | Référence | PushBlock | Écart |
|---|---|---|---|
| Rayon du conteneur | 4 dp (`ShapeTokens.CornerExtraSmall`) | 12 px = 4 dp | 0 % |
| Hauteur, 2 lignes (texte à 1,3) | ≥ 68 dp (2 lignes, token) | 70,3 dp (211 px) | +3,4 % |
| Hauteur 1 ligne | 48 dp | non capturée (le texte tient sur 2 lignes à 1,3) | — |
| Marge latérale | 16 dp (choix PushBlock, pas de token) | 48 px = 16 dp (gauche), droite 1295 → bord 1344 : 49 px | 0 % |
| Écart au-dessus de la barre du bas | 8 dp (choix) ; jamais par-dessus | 25 px = 8,3 dp (bas 2655, haut de la barre 2680) | +4 % |
| Padding gauche du texte | 16 dp (`HorizontalSpacing`) | 16,7 dp (encre, avec l'approche de la lettre) | +4 % |
| Couleur fond / texte | `inverseSurface` / `inverseOnSurface` (défauts M3 sombre) | #E6E0E9 / #322F35 (encre minimale mesurée) | identiques aux défauts M3 |
| Police | `bodyMedium` 14 sp / 20 sp, ici axes 440 / opsz 14 / wdth 100 / ROND 100 | idem (suit l'échelle) | — |
| Élévation | 6 dp (Level3) | non mesurable sur capture | — |

Chip flamme (avant → après, mêmes captures) : chip x 48 → 202, y 196 → 286 (30 dp de haut) **identique** ; titre « PushBlock » x 509 → 838, y 213 → 265 **identique** ; sommet de l'anneau Pompes y = 452 **identique** ; hub : chip identique à celui de l'Accueil. Zone tactile : 30 dp → 48 dp de haut (largeur : 48 dp mini). Parcours : tap sur le chip de l'Accueil → Série J « Aujourd'hui » (« Ce qui compte aujourd'hui ») puis retour : image **identique** à l'Accueil d'origine (écart de pixels 0 %) ; depuis le hub : idem, retour à l'onglet Progrès (écart 0 %).

**Limites** : durée de la snackbar (Short = 4 s) non chronométrée ; seule la snackbar du Joker a été déclenchée sur le téléphone (« Plus de joker », « Aucune appli surveillée » et les deux de Modifier l'accueil passent par le même `show`, non déclenchés faute de situation : jokers à 2, une appli surveillée, pages non pleines) ; la zone tactile 48 dp est vérifiée par construction (rangée de 48 dp), pas par un tap hors du chip ; libellé d'accessibilité non testé en unitaire (chaîne inline). Je n'ai pas modifié `font_scale`, la densité, ni la taille d'écran ; accessibilité toujours active après l'installation.

### 8bis. Corrections de la phase 1 (retours de l'utilisateur) — faites

- **Couleurs de la snackbar** : fond #E2E2E2 (`PbColors.SnackbarContainer`, aucune constante existante n'avait cette valeur), texte = `PbColors.Background` (#131314). Police `HealthBody` (wght 440 / opsz 14 / wdth 100 / ROND 100), 14 sp / interligne 20 sp / 0,25 sp (token bodyMedium, écrit explicitement dans `SnackbarText`).
- **Les 5 snackbars déclenchées sur le téléphone** (captures `docs/ref/objectifs/snackbar_*.png`) :

| Snackbar | Hauteur | Marges G / D | Écart bas |
|---|---:|---:|---|
| Aucune appli bloquée. Garde tes jokers pour plus tard. (2 lignes) | 70,3 dp | 16 / 16 dp | 8,0 dp au-dessus de la barre du bas |
| Plus de joker aujourd'hui (1 ligne) | 48,0 dp (token 48) | 16 / 16 | 8,0 dp |
| Aucune appli surveillée (1 ligne) | 48,0 dp | 16 / 16 | 8,0 dp |
| Plus d'emplacement libre sur cette page (Modifier l'accueil, 1 ligne) | 48,0 dp | 16 / 16 | 32 dp du bord bas de l'écran (barre de gestes 24 dp + 8 dp), au-dessus de la barre de gestes |
| Pas d'emplacement d'anneau libre sur cette page (2 lignes) | 70,3 dp | 16 / 16 | 32 dp du bord bas de l'écran |

  Texte : encre #131314 mesurée sur les captures. Dans Modifier l'accueil, la snackbar est dessinée **au-dessus** du contenu défilant (dernier enfant du conteneur) : elle ne passe sous aucun élément et ne recouvre pas la barre de gestes. **« Plus de joker » et « Aucune appli surveillée » ont été déclenchés par deux boutons d'essai ajoutés aux Outils développeur** (debug seulement : `DebugSnackbar.pending`, affiché à l'arrivée sur l'Accueil, textes dans `PbMessages` partagés avec le code réel) : la condition (appli bloquée sans joker restant ; aucune appli surveillée) n'a pas été reproduite avec de vrais états pour ne pas écrire de jokers dans les statistiques. Pour Modifier l'accueil, j'ai retiré puis remis la tuile Série et l'anneau « Pompes semaine » (état vérifié identique : 3 pages inchangées) pour que les « + » existent.
- **Zone tactile du chip** (chip visible x 48-202, y 196-286 px ; zone 48 dp = y 169-313, 3 px = 1 dp) : à 1 dp (3 px) à l'intérieur de chaque bord → ouvre la Série J : haut (120, 172), bas (120, 310), gauche (51, 241), droite (199, 241) ; juste à l'extérieur → rien : haut (120, 166), bas (120, 316), gauche (45, 241), droite (206, 241). Procédure : premier plan vérifié avant chaque tap, aucune touche Retour, retour par la flèche ←.
- **Test unitaire** du libellé d'accessibilité : `HomeLogicTest.streakChipDescriptionAgreesInNumber` (0, 1, N jours), via `HomeLogic.streakChipDescription`.
- **Incident de test** (pas un crash : `adb logcat -b crash` vide) : mes `KEYCODE_BACK` envoyés depuis l'Accueil quittaient l'appli ; les taps suivants tombaient sur le lanceur. Règles ajoutées : premier plan vérifié avant chaque geste, jamais BACK ni HOME. **Effet de bord à connaître** : chaque `uiautomator dump` déconnecte puis reconnecte le service d'accessibilité de PushBlock (`onUnbind` / `onDestroy` / `onServiceConnected`, 1-2 s) ; je n'en fais plus.

## En attente

- **Faille commune série + objectif** : relever une limite en cours de journée peut annuler un échec dû à la limite. À traiter globalement.

## 9. Rapport sur les vraies données (avant la phase 2)

Source : `files/datastore/stats.preferences_pb` du téléphone, lecture seule (`run-as … cat`, rien d'écrit).

| Semaine du 26/10 | Données |
|---|---|
| Lun 26, mar 27, mer 28, jeu 29 | **aucune ligne de stats** (le fichier ne contient qu'un jour) |
| Ven 30 (aujourd'hui, epoch 20756) | 1 min d'Instagram (60 095 ms ; limite actuelle 2 h), **3 défis de blocage**, 70 pompes, **0 joker**, jour non figé |

- **Aucun jour de cette semaine n'a « raté » au sens de la règle** : lundi → jeudi n'ont pas de données (le code actuel les compte à tort comme ratés).
- **Aujourd'hui : raté, cause = 3 défis de blocage** (`challenges = 3`, règle de `dayValid`) ; pas de joker, Instagram à 1 min sur 2 h (coche verte dans la Série J). La cause ne dépend pas d'une limite modifiable.
- Explication de l'écran actuel : `done = 0` (lundi-jeudi sans données comptés ratés + aujourd'hui raté) → carte « Encore 7 jours » ; `reachable` : 0 + 2 + 1 = 3 < 7 → « plus atteignables ».
- Avec la règle validée : PREMIÈRE SEMAINE + jour raté (aujourd'hui) → **MANQUÉ**, « Objectif manqué : aujourd'hui, 3 défis de blocage ont été lancés. Nouvel essai lundi. » (l'état MANQUÉ prime sur PREMIÈRE SEMAINE).

## 10. Phase 2 — logique pure et tests (faite)

**Code**
- `home/HomeLogic.kt` : `DayFailure` (`AppOverLimit`, `TotalOverLimit`, `Emergencies`, `BlockChallenges`, `AppBlockedNow`) et `HomeLogic.failures(d, limites)` = **source unique** ; `dayValid = failures.isEmpty()` (même résultat qu'avant, test d'équivalence).
- `progress/WeekObjective.kt` : `WeekObjectives.build(stats, lundiCourant, aujourd'hui, limites, blockedNow)` → `WeekObjective` (7 `ObjectiveDay` : état `VALID` / `FAILED` / `TODAY` / `FUTURE` / `NO_DATA`, causes, alerte 80 %, `tappable`, `reason`) + `status` (`IN_PROGRESS`, `FIRST_WEEK`, `MISSED`, `REACHED`), `validatedCount`, `daysLeft`, `reachable`, `subtitle`, `headline`.
- Règles : après aujourd'hui = à venir ; avant le 1er jour de stats = sans données (**jamais raté**) ; aujourd'hui = jamais validé, raté dès qu'une cause existe (limites actuelles, ou appli bloquée) ; jour clos = `frozen.validated` et causes calculées avec **les limites figées de ce jour** ; jour clos sans ligne après le 1er jour de stats = validé (comme la série) ; le lundi, la semaine affichée est la précédente (résultat final) ; MANQUÉ prime sur PREMIÈRE SEMAINE.
- Corrigé : l'atteignabilité (`GoalCoaching.reachable`, double comptage d'aujourd'hui et jours sans données comptés ratés) est **supprimée** ; `WeekObjective.reachable` = EN COURS ou ATTEINT. `WeeklyGoals.underLimitsDays` supprimée ; `WeeklyGoals.compute` utilise `WeekObjectives.build` ; la carte de l'Accueil et la phrase de l'écran détail lisent déjà `subtitle` / `headline` (UI riche : phase 3).
- Décisions de texte à valider : semaine finie (le lundi) → « Manqué la semaine dernière », « … la semaine dernière. », « Nouvel essai aujourd'hui. », « Ta première semaine complète commence aujourd'hui… » ; dépassement arrondi à la minute supérieure (« +1min » même pour 30 s) ; pile à la limite → « Instagram limite atteinte » / « a atteint sa limite » ; 3 raisons ou plus : « a, b et c ».

**Tests** : 430 au total, tous verts. `WeekObjectiveTest` (23) : `inProgressCountsClosedValidDaysAndNeverToday`, `inProgressTextAgreesInNumber`, `todayWarnsAbove80PercentWithoutReachingTheLimit`, `missedByAClosedDayNamesTheDayAndTheReason`, `missedReasonsForJokerAndBlockChallenge`, `missedFirstFailedDayIsTheEarliestOne`, `todayAlreadyFailedMissesTheObjectiveImmediately`, `todayFailsWhenAnAppIsBlockedNowEvenIfStatsDoNotShowIt`, `multipleReasonsAreAllListed`, `appExactlyAtItsLimitIsFailedWithAnExplicitReason`, `oldLineWithoutPerAppDetailComparesTheTotalToTheSmallestLimit`, `daysWithoutDataAreNeverFailedAndMakeItTheFirstWeek`, `firstWeekTextAgreesAndZeroIsAllowed`, `missedTakesPrecedenceOverFirstWeek`, `realDataOfThisWeekIsMissedBecauseOfToday`, `thatSameWeekWithAnOkTodayWouldNotBeMissed`, `limitChangedMidWeekClosedDaysKeepTheirOwnLimit`, `frozenValidationBeatsTheCurrentLimit`, `sundayIsNeverValidatedBeforeMidnightThenMondayShowsTheFinishedWeek`, `reachedDuringTheCurrentWeekSaysThisWeekWhenNotFinishedWeek`, `finishedWeekMissedOnMondayKeepsItsResultAndInvitesANewTry`, `dayValidIsExactlyNoFailure`, `everyClosedDayStateMatchesTheStreakRule`. `WeeklyGoalsTest` et `GoalCoachingTest` adaptés (anciens tests `underLimitsDays` / `reachable` remplacés).

**Ce que la logique renvoie sur les vraies données (captures `docs/ref/objectifs/phase2_*_vraies_donnees.png`)** : lun 26, mar 27, mer 28, jeu 29 = `NO_DATA` (« Pas de données ») ; ven 30 = `FAILED`, cause « 3 défis de blocage » ; sam 31 et dim 1 = `FUTURE`. Statut `MISSED`, N = 0, sous-titre « Manqué cette semaine » (carte de l'Accueil, vérifiée sur le téléphone), phrase « Objectif manqué : aujourd'hui, 3 défis de blocage ont été lancés. Nouvel essai lundi. » (écran détail, vérifiée ; l'écran contient encore « Défis suggérés » et « Ta progression » : supprimés en phase 3).

## 11. Phase 3 — carte et écran détail (faite)

**Code**
- `ui/components/WeekObjectiveViews.kt` : `ObjectiveBars` (7 barres 12 × 38 dp, pas 17 dp ; validé #A8C7FA, raté #F28B82, aujourd'hui = contour 2 dp #333537 (jamais rempli avant minuit), à venir et sans données = #333537 ; lettres L M M J V S D optionnelles, disque #333537 sous la lettre du jour, même si le jour est déjà raté), `ObjectiveDayIcon` (coche verte / croix rouge / horloge ambre si > 80 % / **horloge grise #C6C6C6** en cours, anneau terne #333537 pour à venir et sans données ; `ConditionIcon` de la Série J réutilisé, nouvel état `ConditionState.PENDING`), `ObjectiveDayRow` (rangée 77,7 dp, coins 28 / 4 dp, écart 2 dp, fond #1E1F20).
- `GoalCard(letters)` : lit `WeeklyGoal.objective` (sous-titre et barres) ; sceau vert conservé pour ATTEINT ; `DayBars` et `WeeklyGoal.days` supprimés.
- `GoalDetailScreen` : « 7 jours sous tes limites » a son écran (`WeekObjectiveDetail` : ← + titre, carte avec lettres, phrase principale 18 sp comme l'ancien paragraphe, 7 rangées). Plus de « Défis suggérés » ni de « Ta progression » pour cet objectif ; les deux autres objectifs gardent leur écran. Code mort supprimé : branches `DAYS_UNDER_LIMITS` de `GoalCoaching` (texte de repli, `reachable`, unité de « Ta progression »), `HomeLogic.dayUnderLimits`, `WeeklyGoals.underLimitsDays`, `DayBars`.
- Tap sur un jour clos ou aujourd'hui → Série J de ce jour (décalage = aujourd'hui − jour) ; le retour ramène à l'écran de l'objectif (`progressOrigin` dans `MainActivity`). À venir et sans données : non cliquables (vérifié).
- Debug seulement : `progress/ObjectiveDebug.kt` (6 scénarios factices : en cours, première semaine, manqué un jour passé avec plusieurs raisons, manqué aujourd'hui, lundi semaine atteinte, lundi semaine manquée), bouton dans les Outils développeur, en mémoire. Les trois boutons d'essai des Outils développeur sont maintenant sous `if (BuildConfig.DEBUG)` (et l'écran est déjà inaccessible en release via `DEV_SCREENS`) ; la compilation release passe.

**Lettres sur la carte de l'Accueil : deux options (captures `p3_accueil_reel_A_avec_lettres.png` et `p3_accueil_reel_B_sans_lettres.png`)**
- **A, lettres sur la carte** : à ×1,3 la hauteur de la carte est **identique** (107,7 dp : colonne texte 63,7 dp contre 38 + 19 dp = 57 dp de barres et lettres). Mais à ×1,0 la colonne texte tombe à ≈ 43 dp et la carte grandirait d'≈ 14 dp : le résultat dépend d'une police agrandie.
- **B, lettres dans le détail seulement** (retenue, règle « ne dépend pas d'une police agrandie ») : la carte de l'Accueil garde sa hauteur à toute échelle. Passer à A = `letters = true` dans `GoalsSection` (une ligne).
- Aujourd'hui sans lettres : contour #333537 (la barre reste vide, distincte des jours à venir remplis).

**Mesures (captures du téléphone à ×1,3, 3 px = 1 dp, tolérance ± 5 %)**

| Mesure | Référence | PushBlock | Écart |
|---|---|---|---|
| Rangée : hauteur | 233 px (liste Progrès, 77,7 dp) | 233 px | 0 % |
| Rangée : écart | 6 px | 6 px | 0 % |
| Rangée : coins hauts de la 1re / autres | 84 px (28 dp) / 12 px (4 dp) | 84 px / 12 px | 0 % |
| Rangée : fond | #1E1F20 | #1E1F20 | 0 |
| Icône d'état : taille | 60 px (Série J) | 60 × 60 px (coche, croix, horloge) | 0 % |
| Icône : bord gauche | x = 121 (libellé des listes) | x = 120 | −0,8 % |
| Centre de l'icône → début du texte | 74,5 px (demi-cartes Série J) | 75,5 px | +1,3 % |
| Libellé : hauteur de capitale | 45-47 px (liste), 44-46 (titre Série J) | 44 px | −2 % à −6 % |
| Raison : hauteur de capitale | 36-39 px (statut Série J) | 36 px | −3 % |
| Carte : hauteur (Accueil, 1 ligne de sous-titre) | 107,7 dp (carte « 3 jours sans joker » actuelle) | 107,7 dp | 0 % |
| Barres : largeur / hauteur / pas | 36 / 114 / 51 px (ancienne carte) | 36 / 114 / 51 px | 0 % |
| Lettres : capitale | 34 px (jours du hub) | 34 px (11,3 sp) | 0 % |
| Disque du jour | 56-58 px (hub) | 57 px | ≈ 0 % |
| Rouge d'une barre / d'une croix | #F28B82 (`UsageRed`) | #F28B82 | 0 |

Points d'attention : (1) au premier essai, la raison était en 14 sp (cap. 42 px, + 13 % contre le statut de la Série J) et l'icône à 16 dp du texte (+ 10,7 %) : corrigés (12,3 sp, 13 dp) ; (2) le sous-titre « Manqué la semaine dernière » (lundi) passe sur deux lignes à ×1,3 dans la carte et la rend plus haute ce jour-là ; (3) « Première semaine · 1 validé » tient tout juste à côté des barres ; (4) à ×1,0 les rangées gardent leur hauteur minimale (77,7 dp, pas de dépendance à la taille de police).

**Captures** (`docs/ref/objectifs/`, vraies données puis données factices ; scénario factice remis sur « vraies données », Accueil vérifié identique à la capture réelle) : `p3_detail_reel.png`, `p3_accueil_reel_*.png`, `p3_{in_progress,first_week,missed_closed_day,missed_today,reached_monday,missed_monday}_{accueil,detail}.png`, `p3_tap_vendredi_serie_J.png`, `p3_retour_depuis_serie_J.png`, `p3_tap_lundi_serie_J_jour_passe.png`, `p3_retour_jour_passe.png`.

**Tests** : suite complète verte (430 + 1 : `rowLabelsAreWeekdayAndShortDate`) ; `GoalCoachingTest` adapté.
