# Plan Parcours — système d'XP, refonte de l'onglet, montée de niveau

Branche ui-5c, base db90ac5. Pas de commit. **Aucun code avant ta validation de ce plan.**
Mêmes interdits que `PLAN_progress.md` et `PLAN_objectifs.md` : pas de `font_scale` / `wm density` / `wm size`, pas d'écriture des réglages d'accessibilité par adb, pas d'appops, pas de `am force-stop` / kill de PushBlock, pas de `uiautomator dump`, jamais BACK ni HOME, pas de commit. Avant chaque tap adb : `dumpsys window | grep mCurrentFocus` doit montrer `com.pushblock.app.debug`, sinon je m'arrête. `am start` autorisé. Captures par `adb exec-out screencap` (1344×2992, 3 px = 1 dp). Si l'accessibilité se coupe : « réactive l'accessibilité ». Aucune estimation à l'œil : mesures par scripts dans `docs/ref/tools/`.

## État

- [x] Références ouvertes : `docs/ref/parcours/01-03`, `docs/ref/liftoff/01, 02, 04, 05` (la 03 n'a pas été rouverte ; le plan s'appuie sur la description de ta demande pour « LEVEL UP ! » seul sur fond assombri)
- [x] Ce plan — **validé** (réponses §8, 31/10/2026)
- [x] Phase 1 — moteur d'XP + tests — **codée, 470 tests au vert (dont 55 nouveaux), installée sur le téléphone ; en attente de ta validation** (bilan §2bis)
- [x] Phase 2a — Parcours : liste, chemin, nœuds, en-tête — **codée, 564 tests au vert ; captures JVM faites ; captures téléphone en attente (téléphone débranché au moment de la livraison)** (bilan §3.8)
- [x] Mini-phase 2a′ (faite avec la 2a) — ligne secondaire du détail de la Série et indication « Ne rapporte pas d'XP de jour validé » dans le choix des applis
- **Changement de conception (31/10/2026)** : les badges **quittent le chemin** et deviennent une **collection à paliers** séparée (§1ter). La phase 2a ci-dessus reste conservée (tracé, en-tête, police, animations, tests, textes de l'objectif 7 jours, mini-phase 2a′) ; seul le placement des badges sur le chemin et le nœud mystère sont repris. **Phases restructurées** :
- [x] Phase 2a″ — **faite : forme « arche » retenue, 567 tests au vert, installée, captures téléphone à ×1,3 dans `docs/ref/parcours/2a2_*.png`, en attente de ta validation** — corrections du chemin (§3ter) : plus de badge sur le chemin, nœud récompense (gemme ou arche, à choisir sur capture JVM), espacement resserré, anneau du niveau courant sans pointillé visible ; installation, captures téléphone à ×1,3, `measure_parcours.py`
- **Nouveau changement de conception (31/10/2026, « voie à rail », maquette D3 bleu)** : le **chemin en S, les nœuds cookie du chemin, l'arche et le dégradé de fond sont ABANDONNÉS** (la 2a″ ci-dessus reste faite mais ne sert plus que de source de pièces réutilisables, voir §3quater.7). Le moteur d'XP, les récompenses tous les 5 niveaux, les tests de logique et ce qui reste valable sont conservés.
- [x] **Phase 2a‴ — écran Parcours « voie à rail »** — **faite : 573 tests au vert, installée, captures du téléphone à ×1,3 dans `docs/ref/parcours/3q_0*.png`, mesurée, en attente de ta validation**, bilan §3quater.11 (§3quater) : **remplace la 2a″ côté écran** ; rail vertical, cartes tonales, repère de rang, huit rangs et leurs formes, en-tête à nom de rang, couleur d'XP « bleu Google »
- [x] Phase 2b — collection de badges à paliers (§1ter, §4) + feuille de détail enrichie des lignes (progression, XP, haptique, tremblement des lignes verrouillées) + puce « Badges · N / 23 » de l'en-tête branchée (**inchangée**) — **faite**
- [x] Phase 3 — badge de niveau de l'Accueil (§5) : forme du rang + barre d'XP bleue — **faite et validée** (voir PROJECT_STATE.md, UI-5c)
- [x] Phase 4 — montée de niveau — **faite et validée sur téléphone le 01/11/2026** (animation, défi réel, non-rejeu, vibrations, retour, TalkBack). Le §6 ci-dessous (cadeau animé, ligne récompense) est **remplacé** par `docs/PLAN_levelup.md`.
- [x] **Chantier Parcours terminé (phases 1 à 4).** XP du téléphone réinitialisée le 01/11/2026 (bouton « Réinitialiser l'XP » du panneau développeur) : XP 0, niveau 1 (0 / 25), rang Doomscroller sur l'Accueil et dans le Parcours, dernier niveau vu = 1, aucun écran de montée de niveau au retour sur l'Accueil. Captures ×1,3 : `docs/ref/levelup/captures/reset_accueil_x1_3.png` et `reset_parcours_x1_3.png`.

**Statut : 2a‴ faite et installée ; prochaine étape après ta validation : 2b (collection de badges à paliers, feuille de détail enrichie, puce « Badges »).**

## 0. Ce que montrent tes captures (lu, pas supposé)

Référence : `docs/ref/parcours/`, Pixel 8 Pro, ×1,3. État actuel, cause dans le code (voir mon état des lieux) :

| Capture | Constat | Cause |
|---|---|---|
| `01_niveau_courant` | « Niveau 3 / 170 / 250 / pompes » sur 3 lignes, « Niveau 4 / Débloque le / squat » sur 3 lignes ; les points du chemin passent sous « squat » | colonne de texte fixe `NODE_TEXT_WIDTH = 150.dp` (`JourneyScreen.kt:73,183`) ; texte posé dans le même couloir que le chemin qui part du nœud |
| `02_bas_valides` | nœuds validés sans libellé ; le bas du texte du niveau 3 (« pompes ») est collé sous « Tu avances bien cette semaine » | **pas de chevauchement réel** : la liste est coupée net sous le sous-titre (le bord du tracé est visible juste sous lui), mais sans marge ni fondu. Le contenu paraît faire partie de l'en-tête |
| `03_haut_a_venir` | nœud « 7 » coupé net sous l'en-tête | même coupure franche |

Correction de ce que je t'avais écrit (« non confirmé sans capture ») : la capture 02 le confirme, il n'y a pas de chevauchement, il y a une coupure sans séparation.

## 1. Système d'XP

### 1.1 Modèle : un journal, le reste est dérivé

Une entrée de journal = `XpEntry(key, day, atMs, source, amount, exercise?, reps)` :

| Champ | Rôle |
|---|---|
| `key` (TEXT, **clé primaire**) | clé d'idempotence ; une clé n'est créditée qu'une fois, quel que soit le nombre de recalculs |
| `day` | jour (epoch day) auquel l'XP appartient (« jour validé » du 30/10 crédité le 31/10 à 00:01 → `day` = 30/10) |
| `atMs` | instant du crédit (sert à dater l'atteinte d'un niveau) |
| `source` | `PUSHUPS_BLOCK`, `PUSHUPS_FREE`, `DAY_GOAL`, `DAY_VALID`, `WEEK_UNDER_LIMITS`, `BADGE` (et `SQUAT`, `KNEE_PUSHUP` : définis, jamais écrits) |
| `amount` | XP créditée (≥ 0 : **l'XP ne baisse jamais**, aucune entrée négative) |
| `exercise`, `reps` | répétitions de l'entrée (0 pour les bonus) : le total à vie de pompes des badges 100 / 500 / 1 000 en est dérivé |

Dérivés (jamais stockés) : XP totale = somme des `amount` ; niveau ; progression dans le niveau ; pompes à vie ; XP libre du jour ; date d'obtention de chaque niveau (premier `atMs` où le cumul franchit le seuil) ; badges obtenus (= entrées `source = BADGE`, donc leur date).

Clés, lisibles et reconstructibles depuis l'historique :

| Clé | Exemple | Quand |
|---|---|---|
| pompes (blocage ou libre) | `pushups:1730412345678` | à la réussite du défi ; l'horodatage est celui du `ChallengeEntry` (`StatsData.kt:9`) : même clé en direct et en reconstruction. **Pas de type dans la clé** (changement vs première version du plan) : le journal des défis ne dit pas s'ils étaient libres ou de blocage, la reconstruction ne pourrait donc pas retrouver la même clé ; le type est dans la colonne `source` |
| objectif pompes du jour | `day_goal:2026-10-31` | dès que les pompes du jour atteignent l'objectif en vigueur |
| jour validé | `day_valid:2026-10-30` | à la clôture du jour (voir 1.4) |
| objectif 7 jours | `week_under_limits:2026-10-26` (lundi) | semaine close avec 7 jours validés |
| badge | `badge:streak_7`, `badge:pushups_500`, `badge:first_free`, `badge:week_no_joker` | une fois |

### 1.2 Barème (constantes dans `xp/XpRules.kt`, une seule source)

> **Remplacé en partie par §1bis (31/10/2026)** : jour validé +30 (et non +15), bonus « journée complète » +20, objectif du jour seulement si le seuil vaut au moins 10 pompes, dégressif et plafond GLOBAUX (250 XP nettes/jour, atteint à 300 pompes) à la place du plafond « défi libre 200 XP ». Les valeurs du tableau ci-dessous sont celles d'avant ; §1bis fait foi.

| Règle | Valeur |
|---|---|
| 1 pompe (blocage ou libre) | 2 XP |
| 1 squat / 1 pompe sur les genoux | 1 XP chacun : constantes seules, exercices non implémentés (j'ajoute `KNEE_PUSHUP` à `Exercise`, sans détecteur ; je supprime `unlockLevel` et « Débloque le squat ») |
| objectif pompes du jour atteint | +20 |
| jour validé | +15 |
| objectif « 7 jours sous tes limites » | +75 |
| défi libre, par rang de la pompe dans la journée (pompes libres seulement) | 1–50 : 2 XP ; 51–100 : 1 XP ; au-delà : 0,5 XP ; **plafond 200 XP de défi libre par jour** (décision Q1) |
| défi de blocage | jamais dégressif ni plafonné |

Défi libre : cumul **en demi-XP entiers sur la journée**. `H(n)` = demi-XP des `n` premières pompes libres du jour (4 par pompe de 1 à 50, 2 de 51 à 100, 1 au-delà). L'XP cumulée du jour après un défi = `min(⌊H(n) / 2⌋, 200)` (arrondi inférieur à l'écriture) ; l'entrée du défi = cette valeur − l'XP libre déjà créditée ce jour (somme des `amount` des entrées `PUSHUPS_FREE` du jour). `n` = somme des `reps` des entrées `PUSHUPS_FREE` du jour + les pompes du défi. Pas de flottant, pas de perte d'arrondi cumulée (l'arrondi porte sur le cumul, jamais sur chaque défi).

**Arithmétique du plafond** : 100 pompes = 150 XP, il reste 50 XP à 0,5 XP la pompe = 100 pompes de plus. Le plafond de 200 XP est donc atteint à **200 pompes libres**, pas 300 (300 correspondrait à un plafond de 250 XP). La constante retenue est celle de la règle : 200 XP (`XpRules.FREE_DAILY_CAP_XP`) ; c'est modifiable en une ligne.

### 1.3 Courbe

`xpForLevel(n) = 12,5 × n × (n − 1)` (entier car n(n−1) est pair) ; passer de n à n+1 coûte `25 × n`. Niveau depuis l'XP : `n = ⌊(1 + √(1 + 0,32 × xp)) / 2⌋`, corrigé par une boucle de garde pour éviter toute erreur d'arrondi flottant à la frontière (testée). Valeurs de contrôle : 1 → 0, 2 → 25, 3 → 75, 4 → 150, 5 → 250, 10 → 1 125, 20 → 4 750, 30 → 10 875, 40 → 19 500, 50 → 30 625. La formule continue au-delà de 50.

### 1.4 Moteur (`xp/XpEngine.kt`, pur, sans Android)

Fonctions pures qui prennent l'état (journal, stats, réglages) et renvoient les entrées à créditer ; le dépôt (`XpRepository`) les insère avec `INSERT OR IGNORE` (clé primaire), donc **rejouer un calcul ne crédite jamais deux fois**.

- `onChallengeSucceeded(source, reps, atMs, day)` : crédite les pompes (dégressif pour le libre), puis réévalue objectif du jour et badges.
- `onDayGoal(pushUpsToday, dailyGoal, goalAtDayStart, day)` : `day_goal:<jour>`. Seuil = **le plus haut entre l'objectif en début de journée et l'objectif actuel** (baisser l'objectif en cours de journée ne donne pas les +20 ; le relever est pris en compte). Même règle d'atteinte que `HomeLogic.goalReached` (`HomeLogic.kt:194`) : pompes du jour > 0 et ≥ seuil. L'objectif de début de journée est mémorisé (DataStore, clé par jour) à la première évaluation du jour. Les pompes comptées sont celles de blocage ET libres (`DayStats.pushUps`).
- `catchUp(stats, today)` : **rattrapage** appelé à l'ouverture de l'appli, à chaque clôture de jour (`UsageTracker.freezePastDays`, `UsageTracker.kt:136`) et quand les stats changent (`MainShell.kt:98`). Pour chaque jour de `xpStartDay` à `today − 1` dont la ligne de stats est **figée** (`frozen != null`, `StatsData.kt:15`) et `frozen.validated` : `day_valid:<jour>`. Pour chaque semaine close dont le lundi ≥ `xpStartDay` et où `WeekObjectives.build` compte 7 jours validés : `week_under_limits:<lundi>`. Fonctionne donc si l'appli n'a pas tourné pendant des jours.
- `evaluateBadges(...)` : voir 1.6.
- Règle du jour validé = celle de la série, source unique `HomeLogic.underLimits` / `dayValid` (`HomeLogic.kt:126-133`). Conséquence à garder en tête : un jour avec un défi de blocage ou un joker n'est jamais validé (`failures`, `HomeLogic.kt:139`), donc ne rapporte pas les +15.
- Badge → XP : une entrée `badge:*` ; elle peut faire franchir un niveau, jamais l'inverse. Les conditions des badges ne dépendent pas de l'XP, donc pas d'effet en cascade.

### 1.5 Stockage : DataStore ou Room pour le journal

| | DataStore Preferences (déjà dans le projet) | Room |
|---|---|---|
| Taille | une chaîne unique **réécrite en entier** à chaque modification. Volume estimé : ~5 entrées/jour (pompes, objectif, jour validé, défis) ≈ 1 800/an ≈ 18 000 sur 10 ans × ~70 octets ≈ 1,3 Mo réécrits à chaque défi et chargés en mémoire | une ligne par entrée ; insertion O(1) ; 18 000 lignes ≈ 1 Mo sur disque, jamais relu en entier |
| Idempotence | à faire à la main (ensemble de clés en mémoire + écriture atomique) | **contrainte `PRIMARY KEY` + `INSERT OR IGNORE`** : garantie par la base, y compris si deux chemins (service, UI) créditent la même clé |
| Requêtes | tout recalculer en mémoire | `SUM(amount)`, `SUM(reps) WHERE exercise = …`, somme du jour, `ORDER BY atMs` : une requête chacune, exposées en `Flow` |
| Migration vers Room prévue en V1 | **à refaire** (copier le journal d'un moteur à l'autre) | nul : le journal est déjà dans la bonne base |
| Coût | aucun | ajoute `room-runtime`, `room-ktx`, `room-compiler` (KSP) ; **KSP n'existe pas encore dans ce projet** ; PC de 7 Go de RAM : build plus lourd ; je dois vérifier qu'une version de KSP existe pour Kotlin 2.3.20 (`gradle/libs.versions.toml:13`) |
| Tests | trivial en JVM | le DAO se teste mal en JVM pur ; `connectedAndroidTest` est exclu (il relance le processus de l'appli, interdit par tes règles). Pistes : Robolectric, ou pilote `sqlite-bundled` ; à valider par un spike au début de la phase 1 |

**Recommandation : Room**, pour le journal seulement (une table `xp_entries`, schéma exporté), derrière une interface `XpLedgerStore`. Le moteur est testé en JVM sur une implémentation en mémoire de cette interface ; le DAO a quelques tests dédiés. **Repli** si le spike échoue (pas de KSP compatible, ou impossible de tester le DAO) : une implémentation DataStore de la même interface, sans toucher au moteur ni à l'UI. Les petites valeurs (dernier niveau vu, animations déjà jouées, récompenses accordées) restent dans le DataStore `journey` existant (nouvelles clés).

### 1.6 Badges (8) et placement sur le chemin

> **Remplacé par §1ter (31/10/2026)** : les 8 badges et leur placement sur le chemin disparaissent au profit d'une collection de 6 familles à paliers (23 paliers). Le tableau ci-dessous est l'ancien modèle.

| Badge | Condition | XP | Couleur | `id` |
|---|---|---|---|---|
| Premier défi libre | 1 défi libre réussi | +25 | teal | `first_free` |
| 100 pompes | 100 pompes à vie (dérivé du journal) | +25 | teal | `pushups_100` |
| 500 pompes | idem | +75 | teal | `pushups_500` |
| 1 000 pompes | idem | +150 | teal | `pushups_1000` |
| Série de 7 jours | série (`HomeLogic.streak`) ≥ 7 | +50 | orange | `streak_7` |
| Série de 30 jours | ≥ 30 | +200 | orange | `streak_30` |
| Série de 100 jours | ≥ 100 | +500 | orange | `streak_100` |
| Semaine sans joker | 7 jours d'affilée sans joker (`Journey.daysWithoutJoker`) | +75 | orange | `week_no_joker` |

Disparaissent : Série de 3 jours. Les anciens badges et leurs dates sont abandonnés.

Placement **provisoire** (entre deux niveaux, d'après un profil d'usage type), à confirmer par `docs/ref/tools/simulate_xp.py` (phase 1) qui calcule, pour 3 profils (léger, moyen, assidu), le jour et le niveau où chaque badge tombe, et le temps pour atteindre les niveaux 10 / 20 / 50. Je ne fixe pas ces positions à l'œil : le tableau ci-dessous est l'hypothèse de départ.

| Entre les niveaux | Badge(s) |
|---|---|
| 1 → 2 | Premier défi libre |
| 4 → 5 | 100 pompes (200 XP de pompes seules) |
| 6 → 7 | Semaine sans joker, Série de 7 jours |
| 9 → 10 | 500 pompes (1 000 XP de pompes seules) |
| 13 → 14 | 1 000 pompes (2 000 XP de pompes seules) |
| 15 → 16 | Série de 30 jours |
| 26 → 27 | Série de 100 jours |

Les badges d'historique (séries, sans joker) ne comptent que les jours ≥ `xpStartDay` (départ propre, Q3).

### 1.7 Récompenses de niveau

Table `xp/LevelRewards.kt` : `Reward(id, level, implemented)`. Aucune n'est implémentée → tous les nœuds récompense sont des **nœuds mystère** (« ? », aucun texte de récompense). Quand une récompense est codée, son nœud se révèle ; au prochain démarrage, tout niveau déjà dépassé la reçoit **rétroactivement** (ensemble `rewardsGranted` dans le DataStore ; accord idempotent par id). Niveaux porteurs d'une récompense : 5, 10, 15, … 50 (10 nœuds), les niveaux 10 / 20 / 30 / 40 / 50 étant réservés à la Réparation de série (chantier séparé) — **Q2**.

### 1.8 Migration

- Premier lancement de la nouvelle version : les clés `lifetime`, `free_challenges`, `level_dates`, `badge_dates`, `pending`, `badges_seeded` du DataStore `journey` sont supprimées ; `xpStartDay = aujourd'hui` est enregistré ; le journal est vide → niveau 1, 0 XP.
- Reconstruction future : `XpRebuild.fromHistory(stats, fromDay)` (pur, écrit dans la phase 1 et testé) produit, depuis `DayStats` (`challengeLog` pour les pompes, `frozen` pour jours validés et objectifs), **les mêmes clés** que le direct. Le rejouer sur un journal vivant est donc idempotent. Limite connue : `StatsData.KEEP_DAYS = 400` (`StatsData.kt:158`), la reconstruction ne remonte pas plus loin.
- Code supprimé ou remplacé : `JourneyRepository`, `JourneyState`, `Journey.*`, `JourneyLevels`, `Celebration`, `JourneyPath` actuel, `Exercise.unlockLevel` / `unlockLine`.

## 1bis. Barème mis à jour et Anti-triche (31/10/2026)

### A. Barème (fait foi)

| Règle | Valeur |
|---|---|
| Pompe / squat / pompe sur les genoux (XP brute) | 2 / 1 / 1 |
| Dégressif **global** de la journée (blocage ET libres, tous exercices), sur l'XP brute | 0–100 à 100 %, 100–200 à 50 %, au-delà 25 % ; cumul en quarts d'XP, arrondi inférieur |
| Plafond | **250 XP nettes par jour** (pompes seules : 2 XP jusqu'à 50, 1 XP jusqu'à 100, 0,5 XP au-delà ; plafond à 300 pompes) |
| Objectif de pompes du jour | +20, seulement si le seuil retenu (max(début de journée, actuel)) vaut **au moins 10 pompes** |
| Jour validé (jour clos) | **+30** (`day_valid:<date>`) |
| Journée complète | **+20** (`day_complete:<date>`) : même jour clos validé ET objectif de pompes du jour atteint (`day_goal` crédité ce jour-là) |
| Objectif « 7 jours sous tes limites » | +75 (`week_under_limits:<lundi>`), voir C |
| Badges | inchangés (§1.6) |

Écran de fin : « XP réduite après 50 pompes » (palier) et « Plafond du jour atteint » valent pour tous les défis (blocage compris), et s'affichent dès que l'XP du défi est inférieure à la valeur brute.

### B. Anti-triche

**Applis éligibles (5).** `ApplicationInfo.category` ∈ SOCIAL, VIDEO, GAME, NEWS, IMAGE ; catégorie inconnue ou autre = non éligible ; aucun plafond sur la valeur des limites (`xp/AppEligibility.kt`, pur ; la catégorie vient du PackageManager). La liste des applis surveillées éligibles est **figée avec le jour** (`FrozenDay.eligibleApps`, nouveau champ de la ligne de stats, anciennes lignes = inconnu = non éligible). Récompenses liées aux limites : jour validé, journée complète, objectif 7 jours, badges de série et « semaine sans joker » ; elles exigent au moins une appli éligible ce jour-là (badges : aujourd'hui). Les pompes, l'objectif de pompes, les badges de pompes et « Premier défi libre » ne dépendent pas des limites. Instagram est bien « catégorie 4 (éligible) » sur le téléphone (panneau debug : chaque appli affiche sa catégorie).

**Limite retenue d'une journée (6).** Par appli, la plus basse entre la limite en vigueur au début de la journée et la limite actuelle ; une appli retirée en cours de journée garde sa limite de début, une appli ajoutée garde sa limite actuelle. **Une seule fonction de vérité** : `DayLimits.effective` (pure) et `DayLimitsRepository` (limites de début mémorisées avec leur jour, DataStore « day_limits », enregistrées au premier passage du jour **après** le minuit, donc les assouplissements en attente valent pour toute la journée). Elle alimente `UsageTracker.effectiveThresholds`, utilisé par : la série (Accueil), l'objectif 7 jours (Accueil, détail, journal d'XP), les écrans Progrès (hub et détail), l'XP, et la clôture des jours (`frozen.appLimits` et `frozen.validated`). Les limites affichées et le blocage restent les limites actuelles. Tests : relever une limite en journée n'annule plus un échec (série, objectif 7 jours, validité du jour, clôture du jour) ; l'abaisser s'applique tout de suite ; appli retirée / ajoutée.

**Horloge (7).** `xp/XpClock.kt` : le plus récent instant vu est mémorisé (DataStore) ; si l'horloge recule de plus de **10 minutes** (tolérance proposée : assez large pour les corrections réseau, assez courte pour qu'un recul d'une heure ne passe pas), plus aucune XP n'est créditée (défi, objectif, jour, badge) jusqu'à ce que l'horloge rattrape ce repère moins la tolérance. Toute donnée datée dans le futur (au-delà de la tolérance) est ignorée : défi daté après maintenant, jours de stats après aujourd'hui (rattrapage), défis futurs de la reconstruction. Tests : recul franc, petit recul, reprise, survie à un redémarrage, données futures.
*Limite connue (non traitée) — à faire avant tout classement entre utilisateurs* : une avance d'horloge (jour suivant) clôt le jour en cours plus tôt et lui fait rapporter ses +30 ; elle ne rapporte au plus qu'un jour par saut, et fait monter le repère (le retour en arrière est ensuite bloqué). Piste si besoin : comparer l'horloge murale à `elapsedRealtime` depuis le dernier instant vu et ne figer un jour que si l'écart est inférieur à la tolérance (même principe que le « vrai minuit » du minuteur).

**Écarts visibles et indications (proposés, non codés).**
- *Série qui avance sans XP* : la série de l'Accueil et de Progrès ne change pas. Elle peut avancer sans XP si aucune appli surveillée n'est éligible. Proposition : sous la série, dans la feuille de détail de la série (Progrès), une ligne secondaire « Aucune appli surveillée ne rapporte d'XP de jour validé » seulement dans ce cas, jamais sur l'Accueil.
- *Choix des applis à surveiller* : pas de message moralisateur. Indication discrète proposée sous le nom d'une appli non éligible, en texte secondaire : « Ne rapporte pas d'XP de jour validé ».

### C. Objectif « 7 jours sous tes limites »

Une seule fonction de vérité, `WeekObjectives.build` / `WeekObjective.status` : utilisée par l'Accueil, le détail et le journal d'XP (`XpEngine.catchUp`).
- Un jour sans ligne de stats est `NO_DATA` : il ne fait pas échouer la semaine et ne compte pas (ni bonus de jour).
- **ATTEINT** : semaine close, aucune défaillance, au moins 5 jours validés. Les +75 sont crédités dans ce cas seulement (et si au moins 5 de ces jours avaient une appli éligible).
- **PAS ASSEZ DE DONNÉES** (nouveau) : semaine close, aucune défaillance, moins de 5 jours validés.
- MANQUÉ : au moins un jour raté. EN COURS : sinon. L'ancien état « première semaine » disparaît.
- `reachable` : encore atteignable = ATTEINT, ou en cours avec jours validés + jours restants ≥ 5.

Textes (à valider ; une ligne à ×1,3 si ≤ 20 caractères, longueur de « Manqué cette semaine » qui tient aujourd'hui sur une ligne) :

| État | Sous-titre de carte (actuel → proposé) | Phrase du détail (proposée) |
|---|---|---|
| En cours | « 3 sur 7 · encore 4 jours » → **« 3 jours sur 7 »** (validé) | « 3 jours validés. Reste sous tes limites jusqu'à dimanche pour l'atteindre. » |
| Atteint (semaine en cours, théorique) | « Atteint » (7) → inchangé | « Bravo, aucune limite dépassée cette semaine (6 jours validés). » |
| Atteint, vu le lundi | « Atteint » → **« Semaine réussie »** (validé) | « Bravo, aucune limite dépassée la semaine dernière (6 jours validés). » |
| Manqué | « Manqué cette semaine » (20) → inchangé | « Objectif manqué : jeudi, Instagram a dépassé sa limite. Nouvel essai lundi. » |
| Manqué, vu le lundi | « Manqué la semaine dernière » (2 lignes) → **« Semaine manquée »** (validé) | « Objectif manqué : mardi, un joker a été utilisé. Nouvel essai aujourd'hui. » |
| Pas assez de données | — → **« Pas assez de données »** (20) | « Pas assez de jours avec des données pour valider la semaine : 4 sur 5 au minimum. Nouvel essai aujourd'hui. » |

Ces textes sont dans `WeekObjective.subtitle` / `headline` (un seul endroit) ; le scénario debug « Lundi : semaine finie, pas assez de données » permet de les voir sur le téléphone.

### D. Retour visible des badges

`XpRepository.pendingBadges` (file persistée) ; `MainShell` montre, une par une, la `PbSnackbar` « Badge … · +N XP » (`PbSnackbarState.showAndAwait`, sans retirer la précédente) quand l'écran est au premier plan (cycle de vie RESUMED) ; un badge crédité hors de l'appli (écran de blocage, minuit) s'affiche à la prochaine ouverture ; la file survit au redémarrage du processus. Vérifié sur le téléphone : « Badge 100 pompes · +25 XP » sur une ligne à ×1,3.

## 1ter. Collection de badges à paliers (changement de conception, 31/10/2026)

### Familles, seuils, XP (fait foi ; remplacent les 8 anciens badges)

| Famille (couleur) | Compteur | Paliers (seuil → XP) | Liée aux limites |
|---|---|---|---|
| Pompes (teal) | pompes à vie (blocage + libres) | 100 → 25 · 500 → 75 · 1 000 → 150 · 5 000 → 300 · 10 000 → 500 | non |
| Série (orange) | jours d'affilée sous les limites | 7 → 50 · 30 → 200 · 100 → 500 · 365 → 1 000 | oui |
| Semaines réussies (orange) | cumul des semaines où l'objectif 7 jours est ATTEINT | 1 → 50 · 4 → 100 · 12 → 200 · 26 → 400 | oui |
| Sans joker (orange) | cumul des semaines entières sans joker | 1 → 75 · 4 → 150 · 12 → 300 | oui |
| Journées complètes (orange) | cumul des journées complètes (+20) | 7 → 50 · 30 → 150 · 100 → 400 | oui |
| Défis libres (teal) | nombre de défis libres réussis | 1 → 25 · 10 → 50 · 50 → 150 · 200 → 300 | non |

6 familles, **23 paliers**. Palier débloqué **une seule fois**, daté, idempotent. L'anti-triche (§1bis-B) s'applique aux familles liées aux limites. Les anciens badges du téléphone sont des données de test : **pas de migration** (leurs entrées `badge:first_free`, `badge:pushups_100`… restent dans le journal et dans le total d'XP, mais ne sont plus lues comme des badges ; le bouton debug « Réinitialiser l'XP » remet le journal à zéro).

### Modèle (une famille = une déclaration)

- `xp/BadgeFamilies.kt` : `BadgeFamily(id, nom, famille de couleur, liée aux limites, paliers = [(seuil, XP)], compteur(view, contexte))`. **Ajouter une famille plus tard (Squats, Variantes…) = une déclaration** de ce type (+ son compteur) ; le moteur, l'écran, la snackbar et TalkBack lisent la liste.
- Clé du journal : `badge:<famille>:<n>` (n = rang du palier, 1-based), source `BADGE`, montant = XP du palier.
- Compteurs, tous **dérivés du journal** sauf la série (calculée sur les stats comme aujourd'hui) :
  - Pompes : somme des répétitions de pompes (inchangé) ;
  - Série : `HomeLogic.streak` avec les limites retenues, jours ≥ jour de départ, appli éligible requise (inchangé) ;
  - Semaines réussies : nombre d'entrées `week_under_limits:*` (le +75 de l'objectif ATTEINT, déjà soumis à l'éligibilité) ;
  - Journées complètes : nombre d'entrées `day_complete:*` ;
  - Défis libres : nombre d'entrées de pompes libres ;
  - **Sans joker** : nouveau marqueur de journal sans XP `week_no_joker:<lundi>` (source `WEEK_NO_JOKER`, montant 0), crédité par le rattrapage pour chaque semaine Lun–Dim **close**, sans aucun joker, avec au moins 5 jours de données dont au moins 5 éligibles, lundi ≥ jour de départ ; le compteur = leur nombre. Les marqueurs (et non un recalcul sur les stats) pour que le cumul survive aux 400 jours de stats conservées.
- `XpState` : `badgeDays` devient `tierDays: Map<(famille, n), jour>` ; `BadgeProgress(famille, paliers obtenus, compteur, seuil du palier suivant)` ; total de paliers = 23. Les clés `badge:*` inconnues (anciens badges) sont ignorées par la lecture.
- Snackbar à l'obtention : « Badge Pompes II · +75 XP » (chiffre romain = rang du palier ; la file persistée existante porte désormais des paliers) ; plusieurs paliers d'un coup = une snackbar chacun.
- TalkBack (une tuile = un élément) : « Pompes, palier 2 sur 5, 340 sur 500 pour le palier 3 » ; aucun palier : « Pompes, aucun palier sur 5, 40 sur 100 pour le palier 1 » ; famille complète : « Pompes, palier 5 sur 5, complet ».

### Écran « Badges » (phase 2b)

- Ouvert par l'entrée **« Badges · N / 23 »** de l'en-tête du Parcours (zone tactile 48 dp ; N = paliers obtenus). `Screen.BADGES` plein écran (même mécanisme que `GOAL_DETAIL`, retour = onglet Parcours).
- **Grille de 3 colonnes**, une tuile par famille : trèfle 4 lobes (couleur de la métrique si au moins un palier obtenu, gris sinon), **chiffre romain du plus haut palier obtenu** dans le trèfle (vide si aucun), **rangée de points** (un par palier, remplis = obtenus), nom sous la tuile. 6 familles = 2 rangées.
- Rien ne se coupe à ×1,5 et ×2,0 : le nom passe sur 2 lignes, et si le plus long mot ne tient plus dans une colonne la grille passe à **2 colonnes** (règle testée en JVM aux 4 échelles : aucun libellé tronqué, aucun débordement).
- Tap : `PbSheet` avec la liste des paliers de la famille (rang romain, seuil, « +XP », date d'obtention, ou progression « 340 / 500 » sur le prochain palier, « à venir » sur les suivants).

## 2bis. Bilan de la phase 1 (31/10/2026)

**Spike** : KSP 2.3.13 + Room 2.8.5 compilent avec Kotlin 2.3.20 et AGP 9.0.1 (schéma exporté dans `app/schemas/`). Robolectric 4.17 fonctionne pour le DAO (Room en mémoire) et le dépôt (DataStore réel) en JVM, **à condition d'utiliser `@Config(sdk = [35])`** : le SDK 36 de Robolectric exige Java 21, le projet est en Java 17. Roborazzi (captures de la phase 2) partira donc aussi sur le SDK 35. Pas de repli DataStore nécessaire.

**Écarts avec le plan initial** (tous dans le sens de la simplicité ou de la cohérence avec tes décisions) :
- Journal chargé une fois en mémoire (liste), état dérivé recalculé à chaque crédit ; Room sert à la durabilité et à l'idempotence (clé primaire), pas aux requêtes de l'UI. Les écritures Room sont asynchrones (file d'un seul fil).
- Clé des pompes sans type (voir §1.1).
- **Objectif « 7 jours » du journal** : sept jours avec **chacun** une ligne de stats figée et validée (pas `WeekObjectives`, qui compte un jour sans ligne comme validé). Cohérent avec « jour sans ligne : pas de +15 ». Conséquence : l'Accueil peut afficher « Objectif atteint » pour une semaine sans données alors que le journal ne donne pas les +75 ; cas rare (appli jamais ouverte de la semaine).
- Objectif du jour calculé sur les pompes **du journal** (départ propre : les pompes faites le jour de la migration avant le passage à la nouvelle version ne comptent pas).
- `XpGain` (XP du défi + raison de réduction « palier » / « plafond ») exposé par `XpRepository.lastGain` pour l'écran de fin.
- `Exercise.unlockLevel` / `unlockLine`, `Journey*`, `Badge`, `Celebration`, `CelebrationHost`, `JourneyLevels` supprimés ; `LevelProgress` conservé (même forme, niveau = niveau **atteint**).
- Écran Parcours : adapté a minima (niveau atteint, XP, nouveaux badges) en attendant la phase 2a ; il garde son ancienne mise en page et ses défauts (libellés cassés, coupure sous l'en-tête). Plus de feuille de montée de niveau avant la phase 4.

**Placement des badges** (`simulate_xp.py`, 400 jours, hypothèses des profils dans le script) : voir le tableau du compte rendu ; positions provisoires dans `JourneyPath.kt` (Premier défi libre après le niveau 1, 100 pompes après 5, Semaine sans joker après 7, Série de 7 après 10, 500 pompes après 11, 1 000 pompes après 15, Série de 30 après 20, Série de 100 après 36). **À valider avant la phase 2a.**

## 2. Phase 1 — moteur d'XP + tests (plan initial)

Fichiers (nouveau package `com.pushblock.app.xp`) : `XpRules.kt`, `XpCurve.kt`, `XpEntry.kt`, `XpLedgerStore.kt` (interface + `InMemoryLedger`), `RoomXpLedger.kt` (+ `XpDatabase`, `XpDao`), `XpEngine.kt`, `XpBadges.kt`, `LevelRewards.kt`, `XpRebuild.kt`, `XpRepository.kt` (`StateFlow<XpState>` dérivé), `XpState.kt`. Build : `libs.versions.toml`, `app/build.gradle.kts` (KSP, Room).

Branchements (remplacements 1 pour 1, UI minimale pour que l'appli compile et reste lisible, la vraie UI vient ensuite) :
- `UsageTracker.kt:124,142-153,200-230` : `recordJourney` → `XpEngine`, `evaluateJourney` → `catchUp`.
- `HomeViewModel.kt:127-136` et tuile Niveau de l'Accueil (« X / Y XP »).
- `FreeChallengeFlow.kt:199-222` (écran de fin : « +N XP » et barre d'XP ; il affiche aussi l'XP réellement obtenue, utile quand elle est dégressive).
- `CelebrationHost.kt` : désactivé jusqu'à la phase 4.
- `JourneyScreen.kt` : adapté a minima (niveau, XP) en attendant la phase 2a.
- `UsageDebugPanel.kt` + outils développeur : « Ajouter N XP », « Réinitialiser l'XP », « Débloquer le prochain badge », « Rejouer les animations du Parcours », « Simuler une montée de niveau ».
- `JourneyTest.kt` : réécrit.

Vérification :
1. Tests unitaires (JVM, `./gradlew testDebugUnitTest --max-workers=2`). Cas : valeurs de la courbe et leurs frontières (24/25 XP, etc.) ; inverse niveau ↔ XP ; dégressif (1–50, 51–100, défi à cheval sur un palier, deux défis le même jour, plafond atteint en cours de défi, jour suivant remis à zéro) ; blocage non plafonné ; **idempotence** (même clé ×2, recalcul complet ×3, deux appels concurrents) ; objectif du jour (une fois, objectif modifié) ; rattrapage (jours sautés, appli fermée 5 jours, semaine close, lundi) ; jours sans ligne de stats ; l'XP ne baisse jamais (joker, jour raté) ; badges (une fois, XP créditée une fois, pompes à vie dérivées du journal) ; migration (anciennes clés effacées, départ à 0) ; `XpRebuild` produit les mêmes clés que le direct ; récompense rétroactive ; franchissement de plusieurs niveaux en un crédit.
2. Spike Room : appli qui compile, tests DAO verts (ou repli DataStore décidé et noté).
3. `simulate_xp.py` : tableau profils × (badges, niveaux 10 / 20 / 50) joint au compte rendu ; je te le montre avant de figer le placement des badges.
4. Sur le téléphone : outils développeur (ajout d'XP, défi libre réel de 10 pompes) ; captures : tuile Niveau de l'Accueil, écran de fin du défi libre, Parcours provisoire.
Arrêt à la fin de la phase, tableau « Référence / PushBlock / écart » non applicable ici (pas de référence visuelle).

## 3. Phase 2a — Parcours : liste, chemin, nœuds, en-tête

> **Remplacé côté écran par §3quater (31/10/2026, « voie à rail »)** : le chemin en S, les nœuds cookie et l'en-tête décrits dans §3 et §3ter sont abandonnés ; ils restent ici comme historique et comme source des pièces réutilisées (liste en §3quater.7).

Fichiers : `JourneyScreen.kt` (réécrit), `ui/components/JourneyNodes.kt` (réécrit), nouveau `journey/ParcoursItems.kt` (liste d'items, pure), `ParcoursPath.kt` (géométrie du chemin, pure), `ui/theme/Color.kt` (tokens), `ui/theme/Theme.kt`/`PbDims` (dimensions), `Type.kt` (styles Parcours), `MainShell.kt` (aucun changement attendu), `docs/DESIGN.md`.

### 3.1 Liste

- `LazyColumn(reverseLayout = true)` : item 0 = niveau 1 en bas. Items : 50 niveaux, 8 badges, 10 nœuds mystère = **68 lignes**, composées à la demande.
- Plus de `Box` de hauteur fixe ni de `offset` absolu : chaque ligne a sa hauteur **déduite de son contenu** (`heightIn(min = …)`), donc le libellé (jusqu'à 2 lignes) fait grandir la ligne à ×1,3.
- Ouverture centrée sur le niveau courant : `LazyListState` + `scrollToItem` puis correction par `scrollBy` à partir des dimensions réelles de l'item (`layoutInfo`), pas d'un calcul à priori. Refait **si la hauteur visible ou l'échelle de police change et que tu n'as pas encore fait défiler** ; jamais après un défilement manuel.
- Niveau courant = niveau atteint (convention Liftoff : « Niveau 3 », barre vers le 4). **Changement de convention par rapport à aujourd'hui** (où « niveau 3 » = celui qu'on vise) : le niveau 1 est le niveau de départ (0 XP), donc plus de « Niveau 1 réussi » à 0 XP.

### 3.2 Chemin

- Chaque ligne dessine **son morceau** en `drawBehind` : moitié basse (du bord bas de la ligne au centre du nœud) et moitié haute (centre du nœud au bord haut). Abscisses connues par l'indice (alternance gauche / droite, comme aujourd'hui) ; la jonction entre deux lignes est au milieu (x) des deux nœuds avec une **pente de raccord constante**, la même des deux côtés, ce qui assure la continuité même si les deux lignes n'ont pas la même hauteur. Pas de dépendance à la hauteur du voisin.
- Plein teal `#43DCD0` jusqu'au nœud courant, pointillé `#333537` (déjà `PbColors.Track`) au-delà. Pas de dégradé, pas de branche.
- Risque noté : la phase des pointillés repart à chaque ligne ; je mesure sur capture que le rythme des points reste régulier à la jonction, sinon je cale la phase sur la position de la ligne.
- Dernier nœud (niveau 50) : le chemin s'arrête (pas de pointillé vers le vide) — **Q8**.

### 3.3 Nœuds

| Type | Forme | Verrouillé / à venir | Obtenu | Courant |
|---|---|---|---|---|
| Niveau | cookie 9 lobes (existant, `JourneyCookie`) | gris `#2A3433`, numéro gris | teal `#43DCD0` / bord `#00867D`, numéro sombre | cookie teal + **anneau de progression d'XP** (piste grise, arc teal, départ en haut, sens horaire) |
| Badge | trèfle 4 lobes (existant, `JourneyClover`) | gris + icône grise | couleur de la métrique (orange `#FFAD5C` / `#BE5B00` pour séries et sans joker, teal `#43DCD0` / `#00867D` pour pompes et défi libre) + icône sombre | — |
| Mystère | cercle avec « ? » | gris | « ? » teal (le nœud se révélera quand la récompense existera) | — |

Le sceau 12 pétales n'est pas utilisé. Relief de 6 dp conservé. Ces deux paires de couleurs et `#333537` deviennent des tokens `PbColors` (`ParcoursTeal`, `ParcoursTealEdge`, `SerieOrange`, `SerieOrangeEdge`, `ParcoursLocked`, …) ; les anciens tokens `Journey*` inutilisés sont supprimés. Les couleurs bleu (défi libre) et vert (sans joker) disparaissent. **Aucun littéral de couleur ni de dimension dans l'écran** : constantes dans `PbDims` / `PbColors`.

Tailles : exprimées en dp de base **multipliées par l'échelle de police** (via `sp.toDp()`), plafonnées, pour que le chiffre dans le nœud ne déborde jamais ; rien ne dépend d'une police agrandie. Je les mesure sur captures ×1,3 (celle de ton téléphone) et te demande des captures à d'autres échelles pour les valider, puisque je n'ai pas le droit de changer `font_scale`.

### 3.4 Libellés

- Tous les nœuds en ont un : niveaux réussis (« Niveau 2 »), courant (« Niveau 3 » + « 40 / 75 XP »), à venir (« Niveau 4 »), badges (titre + « +50 XP » discret), mystère (« Récompense » sans détail).
- Largeur de la colonne de texte = **espace réellement disponible** : `BoxWithConstraints` de la ligne, moins la zone du nœud, moins l'écart, moins la marge ; max 2 lignes (`maxLines = 2`, `softWrap`), sans largeur fixe.
- Pour éviter que le chemin passe sous le texte (capture 01, « squat ») : la hauteur de ligne ≥ hauteur du bloc de texte + marge, de sorte que le texte tienne dans l'angle entre les deux moitiés de chemin, et que la hauteur grandisse avec l'échelle. Si, malgré cela, le chemin croise un libellé à ×1,3, repli : ordre dans la ligne inversé (texte du côté opposé au chemin sortant). Je le juge sur capture.

### 3.5 Police

Google Sans Flex variable, ROND 100, avec les axes déjà ajustés de l'écran Progrès : `HealthBody` / `HealthBig` / `HealthDigit` (`Type.kt:29-47`) ; je ne crée un style que si aucun ne convient, avec ses axes calculés par `fit_font.py`. Plus aucun `Text(fontSize = …)` sans famille dans le Parcours.

### 3.6 En-tête fixe

Compact, inspiré de `02_carte_levels` : forme de niveau avec son numéro, « Niveau N », « X / Y XP » (ou « X XP » selon la place), barre d'XP, « Prochaine récompense : ? » (le niveau de la prochaine récompense, ex. « ? · niveau 5 », sinon seulement « ? »). Suppression de « Parcours » en titre centré ? **Q9**. Suppression de la phrase « Tu avances bien cette semaine » et de `JourneyPath.subtitle` / `summary`.

Séparation nette : la liste commence sous l'en-tête (pas de contenu derrière le texte) et un **fondu de ~24 dp** (masque en dégradé sur le haut de la liste) remplace la coupure franche des captures 02 et 03. Le fond teinté `TintedBackground` reste visible (pas d'en-tête opaque).

### 3.7 Vérification

- Captures à ×1,3 : bas du chemin, niveau courant, haut du chemin, ouverture à froid (`am start`, sans kill), même scénarios que `01-03` pour comparaison avant / après.
- Table de mesures (script `docs/ref/tools/measure_parcours.py`, coordonnées lues par code sur le screencap) : zones de coupure sous l'en-tête, marge en-tête / liste, largeur des colonnes de texte, nombre de lignes des libellés, diamètre nœud / largeur d'écran, épaisseur du chemin, continuité aux jonctions.
- Mesures contre Liftoff (`02_carte_levels`) : voir Q10.
- Rien ne se vérifie « à l'œil » : tout passe par le script.
- **Autres échelles de police (décision)** : je ne change jamais la police ni la densité du téléphone. Sur le téléphone on valide à ×1,3 seulement. Pour 1,0 / 1,3 / 1,5 / 2,0 : **tests de capture JVM avec Roborazzi** (Robolectric ; `fontScale` injecté par `CompositionLocalProvider(LocalDensity provides Density(density, fontScale))`), sur l'écran réel (liste, en-tête, nœuds) ; ils vérifient aussi, par assertions et pas à l'œil, le nombre de lignes des libellés, l'absence de recouvrement texte / chemin et l'absence de débordement. Pourquoi Roborazzi plutôt que Paparazzi : une seule pile (Robolectric) sert à la fois aux captures, aux tests de sémantique Compose (`createComposeRule`) et au test du DAO Room (il fournit un `Context`) ; Paparazzi (layoutlib) ne ferait que les captures. Limite connue à vérifier dans le test d'essai : le rendu de la police variable (axes ROND / wght) en JVM peut différer du téléphone ; les mesures de mise en page (retours à la ligne) restent indicatives, la référence reste le téléphone à ×1,3. Les `@Preview` `fontScale = 1.0 / 1.3 / 1.5 / 2.0` sont ajoutés en complément pour l'œil de Damien dans Android Studio (non utilisés comme preuve).

### 3.8 Bilan de la phase 2a (31/10/2026)

> Rédigé avant le changement de conception du 31/10 : tout ce qui concerne les badges sur le chemin (68 nœuds, placement, « badge obtenu au-dessus du niveau courant ») et le nœud mystère en cercle est repris en §3ter ; le reste est conservé.

**Fait** : `journey/ParcoursItems.kt` (68 nœuds : 50 niveaux, 10 mystères, 8 badges, placement validé), `journey/ParcoursPath.kt` (géométrie du tracé : moitié basse et moitié haute par ligne, même point et même tangente à chaque jonction quelles que soient les hauteurs), `journey/ParcoursSemantics.kt` (libellés visibles et textes TalkBack d'une seule source), `ui/components/ParcoursNodes.kt` (nœuds ; les anciens `JourneyNodes.kt` et `JourneyPath.kt` sont supprimés), `ui/components/Motion.kt` (`LocalMotionEnabled`, `MotionSettings`, remplissage animé des barres), `ui/screen/JourneyScreen.kt` (réécrit : `LazyColumn(reverseLayout = true)`, en-tête fixe, fondu de 24 dp, recentrage sur le niveau courant tant que l'utilisateur n'a pas défilé, libellés sur l'espace réellement disponible, 2 lignes au plus), tokens `PbColors.Parcours*` / `SerieOrange*` et `ParcoursDims` (plus de littéral dans l'écran), police Google Sans Flex (`HealthListValue`, `HealthBody`, `HealthDigit`, ROND 100).
- Badge obtenu au-dessus du niveau courant : affiché obtenu (couleur de la métrique, icône sombre, libellé), sur la partie pointillée du chemin ; testé.
- Barre d'XP de l'en-tête et anneau du niveau courant : remplissage animé depuis la valeur précédemment affichée (depuis 0 la première fois ou après un changement de niveau), 900 ms emphasized decelerate ; posés directement si « Supprimer les animations » (`ANIMATOR_DURATION_SCALE` = 0, lu à chaque retour au premier plan, fourni par `LocalMotionEnabled`) ; les deux cas testés.
- Feuille de détail : version simple (nom, état, description) ; condition / progression / date / XP rapportée, haptique, tremblement des nœuds verrouillés et animation d'obtention restent la phase 2b.

**Vérifications** (564 tests, tous au vert) :
- Captures JVM (Robolectric rendu natif, 448 × 997 dp à 3 px/dp comme le Pixel 8 Pro) à ×1,0 / 1,3 / 1,5 / 2,0, niveaux 1, 3, 12 et 55 : `app/build/outputs/roborazzi/parcours/`. Assertions chiffrées sur chaque échelle : aucun libellé sur plus de 2 lignes ni tronqué ; **aucun point du tracé sous un libellé** (le défaut de `01_niveau_courant`) ; niveau courant centré (± 10 % de la hauteur visible) à ×1,0 / 1,3 / 2,0 ; niveau 1 en bas de la liste au démarrage.
- Sémantique : chaque ligne est un seul élément (nom + état + rôle bouton + clic), le niveau courant expose sa progression (`progressBarRangeInfo`), l'en-tête aussi ; textes exacts de chaque type de nœud (niveau en cours / atteint avec ou sans date / verrouillé, badge obtenu / verrouillé, récompense mystère verrouillée / débloquée).
- Carte « 7 jours sous tes limites » de l'Accueil : les 7 états tiennent sur une seule ligne à ×1,3 (captures JVM `app/build/outputs/roborazzi/goal_card/`).
- Tableau de mesures (`docs/ref/tools/measure_parcours.py`, PushBlock = capture **JVM** à ×1,3 en attendant celles du téléphone) :

| Mesure | Référence | PushBlock | Écart | ±5 % |
|---|---|---|---|---|
| Forme de niveau de l'en-tête / largeur d'écran (Liftoff 02) | 0,1480 (136 / 919 px) | 0,1496 (201 / 1344 px) | +1,1 % | OK |
| Lignes du libellé du niveau courant à ×1,3 (parcours 01) | 3 | 2 | −1 | défaut corrigé |
| Largeur de la colonne de libellé / largeur d'écran (parcours 01) | 0,335 (150 dp fixes) | 0,489 min, 0,586 max | +46,0 % | espace réellement disponible |
| Libellés des nœuds validés (parcours 02) | 0 / 2 | 3 / 3 | | défaut corrigé |
| Fondu sous l'en-tête (parcours 02, 03) | 0 px (coupe franche) | 72 px | | défaut corrigé |
| Écart en-tête / début de la liste (parcours 02) | 0 px | 36 px | | séparation nette |

**À faire quand le téléphone est branché** : captures à ×1,3 (niveau courant, bas, haut, badge obtenu au-dessus du niveau, démarrage à froid avec `am start`), les mêmes mesures sur ces captures (`python3 -I docs/ref/tools/measure_parcours.py capture.png measures.json`), et contrôle du rendu de la police Flex (les captures JVM n'en sont qu'une approximation).

## 3ter. Phase 2a″ — corrections du chemin (changement de conception)

> **Remplacée par §3quater.** Faite et installée le 31/10, mais l'écran sera réécrit en 2a‴ (arche, gemme, nœuds, tracé et anneau jetés).

Tout ce qui est conservé : tracé, en-tête, police, animations d'XP, tests, textes de l'objectif 7 jours, mini-phase 2a′. Ce qui change :

1. **Le chemin ne contient plus aucun badge** : niveaux 1 à 50 + un **nœud récompense juste après chaque niveau multiple de 5** (5, 10 … 50) = **60 nœuds** (au lieu de 68). Il se remplit toujours dans l'ordre. Suppressions : `ParcoursItem.Badge`, `ParcoursItems.BADGES_AFTER_LEVEL`, le cas « badge obtenu au-dessus du niveau courant », les phrases TalkBack de badge du chemin, et leurs tests (`ParcoursItemsTest` : badges, `ParcoursScreenTest` : badges et récompenses autour du niveau 6, `ParcoursTextTest` : phrases de badge). Le tracé est **plein jusqu'au dernier nœud obtenu ou en cours** (donc jusqu'au nœud récompense d'un niveau multiple de 5 atteint, qui est obtenu en même temps que son niveau) ; pointillé au-delà.
2. **Nœud récompense** (remplace le cercle mystère « ? ») :
   - forme M3 Expressive **non utilisée ailleurs** : gemme ou arche. **Correction** : `MaterialShapes` (Gem, Arch) n'existe pas dans material3 1.4.0 (la version du projet) ; les deux formes sont donc des équivalents construits avec `androidx.graphics.shapes` (`RoundedPolygon`, déjà dans le projet), dans `ui/components/RewardShapes.kt`, pas les polygones officiels ; les formes déjà prises sont le cookie 9 lobes (niveaux), le trèfle 4 lobes (badges) et le sceau 12 pétales (Accueil, Progrès). **Je montre les deux en captures JVM (verrouillé et obtenu, ×1,3) avant de figer** ; tu choisis ;
   - icône **Material Symbols « featured_seasonal_and_gifts »** (variante arrondie, licence Apache 2.0) : le chemin SVG officiel (viewBox `0 -960 960 960`) est converti une fois en `ImageVector` dans `ui/components/RewardIcon.kt` (la bibliothèque `material-icons-extended` du projet ne contient pas les Symbols) ;
   - **verrouillé = gris** `#2A3433` / arête `#1A2120`, icône grise `#A3A9A8` ; **obtenu = rempli `#7FCFFF`** (nouveau jeton `PbColors.RewardBlue`), icône sombre `#00201F`, arête proposée **`#46728C`** (le bleu à 55 % de luminosité, même rapport face / arête que les autres nœuds) ;
   - contenu : titre **« Récompense mystère »**, ligne « Niveau 10 », jamais de texte de récompense tant qu'elle n'est pas codée ; TalkBack inchangé : « Récompense mystère, niveau 10, verrouillé » / « …, débloquée ».
3. **Espacement vertical resserré** : sans badges, hauteurs minimales proposées `RowLevel` 124 → **108 dp**, `RowCurrent` 200 → **184 dp**, nouveau `RowReward` **96 dp** (les lignes grandissent toujours avec leur libellé). Les valeurs sont **jugées sur les captures JVM** (nombre de nœuds visibles et vide entre eux) puis sur le téléphone, et retouchées si besoin.
4. **Anneau du niveau courant sans pointillé visible entre le cookie et l'anneau** : au lieu d'un disque de fond (la couleur du fond change avec le dégradé de teinte), le tracé est **découpé** dans le disque de l'anneau (`clipPath` en différence dans le `drawBehind` de la ligne) : rien n'est dessiné à l'intérieur de l'anneau, le tracé arrive exactement à son bord ; test : aucun pixel de tracé dans le disque de l'anneau sur la capture JVM.
5. **En-tête : entrée « Badges · N / 23 »** : elle dépend du nouveau modèle de paliers (N = paliers obtenus sur 23) ; je la livre en **2b avec la collection** qu'elle ouvre (avant, elle afficherait 0 / 23 sans rien ouvrir). Dis-moi si tu la veux dès la 2a″ avec un N provisoire.
6. Fichiers : `journey/ParcoursItems.kt`, `ParcoursPath.kt` (index jusqu'où le tracé est plein), `ParcoursSemantics.kt`, `ui/components/ParcoursNodes.kt` (nœud récompense, fond d'anneau), `RewardIcon.kt` (nouveau), `ui/screen/JourneyScreen.kt`, `ui/theme/Color.kt` / `ParcoursDims.kt`, tests `parcours/*`, docs.
7. **Vérifications** : tests existants adaptés + nouveaux (60 nœuds ; récompense directement après chaque multiple de 5 ; tracé plein jusqu'au nœud récompense obtenu ; plus aucun badge ; aucun tracé dans l'anneau ; libellés « Récompense mystère » sans texte de récompense ; aucun libellé tronqué ni tracé sous un libellé à ×1,0 / 1,3 / 1,5 / 2,0). Puis **installation, captures téléphone à ×1,3** (niveau courant, bas, haut, nœud récompense, démarrage à froid avec `am start`), plus, si je peux les provoquer sans toucher aux réglages interdits, la ligne « Aucune appli surveillée… » du détail Série et l'indication sous une appli non éligible ; `measure_parcours.py` relancé sur ces captures. Arrêt.

### 3ter.8 Bilan de la phase 2a″ (31/10/2026)

Forme du nœud récompense : **arche** (`RewardShapeInUse`, `RewardShapes.kt`). Captures du téléphone (Pixel 8 Pro, ×1,3, démarrage à froid avec `am start`) : `2a2_01_niveau_courant.png` (niveau 3), `2a2_02_niveau7_recompense.png` (niveau 7, récompense 5 obtenue), `2a2_03_bas.png`, `2a2_04_haut.png` (récompense 50 verrouillée au sommet), `2a2_05_choix_applis_indication.png` (indication sous les applis non éligibles), `2a2_06_serie_note_jvm.png` (ligne du détail Série : capture JVM, voir ci-dessous). Mesures : `python3 -I docs/ref/tools/measure_parcours.py docs/ref/parcours/2a2_01_niveau_courant.png app/build/outputs/roborazzi/parcours/measures_x1_3.json 630,920,1470,1650` : forme de niveau de l'en-tête +1,6 % de Liftoff 02 (OK, ±5 %) ; libellé du niveau courant 2 lignes (3 avant) mesuré sur le téléphone ; largeur de colonne, libellés des nœuds validés, fondu et écart en-tête / liste lus dans les mesures JVM.

## 3quater. Phase 2a‴ — Parcours « voie à rail » (nouvelle conception, 31/10/2026 ; remplace la 2a″ côté écran)

Références : `docs/ref/parcours/maquette/maquette_D3_bleu.png` (rendu attendu) et `maquette_D3_bleu.html` (412 px = 412 dp, couleurs, rayons et tailles exacts ; palette en commentaire de tête). Tout ce qui suit est lu dans le HTML, pas estimé.

### 3quater.1 Principe

Fond **neutre `#131314`**, sans dégradé (la teinte `TintJourney` de l'onglet disparaît), **aucune bordure ni contour** : uniquement des surfaces tonales. Liste verticale, niveau 1 en bas, ouverte **centrée sur la position actuelle** (`LazyColumn(reverseLayout = true)` comme avant, recentrage conservé). Un **rail vertical** à gauche porte la progression ; les lignes sont des cartes à droite du rail. Hauteurs de lignes = **hauteurs minimales** (aucune hauteur fixe pour le texte : à ×1,5 et ×2,0 les cartes grandissent). Positions horizontales et formes **mises à l'échelle de la largeur réelle** (448 dp sur le Pixel 8 Pro pour 412 dp de maquette : facteur `largeur / 412`) ; textes en sp qui suivent la police ; formes et repère grandissent un peu avec la police (`nodeScale`, borné à 1,4) pour que le chiffre reste dedans.

### 3quater.2 Spécification (dp de la maquette, géométrie × largeur / 412)

| Élément | Spécification |
|---|---|
| **En-tête fixe** | marges 16, haut 24, espace 18. Ligne 1 : **forme du rang actuel 64 dp** (couleur d'accent, niveau dedans 26 sp / 600, `#062E6F`), à droite : **nom du rang 26 sp / 600** `#E2E2E2` + « Niveau 7 » 15 sp `#C6C6C6` (même ligne, bas aligné) ; barre d'XP **10 dp** (rayon 5, piste `#2A2B2C`, remplissage accent) ; « 65 / 175 XP » 14 sp `#A9B1B0`. Ligne 2 : deux **puces** (40 dp, rayon 20, `#1E1F20`, sans bordure, 15 sp `#E2E2E2`, marge intérieure 16) : « Récompense · niveau 10 » (icône cadeau 18 dp accent) et « Badges · 5 / 23 » (chevron 16 dp `#C6C6C6`), espace 8 |
| **Fondu** | masque en dégradé de 28 dp entre l'en-tête et la liste (remplace les 24 dp de la 2a″) |
| **Rail** | à x = 40 (centre 44), largeur **8 dp**, coins ronds (4) ; piste `#262728` sur toute la hauteur de la liste ; **partie remplie en accent du bas jusqu'au repère** |
| **Points du rail** | à hauteur du centre de chaque ligne de niveau : à venir = **10 dp `#3A3B3C`** ; atteint = **14 dp accent avec un anneau de 3 dp de la couleur du fond `#131314`** ; une récompense obtenue a aussi son point atteint |
| **Repère du joueur** | forme de son **rang** en accent, **52 dp**, centre sur le rail, **numéro du niveau 20 sp / 700 `#062E6F`**, centré verticalement sur la carte de progression |
| **Cartes** | x = 80, largeur 316 (marge droite 16), espace vertical 20 entre lignes (16 sous une bannière) |
| Niveau atteint | **min 52 dp**, rayon 26, `#1E1F20`, marge 0 / 18 ; « Niveau 6 » 16 sp / 500 `#E2E2E2` ; à droite coche 16 dp `#82DA8A` + date « 30 oct. » 14 sp `#A9B1B0` |
| Niveau à venir | **min 52 dp**, rayon 26, `#1A1B1C` ; « Niveau 9 » 16 sp `#8A9190` (le **prochain** niveau en `#A9B1B0`, comme « Niveau 8 » sur la maquette) |
| **Carte de progression** (une seule, **pas** de carte séparée pour le niveau actuel) | **min 104 dp**, rayon 28, fond conteneur `#284777`, marge 18 / 20, espace 10 ; « Vers le niveau 8 » 18 sp / 600 + « 37 % » 15 sp / 600 à droite (`#D3E3FD`) ; barre **8 dp** (piste noir 28 %, remplissage accent) ; « Encore 110 XP » 14 sp `#D3E3FD` à 80 % |
| Récompense verrouillée | **min 88 dp**, rayon 28, `#1A1B1C`, marge 0 / 16, espace 16 ; vignette **56 dp** rayon 20 `#262728` avec le cadeau 28 dp `#A3A9A8` ; « Récompense mystère » 17 sp / 500 `#C6C6C6` ; « Niveau 10 · dans 3 niveaux » 14 sp `#8A9190` |
| Récompense obtenue | même gabarit, carte `#1E1F20`, vignette `#284777` avec cadeau `#D3E3FD` ; « Récompense du niveau 5 » 17 sp / 500 `#E2E2E2` ; « Obtenue le 29 oct. » 14 sp accent |
| **Bannière de rang** | pleine largeur (x = 16, largeur 380), **min 84 dp**, rayon 28, `#1E1F20`, marge 0 / 18, espace 14 ; forme du rang 48 dp (**non atteint : `#2E3031` + cadenas 20 dp `#A3A9A8`** ; **atteint : accent**) ; ligne 13 sp `#A9B1B0` : « Rang suivant · niveau 10 » (le prochain rang), « Rang à venir · niveau 20 » (les suivants), « Rang atteint le 30 oct. » ; nom du rang 21 sp / 600 `#E2E2E2` |
| Barre de navigation | inchangée (`#1E1F20`, 80 dp) |

Palette « bleu Google » (devient **la couleur de l'XP partout**) : accent **`#A8C7FA`** (= `PbColors.AccentBlue`, déjà existant), texte sur accent **`#062E6F`**, conteneur d'accent **`#284777`**, texte sur conteneur **`#D3E3FD`**. Nouveaux jetons `PbColors` : `XpAccent` (alias d'`AccentBlue`), `OnXpAccent`, `XpContainer`, `OnXpContainer`, `RailTrack` `#262728`, `RailDotUpcoming` `#3A3B3C`, `CardReached` `#1E1F20`, `CardUpcoming` `#1A1B1C`, `CheckGreen` `#82DA8A`, `HeaderBarTrack` `#2A2B2C`, `RankLockedShape` `#2E3031`, textes `#E2E2E2` / `#C6C6C6` / `#A9B1B0` / `#8A9190` ; dimensions dans `ParcoursDims` (remplacé). Les couleurs de métriques (Pompes teal, Série orange…) **ne changent pas**.

### 3quater.3 Rangs (nouveau : `xp/Ranks.kt`, pur)

Huit rangs ; **le nom du rang est le titre du joueur** :

| Niveaux | Rang | Forme (`androidx.graphics.shapes`, `material3` 1.4.0 n'a pas `MaterialShapes`) |
|---|---|---|
| 1–2 | Doomscroller | cercle |
| 3–5 | PNJ | carré arrondi |
| 6–9 | Civil | trèfle 4 lobes (existant, `RadialShapeOutline(4, 0,14)`) |
| 10–19 | Athlète | cookie 9 lobes (existant, `CookieShape(9, 0,06)`) |
| 20–29 | Machine | sceau 12 pétales (existant, `Seal.kt`) |
| 30–39 | Master | soleil, équivalent M3 « Sunny » (étoile à 8 pointes arrondies) |
| 40–49 | Légende | étoile éclatée, équivalent M3 « Burst » (12 pointes) |
| 50 | Gigachad | forme unique : **trois candidates montrées en capture JVM** (couronne à 5 pointes, écu, étincelle à 4 branches concaves), tu choisis |

`Rank(id, nom, niveau de départ, forme)`, `Ranks.of(niveau)`, `Ranks.next(niveau)`, date d'obtention d'un rang = date du premier niveau du rang (`levelDays`). Je montre **les neuf formes** (huit rangs + variantes du dernier) en une capture JVM à ×1,3 (grises et en accent) **avant de figer** (`docs/ref/parcours/rank_shapes_jvm.png`). La forme du rang est utilisée par le repère, l'en-tête, la tuile / badge de niveau de l'Accueil (phase 3) et l'écran de montée de niveau (phase 4). **Passer un rang = écran de montée de niveau renforcé (phase 4).**

### 3quater.4 Modèle des lignes (pur, testé ; remplace `ParcoursItem` / `ParcoursItems`)

De bas en haut, pour chaque niveau L de 1 à 50 :
- **bannière du rang** si L ouvre un rang (L = 1, 3, 6, 10, 20, 30, 40, 50) : elle **tient lieu de ligne de niveau** pour L (la maquette n'a pas de ligne « Niveau 10 » sous la bannière d'Athlète) ;
- sinon **ligne de niveau** : atteint (L < niveau actuel), **carte de progression** (L = niveau actuel : « Vers le niveau L + 1 », elle remplace la ligne de niveau), à venir (L > niveau actuel) ;
- si L ouvre un rang **et** est le niveau actuel : la bannière (atteinte) **puis** la carte de progression au-dessus ;
- **récompense du niveau L** si L est multiple de 5, juste après (au-dessus de) la ligne ou la bannière de L.
Au niveau 50 et au-delà : plus de carte de progression ; le repère se pose sur la bannière Gigachad ; l'en-tête continue (Niveau 51, XP). Environ 60 lignes. États TalkBack et dates : `ParcoursText` réécrit (voir 3quater.9).

### 3quater.5 Mouvement

À l'ouverture : le **rail se remplit du bas jusqu'à la position du joueur** (depuis la dernière valeur affichée, mémoire de processus comme `ShownXpMemory`), puis le **repère arrive avec un léger rebond** (ressort, échelle 0,6 → 1), puis **respire doucement en boucle** (échelle 1 ↔ 1,05, ~2,4 s). La barre d'XP de l'en-tête et celle de la carte de progression se remplissent depuis la valeur précédente (déjà en place : `rememberShownFraction`). **Tout est coupé si « Supprimer les animations » est activé** (`LocalMotionEnabled` : rail posé, repère posé, pas de respiration) ; la boucle ne tourne que l'application au premier plan.

### 3quater.6 Couleur d'XP bleue partout

Barre d'XP de l'écran de fin de défi libre (aujourd'hui `ParcoursTeal`), barre et anneau de la phase 3 (Accueil), écran de montée de niveau (phase 4), en-tête et rail du Parcours. Les jetons teal `Parcours*`, `RewardBlue*` et `SerieOrange*` du chemin sont **supprimés** (les séries orange et pompes teal des badges de la 2b viennent des couleurs de métriques existantes).

### 3quater.7 Ce que je réutilise et ce que je jette

| Réutilisé | Raison |
|---|---|
| `xp/*` : moteur, journal Room, courbe, règles, anti-triche, éligibilité, `XpState`, `LevelRewards`, `XpRepository` | inchangé |
| `journey/ParcoursSemantics.kt` (`JourneyDates`, formats d'XP, structure `ParcoursText`) | textes réécrits pour les nouvelles lignes, mêmes outils |
| `ui/components/Motion.kt` (`LocalMotionEnabled`, `MotionSettings`, `rememberShownFraction`, `ShownXpMemory`) | rail et barres |
| `RewardIcon.kt` (cadeau Material Symbols) | vignette de récompense et puce |
| `PolygonShape` (`RewardShapes.kt`) | base des formes de rang |
| `CookieShape`, `RadialShapeOutline`, `Seal.kt` | formes des rangs 3, 4 et 5 |
| `CenterOnCurrent` (recentrage mesuré) et le fondu `fadingTop` de `JourneyScreen.kt` | repris (fondu 28 dp) |
| `PbSheet`, feuille de détail simple | taps en 2a‴, enrichie en 2b |
| Tests de logique du moteur (565), `MotionTest`, `GoalCardTextTest`, `StreakNoteTest`, infrastructure Roborazzi / Robolectric, `truncated()` et les assertions de libellés, test de centrage, tests de sémantique (réécrits pour les nouvelles phrases) | validés |
| `LevelRewards`, récompenses aux niveaux 5, 10 … 50 | conservées |
| Textes de l'objectif 7 jours, mini-phase 2a′ | inchangés |
| `docs/ref/tools/measure_parcours.py` (structure) | réécrit pour comparer à la maquette |

| Jeté | Raison |
|---|---|
| `journey/ParcoursPath.kt` + `ParcoursPathTest` (tracé en S, jonctions, `REACH`) | plus de chemin en S |
| `ui/components/ParcoursNodes.kt` (nœuds cookie, `ReliefNode`, `XpRing`, `LevelNodeView`, `RewardNodeView`, arche / gemme, `rewardColors`) et le relief de 6 dp | « aucune bordure ni contour », surfaces tonales ; l'anneau d'XP devient la carte de progression |
| `RewardShapes.kt` : `RewardShapeChoice`, gemme, arche | abandonnés (seul `PolygonShape` reste) |
| `ParcoursItems.kt` (`pathIndex`, `ParcoursItem.Level/Reward`, nœud courant) | remplacé par le modèle de lignes 3quater.4 |
| `ParcoursDims` (nœuds, anneau, tracé, pointillés, relief), jetons teal `Parcours*`, `RewardBlue*`, `TintJourney` | remplacés par les jetons et dimensions de 3quater.2 |
| Tests : `ParcoursPathTest`, `noPathInsideTheXpRing`, `pathUnderLabels`, `RewardShapesCaptureTest`, tests des nœuds de la 2a″ | sans objet |
| Réglages `REACH`, `rowPadding` de la 2a″ | idem |
| Captures `docs/ref/parcours/2a2_*.png` | gardées comme historique, plus une référence |

### 3quater.8 Fichiers

Nouveaux : `xp/Ranks.kt`, `journey/ParcoursRows.kt` (modèle de lignes), `ui/components/RankShapes.kt` (formes et vue `RankBadge`), `ui/components/ParcoursRail.kt` (rail, points, repère, animation), `ui/theme/ParcoursDims.kt` (réécrit). Réécrits : `ui/screen/JourneyScreen.kt`, `journey/ParcoursSemantics.kt`, `ui/theme/Color.kt` (jetons), `ui/screen/MainShell.kt` (fond neutre pour l'onglet Parcours), `ui/screen/FreeChallengeFlow.kt` (barre d'XP bleue), tests `parcours/*`, `docs/ref/tools/measure_parcours.py`, `docs/DESIGN.md`. Supprimés : voir « Jeté ».

### 3quater.9 Vérifications

- **Captures JVM** (Robolectric natif, 448 × 997 dp à 3 px/dp) à **×1,0 / 1,3 / 1,5 / 2,0** pour : début (niveau 1, 0 XP), niveau 7 (milieu de rang, prochain rang visible), niveau 10 (rang atteint + récompense), niveau 50, niveau 55. **Rien ne se coupe** (aucun libellé ni forme tronqué, 2 lignes au plus par texte, cartes qui grandissent), le repère est centré sur la carte de progression (± 1 dp), le rail rempli finit au repère, aucun recouvrement entre repère et cartes, ouverture centrée (± 10 %).
- **Sémantique TalkBack** (une ligne = un élément avec un nom complet, rôle bouton, clic) ; textes exacts : « Niveau 6, atteint le 30 octobre » · « Niveau 9, verrouillé » · « Vers le niveau 8, 37 %, encore 110 XP » (avec `progressBarRangeInfo`) · « Rang suivant Athlète, niveau 10, verrouillé » · « Rang Civil, atteint le 30 octobre » · « Récompense mystère, niveau 10, verrouillé, dans 3 niveaux » · « Récompense du niveau 5, obtenue le 29 octobre » · en-tête : « Civil, niveau 7, 65 sur 175 XP » ; le repère est décoratif (masqué).
- **Mouvement** : les deux cas (animations autorisées / supprimées) testés en JVM pour le rail, le repère et la respiration (valeurs initiales, finales, monotonie, absence de boucle quand coupé).
- **Captures téléphone à ×1,3 uniquement** (niveau actuel, bas avec la bannière Doomscroller, haut avec Gigachad, récompense obtenue et verrouillée, bannière « Rang suivant »), démarrage à froid avec `am start` ; si le téléphone est débranché je m'arrête et te demande de le connecter.
- **Mesures ±5 % par rapport à `maquette_D3_bleu.png`, normalisées par la largeur d'écran** (`measure_parcours.py` réécrit) : forme de rang de l'en-tête (64 / 412), x et largeur du rail (40 / 412, 8 / 412), x et largeur des cartes (80 / 412, 316 / 412), hauteur d'un niveau atteint (52 / 412), de la carte de progression (104 / 412), d'une récompense (88 / 412), d'une bannière (84 / 412), repère (52 / 412), hauteur des puces (40 / 412) ; détection par couleur sur les captures (accent `#A8C7FA` pour le rail rempli, fonds de cartes `#1E1F20` / `#1A1B1C` / `#284777`). Les hauteurs dépendant du texte (police réelle sur le téléphone, plus grande que celle de la maquette) sont comparées sur les hauteurs minimales.

### 3quater.10 Questions et ambiguïtés (mon choix par défaut entre parenthèses)

1. **Ordre récompense / rang aux niveaux 10, 20, 30, 40, 50.** La maquette place la récompense 10 *sous* la bannière d'Athlète (donc avant d'atteindre le niveau 10), alors qu'à 5 la récompense est *au-dessus* du niveau 5 (après lui). (Défaut : récompense **juste après son niveau**, donc au-dessus de la bannière du rang qui commence à ce niveau ; la maquette n'est suivie qu'à 5, 15, 25, 35, 45.) Dis-moi si tu veux l'ordre de la maquette partout.
2. **La bannière tient lieu de ligne de niveau** pour le premier niveau d'un rang (comme la maquette, qui n'a pas de ligne « Niveau 10 »). Donc pas de ligne « Niveau 1 », « Niveau 3 », « Niveau 6 », etc., et pas de date de niveau pour ceux-là (la date est celle du rang).
3. **Position du repère** : au centre de la carte de progression, comme sur la maquette (défaut). Autre lecture possible de « position exacte (progression d'XP entre deux niveaux) » : le décaler dans la hauteur de la carte selon les 37 %.
4. **Points du rail** : un par ligne de niveau et par récompense obtenue ; **pas** de point sur les bannières ni sur les récompenses verrouillées (la maquette n'en montre pas).
5. **Puce « Récompense · niveau 10 »** : un appui fait défiler la liste jusqu'à cette récompense (défaut, utile et peu coûteux). Elle disparaît après la récompense 50.
6. **Puce « Badges · N / 23 »** : affichée dès la 2a‴ mais **inerte et à « 0 / 23 »** tant que le modèle de paliers (2b) n'existe pas ; branchée en 2b.
7. **Niveau 50 et au-delà** : plus de carte de progression, le repère sur la bannière Gigachad, l'en-tête continue.
8. **Largeur** : géométrie à l'échelle de `largeur / 412` (donc ±5 % en fractions de la largeur) ; textes en sp. Sur 448 dp le rail est donc à 43,5 dp du bord.
9. **Forme Gigachad** : trois candidates en capture, tu choisis.
10. **Date courte** : « 30 oct. » sans année (avec l'année si elle diffère de l'année en cours).

### 3quater.11 Bilan de la phase 2a‴ (31/10/2026, avant installation)

**Formes de rang figées** : Doomscroller cercle, PNJ carré arrondi, Civil trèfle 4 lobes, **Athlète fleur à 6 pétales**, **Machine cookie 9 lobes**, **Master soleil à 8 pointes nettes** (rayon intérieur 0,68, arrondi en bout 0,04), Légende étoile éclatée à 12 pointes, **Gigachad couronne** ; le numéro de la couronne est centré dans sa bande rectangulaire (76 % de la hauteur), jamais sur les pointes (`RankShapes.numberCenter`, utilisé par `RankBadge` : repère, en-tête, bannières ; Accueil et montée de niveau l'utiliseront aussi). Planche : `docs/ref/parcours/rank_shapes_jvm.png`. Le sceau 12 pétales n'est plus utilisé par aucun rang.

**Fait** : `xp/Ranks.kt`, `journey/ParcoursRows.kt` (modèle de lignes : bannière à la place du niveau d'ouverture d'un rang, carte de progression à la place du niveau actuel, récompense juste après son niveau), `journey/ParcoursSemantics.kt` (textes visibles et TalkBack), `ui/components/RankShapes.kt` (`RankBadge`, `PolygonShape`, `shapeScale`), `ui/components/Motion.kt` (`rememberMarkerScale` : rebond puis respiration, coupé sans animations ; `ProcessShownRail`), `ui/screen/JourneyScreen.kt` (réécrit : en-tête, puce « Récompense » qui fait défiler, liste inversée, rail par tranches de ligne, repère, cartes), `ui/theme/ParcoursDims.kt` (dimensions de la maquette), jetons `PbColors` (`XpAccent`…, `RailTrack`, `CardReached`…), onglet Parcours sans teinte (`Tab.JOURNEY` : null), barre d'XP de l'écran de fin de défi libre en bleu. **La puce « Badges » est masquée** jusqu'à la 2b. Supprimés : tracé en S, nœuds cookie, arche / gemme, relief, jetons teal.

**Tests** (573, tous au vert) : modèle de lignes et rangs (pur), textes TalkBack exacts, captures JVM à ×1,0 / 1,3 / 1,5 / 2,0 (niveaux 1, 7, 10, 50, 55) avec assertions : aucun texte tronqué ni sur plus de 2 lignes, bords gauche et droit des cartes à ±2 px de la maquette, hauteurs minimales de la carte de progression, d'un niveau et d'une récompense à ±2 dp de la maquette à ×1,0, repère centré sur la carte (± 1,5 dp) et sur le rail à toutes les échelles et sans toucher les cartes, rail rempli (accent) sous le repère et piste au-dessus (pixels), ouverture centrée (± 10 %), puce « Récompense » qui amène la récompense 10 au centre, aucune puce après la récompense 50, aucune puce « Badges », repère décoratif sans sémantique, repère sur la bannière Gigachad sans carte de progression à partir du niveau 50 ; mouvement : `MotionTest` (remplissage, deux cas animations autorisées / supprimées).

**Mesures ±5 % par rapport à `maquette_D3_bleu.png`**, normalisées par la largeur d'image (`python3 -I docs/ref/tools/measure_parcours.py docs/ref/parcours/3q_L7_jvm_x1_0.png --heights`, capture JVM à ×1,0 = hauteurs minimales) :

| Mesure | Maquette | PushBlock | Écart | ±5 % |
|---|---|---|---|---|
| Centre du rail → bord gauche des cartes | 0,0897 | 0,0874 | −2,6 % | OK |
| Marge droite des cartes | 0,0370 | 0,0387 | +4,5 % | OK |
| Largeur de la carte de progression | 0,7778 | 0,7671 | −1,4 % | OK |
| Largeur de la bannière de rang | 0,9373 | 0,9226 | −1,6 % | OK |
| Forme du rang de l'en-tête | 0,1510 | 0,1555 | +3,0 % | OK |
| Niveau atteint / à venir : hauteur | 0,1282 | 0,1265 | −1,3 % | OK |
| Carte de progression : hauteur | 0,2564 | 0,2522 | −1,6 % | OK |
| Récompense : hauteur | 0,2165 | 0,2135 | −1,4 % | OK |
| Puce : hauteur | 0,0997 | 0,0967 | −3,0 % | OK |
| Rail : largeur | 0,0199 | 0,0186 | −6,7 % | OK : 1 px sur 26, sous la précision de mesure |

Le PNG de la maquette est **rogné d'environ 4 px à gauche** (le bord des cartes est à 65 px au lieu de 68,2) : les positions absolues x ne sont donc pas comparables et sont remplacées par des distances relatives (centre du rail → cartes, marge droite). La hauteur de la bannière du haut n'est pas comparable non plus (le fondu de 28 px du PNG en rogne le début). **Largeur du rail** : 6,7 % d'écart mesuré, soit 1 px sur 26 (la maquette fait 7 px sur 351, PushBlock 25 px sur 1344, bords adoucis) : **c'est sous la précision de mesure** (un pixel d'arrondi de bord), pas un écart de conception (8 dp × 448 / 412 = 8,7 dp, soit 26,1 px) ; décision de Damien : ne rien changer. À ×1,3 sur le téléphone, la forme de l'en-tête sera 15 % plus grande par conception (`shapeScale`).

**Captures du téléphone (Pixel 8 Pro, ×1,3, démarrage à froid avec `am start`, niveau 7)** : `3q_01_niveau_actuel.png` (carte de progression, repère, bannière « Rang suivant · niveau 10 », bannière « Rang atteint » et récompense 5 obtenue), `3q_02_recompense_verrouillee.png` (après un appui sur la puce « Récompense · niveau 10 » : récompense mystère centrée, « Niveau 10 · dans 3 niveaux », bannière Athlète verrouillée), `3q_03_bas.png` (bannière Doomscroller, PNJ, extrémité arrondie du rail), `3q_04_haut.png` (récompense 50 et bannière Gigachad verrouillée avec la couronne grise et son cadenas). Police Google Sans Flex affichée. Dates « 31 oct. » : les niveaux 1 à 7 ont été atteints aujourd'hui avec les boutons de test.

**Mesure sur la capture du téléphone** (`python3 -I docs/ref/tools/measure_parcours.py docs/ref/parcours/3q_01_niveau_actuel.png`) : centre du rail → cartes −2,6 %, marge droite +4,5 %, largeur des cartes −1,4 %, largeur des bannières −1,6 % (OK) ; rail −6,7 % (1 px, voir ci-dessus) ; forme du rang de l'en-tête +18,3 % = +3,0 % de la maquette × 1,15 de `shapeScale` à ×1,3, par conception. Les hauteurs ne se mesurent pas sur cette capture (un texte de 18 sp × 1,3 dépasse les minimums de la maquette : carte de progression +12,3 %, récompense +26,1 % parce que le titre passe sur deux lignes ; et les cartes coupées par la barre de navigation faussent la détection) : elles se lisent sur la capture JVM à ×1,0 ci-dessus.

## 3quinquies. Phase 2a⁗ — arènes, raretés et finale Gigachad (31/10/2026 ; prolonge la 2a‴, remplace les bannières de rang)

Références : `docs/ref/parcours/maquette/maquette_E1_arenes.png` / `.html` (arène verrouillée, progression, arène atteinte), `maquette_E2_finale.png` / `.html` (finale en haut, arène Légende dessous), `maquette_E3_rangs.png` / `.html` (planche des 8 rangs). Valeurs exactes lues dans les HTML (412 px = 412 dp) ; géométrie × `largeur / 412` et textes en sp, comme pour la 2a‴.

### 3quinquies.1 Arènes (remplacent les bannières de rang)

- **Pas une carte** : bloc sans fond, centré, avec du vide au-dessus et en dessous ; le rail continue derrière, jamais coupé. Remplace la bannière (le premier niveau du rang reste remplacé par l'arène ; elle se place au-dessus du dernier niveau du rang précédent).
- Contenu centré (maquette E1) : halo radial de la couleur du rang (260 dp, 20 % → 6 % à 45 % → 0 à 70 %) ; forme **104 dp** (**88 dp** pour un rang déjà passé, halo à 22 %) ; étiquette de rareté (pilule, rayon 12, marges 4 / 12, 12 sp / 600, majuscules, espacement 1,5, fond couleur à 14 %), écart 6 ; nom 30 sp / 600 `#E2E2E2` ; ligne d'info 14 sp `#A9B1B0` ; phrase 15 sp en couleur du rang éclaircie (ex. `#9FD9E2` pour `#6FD8E8`), entre « ».
- **Verrouillée** : forme à **38 %** d'opacité + cadenas (dans le corps de la forme), « Débloqué au niveau 10 · niveaux 10 à 19 ». **Atteinte** : forme pleine, « Atteint le 31 oct. · niveaux 6 à 9 ». Dernier rang avant la finale : « niveaux 40 à 49 ».
- Hauteurs : minimales, tout grandit avec la police (pas de hauteur fixe de texte) ; la forme suit `shapeScale` borné.

### 3quinquies.2 Raretés, couleurs, phrases (`xp/Ranks.kt` : champs `rarity`, `color`, `phrase`)

| Rang | Rareté | Couleur | Phrase |
|---|---|---|---|
| Doomscroller | COMMUN | `#C4C7C5` | « Le pouce chauffe, pas les bras. » |
| PNJ | PEU COMMUN | `#8FD8A0` | « Tu existes, c'est un début. » |
| Civil | RARE | `#A8C7FA` | « Une vie normale, enfin. » |
| Athlète | SUPER RARE | `#6FD8E8` | « Tu bouges plus que tu ne scrolles. » |
| Machine | ÉPIQUE | `#CDB4FF` | « Rien ne t'arrête. » |
| Master | MYTHIQUE | `#FFB2BC` | « Les autres prennent exemple. » |
| Légende | LÉGENDAIRE | `#F6C944` | « Ton pouce a pris sa retraite. » |
| Gigachad | ULTIME | dégradé `#A8C7FA → #CDB4FF → #FFB2BC → #F6C944` | « L'algorithme te supplie de revenir. » |

- La couleur du rang s'applique à : forme de l'arène, halo, étiquette, **forme de l'en-tête** et **repère du rail** (chiffre dessus en version très sombre de la couleur, calculée par teinte conservée / luminosité basse, **contraste ≥ 4,5:1 testé pour chacune des 8 couleurs**). Forme de l'en-tête et repère de Gigachad : couronne prismatique, chiffre sombre.
- Restent en **bleu XP** (`#A8C7FA` / `#284777`) quel que soit le rang : rail (piste, remplissage, points), barre d'XP de l'en-tête, carte de progression, récompenses.
- Nouveaux jetons `PbColors` : couleur de rang × 8 (+ stops du prisme), `RankOn*` calculés ; la teinte de la phrase est dérivée (mélange 25 % de blanc).
- Formes : celles figées en 2a‴ (Légende = étoile éclatée à 12 pointes, taille 92 dp dans la maquette E2 pour compenser sa surface visuelle ; je teste 104 dp et ajuste à l'œil si elle paraît petite).

### 3quinquies.3 Finale Gigachad (tout en haut, à part)

- Halo multicolore (360 dp, dégradé radial doré → violet → bleu → 0), couronne prismatique **156 dp** (dégradé diagonal des 4 couleurs ; **verrouillée : 50 % + cadenas dans le corps de la couronne** ; **atteinte : pleine avec « 50 »** dans le corps — réutilise `RankShapes.numberCenter`), étiquette « ULTIME · NIVEAU MAX » (fond dégradé horizontal, 12 sp / 700, espacement 2, texte `#1A1B1C`), « Gigachad » **34 sp / 700** `#F2F2F2`, « Niveau 50 · le sommet du Parcours » 14 sp, phrase 15 sp `#E3D3F7`.
- **Récompense du niveau 50 intégrée sous la finale** : « Récompense finale » / « Débloquée au niveau 50 » (carte 300 dp centrée, min 72, rayon 28, `#1A1B1C`, vignette 48 dp) ; obtenue : « Obtenue le … » en bleu XP. Plus de ligne de récompense 50 dans la liste.
- **Le rail s'arrête sous la finale** avec une extrémité marquée : anneau 20 dp (bord 3 dp `#3A3B3C`, fond `#131314`) ; atteint : anneau bleu XP. Rien au-dessus (piste ni fond).
- Atteinte : ligne d'info « Niveau max · tu continues de gagner de l'XP » ; l'en-tête continue (Niveau 51, XP) ; le repère se pose sur l'arène / la finale comme en 2a‴ pour le niveau ≥ 50.

### 3quinquies.4 Corrections de textes

- « dans N niveaux » **seulement sur la PROCHAINE récompense** ; les suivantes : « Niveau 50 ».
- « Récompense du niveau 5 » → « **Récompense · niv. 5** » (tient sur une ligne à ×1,3). TalkBack garde la forme longue (« Récompense du niveau 5, obtenue le … »).

### 3quinquies.5 Mouvement

- Arène qui **entre à l'écran** : forme zoom 0,9 → 1 (≈ 300 ms) + halo en fondu (≈ 400 ms), une seule fois par apparition dans la composition (déclenchement par `LazyColumn`, état mémorisé par clé de rang).
- Arène **atteinte récemment et non encore vue** : forme atténuée → pleine, **une seule fois**, avec haptique (`HapticFeedbackType`), puis marquée « vue » (préférence DataStore `seenArenaRank`, mise à jour à l'affichage).
- **Tout coupé si « Supprimer les animations »** (`LocalMotionEnabled` : états finaux posés, pas de zoom ni de fondu ; l'haptique reste ? voir question 4).

### 3quinquies.6 Modèle de lignes et sémantique

- `ParcoursRows` : `RankBanner` → `Arena(rank, state{Locked, Reached, Passed}, reachedOn)` ; nouvelle ligne `Finale(state)` avec la récompense 50 intégrée ; la ligne `Reward(50)` disparaît ; `NextReward` (booléen « dans N niveaux ») calculé dans le modèle.
- TalkBack (une arène = un élément) : « Arène Athlète, super rare, verrouillée, débloquée au niveau 10 » · « Arène Civil, rare, atteinte le 31 octobre » · « Gigachad, niveau maximum, verrouillé » / « Gigachad, niveau maximum, atteint » ; récompense finale : « Récompense finale, niveau 50, verrouillée ». Formes, halos : décoratifs.

### 3quinquies.7 Fichiers

Modifiés : `xp/Ranks.kt`, `journey/ParcoursRows.kt`, `journey/ParcoursSemantics.kt`, `ui/components/RankShapes.kt` (`RankBadge` en couleur de rang, couronne prismatique), `ui/components/ParcoursRail.kt` (arrêt du rail + anneau, repère en couleur de rang), `ui/components/Motion.kt` (zoom / fondu / « vue »), `ui/screen/JourneyScreen.kt` (arène, finale, en-tête en couleur de rang), `ui/theme/Color.kt`, `ui/theme/ParcoursDims.kt`, `docs/DESIGN.md`, `docs/ref/tools/measure_parcours.py`. Nouveau : `ui/components/RankArena.kt` (arène et finale). Supprimé : bannières de rang (composable et dimensions).

### 3quinquies.8 Vérifications

- **Captures JVM** ×1,0 / 1,3 / 1,5 / 2,0 : arène verrouillée, atteinte, passée (88 dp), les 8 rangs ; finale verrouillée et atteinte ; niveaux 1, 7, 10, 50, 55. Assertions : rien de tronqué (≤ 2 lignes par texte), arène centrée (± 1 dp), rail non coupé derrière l'arène, rail qui s'arrête sous la finale et rien au-dessus, forme 104 / 88 / 156 dp à l'échelle, repère centré sur la carte de progression comme avant.
- **Contraste** : pour chacune des 8 couleurs, texte de l'étiquette sur son fond à 14 % et chiffre du repère / de l'en-tête sur la forme ≥ 4,5:1 (calcul WCAG dans un test pur) ; textes d'info et phrases ≥ 4,5:1 sur `#131314`.
- **Sémantique TalkBack** : textes exacts ci-dessus (test).
- **Mouvement** : zoom / fondu / « une seule fois » / coupé sans animations (tests purs sur les valeurs, comme `MotionTest`).
- **Téléphone, ×1,3** (Pixel 8 Pro, `am start`, règles permanentes : aucun réglage d'accessibilité ni de densité, pas de force-stop, pas de commit, `mCurrentFocus` vérifié avant chaque tap, `adb devices` d'abord) : arène verrouillée + progression + arène atteinte, finale, récompense « Récompense · niv. 5 » sur une ligne.
- **Mesures ±5 %** de `maquette_E1` et `maquette_E2` (normalisées par la largeur) : forme 104 / 412, forme passée 88 / 412, couronne 156 / 412, étiquette (hauteur), carte de récompense finale (300 / 412 de large), anneau (20 / 412) ; détection par couleur (forme du rang, prisme).

### 3quinquies.9 Questions et ambiguïtés (mon choix par défaut entre parenthèses)

1. **Verrou des arènes en forme** : le cadenas est dans le corps de la forme (cercle central 40 % de la forme), pas sur une pointe (défaut). Pour la couronne : dans la bande rectangulaire.
2. **Récompense 5, 10 … 45 par rapport à l'arène** : le défaut de la 2a‴ (récompense juste après son niveau, donc **au-dessus de l'arène** du rang qui commence à ce niveau) est conservé.
3. **Arène « atteinte récemment »** = rang atteint depuis moins de 7 jours et jamais affiché plein au premier plan (défaut) ; « vue » mémorisée par rang.
4. **Haptique avec « Supprimer les animations »** : l'animation est coupée mais l'haptique est un réglage système séparé : je la garde, sauf avis contraire (défaut : on la garde).
5. **Rang Doomscroller (niveau 1)** : arène « atteinte » dès le début (pas de verrou) ; sa date = premier niveau (défaut).
6. **Couleur de la forme de l'en-tête de Gigachad** : couronne prismatique à partir du niveau 50 (défaut).
7. **Phrase éclaircie** : seule la valeur de `#6FD8E8` (`#9FD9E2`) est donnée par la maquette ; les autres sont calculées (+25 % de blanc) et vérifiées ≥ 4,5:1 (défaut).
8. **Taille de la forme Légende** : 104 dp comme les autres ; la maquette E2 la montre à 92 dp, mais E1 / E3 n'indiquent pas de compensation (défaut : 104 dp pour tous).
9. **Une arène dont la forme est passée (88 dp)** garde sa phrase et sa ligne d'info (défaut, comme la maquette E1).

### 3quinquies.10 Décisions de Damien (31/10/2026) et bilan de la phase 2a⁗

**Décisions** : (3) pas de limite de 7 jours : une arène s'anime tant qu'elle n'a jamais été affichée pleine ; au premier lancement de cette version toutes les arènes déjà atteintes sont marquées vues (`ArenaSeen`, `ArenaSeenRepository`, migration lancée par `MainActivity`). (8) Légende à 104 dp (les 92 dp de E2 étaient une erreur de maquette). **Tailles d'arène** : 104 dp pour les arènes verrouillées **et** pour le rang actuel, 88 dp uniquement pour les rangs dépassés. **Retours à la ligne** : la carte « Récompense finale » a la même largeur que les autres cartes (x = 80, marge droite 16) ; sa 2ᵉ ligne est « Niveau 50 » (toujours, même quand elle est la prochaine : la puce dit « dans N niveaux ») ; finale atteinte : « Niveau max atteint » ; ces deux lignes et « Récompense · niv. 45 » tiennent sur une ligne à ×1,3 (testé). **Outil développeur** (debug uniquement, derrière `BuildConfig.DEBUG` : panneau atteint par 7 appuis sur « PushBlock ») : bouton « Aller au niveau 50 » (écrit l'XP manquante).

**Fait** : `xp/Ranks.kt` (rareté, couleur, phrase, `RankColors` : teinte sombre, mélange, contraste WCAG, `ArenaSeen`), `xp/ArenaSeenRepository.kt`, `journey/ParcoursRows.kt` (`Arena`, `Finale` à la place de `RankBanner` et de la ligne récompense 50 : 59 lignes), `journey/ParcoursSemantics.kt` (textes, TalkBack), `ui/components/RankArena.kt` (arène, pilule, forme avec halo), `ui/components/Motion.kt` (`ArenaMotion`, `rememberArenaAnim`), `ui/components/RankShapes.kt` (couleur, prisme, `brush`), `ui/screen/JourneyScreen.kt` (arènes, finale, extrémité du rail, en-tête et repère en couleur du rang), `ui/theme/ParcoursDims.kt`, `docs/DESIGN.md`, `docs/ref/tools/measure_arenes.py`.

**Tests** (tous au vert) : modèle (59 lignes, 7 arènes + finale en haut, récompenses 5 à 45, récompense 50 portée par la finale), textes et TalkBack exacts (« Arène Athlète, super rare, verrouillée, débloquée au niveau 10 », « Gigachad, niveau maximum, verrouillé »…), raretés / couleurs / phrases des 8 rangs, **contrastes ≥ 4,5:1** (chiffre sur chaque couleur de rang et sur chaque arrêt du prisme, étiquette sur son fond à 14 %, phrases et info sur le fond), **migration et animation des arènes** (`onFirstLaunchOfThisVersionEveryReachedArenaIsMarkedSeen`, `anArenaAnimatesUntilItHasBeenSeenFullWhateverTheDelay`), valeurs de mouvement avec et sans animations, captures JVM ×1,0 / 1,3 / 1,5 / 2,0 (arènes centrées sans fond, rail derrière, tailles 104 / 88 / 156, couleurs de chaque rang par pixels, rail sans rien au-dessus de la finale, « 50 » dans le corps de la couronne, repère sous la récompense finale).

**Captures du téléphone (Pixel 8 Pro, ×1,3, `am start`)** : `docs/ref/parcours/4_01_arene_verrouillee.png`, `4_02_arene_rang_actuel.png`, `4_03_arene_depassee.png`, `4_04_finale_verrouillee.png`, `4_05_finale_atteinte.png` (+ `4_06`). Le téléphone est resté au niveau 50 (bouton « Réinitialiser l'XP » pour revenir en arrière).

**Mesures ±5 %** (`python3 -I docs/ref/tools/measure_arenes.py`, largeur de la forme / largeur d'image, capture JVM ×1,0 = valeurs de conception) :

| Mesure | Maquette | PushBlock | Écart |
|---|---|---|---|
| E1 forme verrouillée Athlète (104 / 412) | 0,2524 | 0,2426 | −3,9 % (OK) |
| E1 forme du rang actuel Civil (104 / 412) | 0,2524 | 0,2522 | −0,1 % (OK) |
| E1 forme d'un rang dépassé PNJ (88 / 412) | 0,2136 | 0,2135 | 0,0 % (OK) |
| E2 couronne verrouillée (156 / 412, ×1,15 à ×1,3) | 0,4354 | 0,4353 | 0,0 % (OK) |

Sur le téléphone à ×1,3 (attendu ×1,15 par `shapeScale`) : Civil 0,2902 pour 0,2903 attendu (0,0 %), Doomscroller dépassé 0,2455 pour 0,2456 (0,0 %), Athlète verrouillée 0,2790 pour 0,2903 (−3,9 %, la fleur à 6 pétales a une boîte englobante moins large que son rayon). Écart Athlète : forme de la fleur, pas de la taille.

**À noter** : à ×1,3 la ligne d'info (« Débloqué au niveau 10 · niveaux 10 à 19 ») et les phrases longues passent sur 2 lignes dans l'arène (limite de 2 lignes respectée ; la colonne de texte reste à droite du rail, marges 52 dp). L'haptique de révélation utilise `HapticFeedbackType.Confirm`. Non vérifié sur téléphone : le zoom / fondu / révélation animés (vérifiés en valeurs, pas à l'œil).

## 4. Phase 2b — collection de badges à paliers et feuilles de détail (changement de conception du 31/10/2026, remplace le texte initial)

**Constat avant de coder** : le §1ter (6 familles, 23 paliers) était une conception ; le moteur de la phase 1 avait encore les 8 anciens badges (`XpBadge`). La phase 2b implémente donc aussi le moteur des familles (voir 4.1), en plus de l'écran.

### 4.1 Moteur (`xp/BadgeFamilies.kt`, §1ter)
`BadgeFamily` (id, nom, couleur de métrique, icône, liée aux limites, unité, paliers, compteur) ; 6 familles, 23 paliers ; clé du journal `badge:<famille>:<n>` ; `XpEngine.badges` crédite chaque palier une seule fois (familles liées aux limites : appli éligible requise aujourd'hui) ; marqueur sans XP `week_no_joker:<lundi>` (semaine Lun–Dim close, aucun joker, ≥ 5 jours de données dont une appli éligible, lundi ≥ jour de départ) pour la famille « Sans joker » ; `XpState.tierDays`, `counters`, `streak` (la série vient des statistiques, posée par le dépôt) ; `XpBadge` supprimé ; file de snackbars = paliers (« Badge Pompes II · +75 XP »). Les anciennes clés `badge:first_free`… sont ignorées par la lecture.

### 4.2 Forme et couleurs
Hexagone arrondi (`BadgeHexShape`, sommet en haut, coins ronds, échelle uniforme) : aucune forme de rang n'est réutilisée. Icônes : Pompes `fitness_center`, Série `local_fire_department`, Semaines réussies `event_available`, Sans joker `style`, Journées complètes `task_alt`, Défis libres `bolt`. Couleurs des métriques de Progrès : teal `#43DCD0` (conteneur `#00867D`) pour Pompes et Défis libres, orange `#FFAD5C` (conteneur `#BE5B00`) pour les quatre autres ; icône sombre sur forme pleine (`MetricColors.onSeal`) ; famille sans palier : forme `#262728`, icône `#8A9190`.

### 4.3 Écran « Badges »
Ouvert par la puce « Badges · N / 23 » de l'en-tête (zone ≥ 48 dp ; `Screen.BADGES`, retour prédictif : `enableOnBackInvokedCallback` + `BackHandler`). Barre : flèche retour + « Badges ». « 5 paliers sur 23 » (18 sp), « +625 XP gagnés avec les badges » (14 sp, `#A9B1B0`). Grille 3 colonnes (2 à partir de ×1,5), sans fond de tuile. Tuile : hexagone 72 dp, pastille du chiffre romain du plus haut palier en bas à droite (absente si aucun palier ; fond = conteneur assombri de 15 % pour tenir ≥ 4,5:1), rangée de points (un par palier), nom 15 sp (2 lignes), « 340 / 500 » 13 sp ou « Complet ». Tap : `PbSheet` (forme + nom, puis un palier par ligne : romain, seuil « 500 pompes », « +75 XP », et à droite date + coche `#82DA8A`, ou barre + « 340 / 500 » pour le prochain, ou grisé). Rebond d'une tuile, une seule fois, quand elle a un palier jamais vu (`BadgeSeen`, migration au premier lancement : tout est marqué vu).

### 4.4 Feuilles du Parcours (`journey/ParcoursDetail.kt`)
Tap sur une ligne : haptique (`ContextClick`, `Reject` si verrouillée) + `PbSheet` : niveau atteint (date, XP totale), niveau à venir (XP restante), carte de progression (XP du jour par source, lue dans le journal), récompense (mystère, niveau, « Révélée quand elle sera disponible »), arène (rang, rareté, phrase, niveaux couverts, date ou niveau de déblocage). Élément verrouillé : tremblement horizontal (3 oscillations, ~300 ms, ± 6 dp). Tout est coupé si « Supprimer les animations » (l'haptique reste).

### 4.5 Vérifications
Captures JVM 1,0 / 1,3 / 1,5 / 2,0 (rien ne se coupe, 2 colonnes dès ×1,5), TalkBack exact (« Pompes, palier 2 sur 5, 750 sur 1 000 pour le palier 3 », « Défis libres, aucun palier, 0 sur 1 », « … complet »), contrastes ≥ 4,5:1 (icône sur forme, chiffre sur pastille, textes), tests du moteur (compteurs, idempotence, éligibilité, marqueurs `week_no_joker`, 23 paliers). **Retours visuels (2b, après les captures JVM)** : plus de pastille de chiffre romain sur les médailles (les chiffres restent dans la feuille) ; nom des tuiles sur 2 lignes réservées (`minLines = 2`) pour aligner la progression ; **un seul formatage des nombres** `xp/FrNumber.kt` (espace insécable U+00A0, « 750 / 1 000 », « 10 000 pompes », snackbars comprises) ; structure unique des feuilles `SheetBody` (poignée de `PbSheet`, contenu, 24 dp, « Fermer ») ; feuille de famille : 16 dp en-tête → liste, 12 dp entre paliers, palier en cours avec « 750 / 1 000 » à droite et barre en pleine largeur dessous ; feuille d'arène : visuel 64 dp avec halo (atténué + cadenas si verrouillée), pilule de rareté en couleur du rang, nom, phrase, niveaux, date ou déblocage ; feuille de niveau : « Atteint le 30 oct. » (`JourneyDates.short`), « 375 XP au total », petite forme 32 dp + « Rang Civil » ; feuille de progression : barre d'XP, séparateur fin et total en gras.

**Audit du retour (2b)** : tous les retours passent par `androidx.activity` (1.13.0) ; aucun `onBackPressed`, `onKeyDown(KEYCODE_BACK)`, `OnBackPressedCallback` ou `OnBackInvokedCallback` à la main. `targetSdk` = 37 : le retour prédictif est de toute façon actif côté système, `enableOnBackInvokedCallback="true"` ne change rien (Pixel 8 Pro en Android 17). Écran de blocage : `BlockActivity.kt:43` (`BackHandler { }`, page blocage), `:59` (`BackHandler { vm.showBlock() }`, défi → retour au blocage) ; défi libre / de blocage lancé dans l'appli : `FreeChallengeFlow.kt:142, 164, 173` (`onClose()`, défi abandonné comme avant), `:168` (`BackHandler { }`, choix de l'appli obligatoire) ; navigation : `MainActivity.kt:137` (parent, désactivé à l'onboarding de premier lancement), `:172` (détail Progrès), `MainShell.kt:110` (onglets → Accueil), `SettingsScreen.kt:100` (brouillon) ; feuilles : `PbComponents.kt:208` (`shouldDismissOnBackPress = dismissible`). Fiabilité du test `XpRepositoryMigrationTest` : écritures d'arrière-plan sérialisées dans l'ordre d'appel (`XpRepository.io`) + `flush()` déterministe.

**Arrêt obligatoire après les captures JVM** (écran Badges avec famille vide / partielle / complète, feuille d'une famille, deux feuilles du Parcours) ; puis installation, captures téléphone ×1,3, bilan.

### 4.6 Bilan de la phase 2b (31/10/2026)

**Fait** : moteur des familles (`xp/BadgeFamilies.kt`, 6 familles, 23 paliers, marqueurs `week_no_joker`, `XpState.tierDays`), `xp/FrNumber.kt` (format français unique, U+00A0), `xp/BadgeSeenRepository.kt` (rebond une fois), `journey/BadgeText.kt` et `journey/ParcoursDetail.kt` (textes purs), `ui/components/BadgeMedal.kt` (hexagone, icônes, points), `ui/screen/BadgesScreen.kt` (écran, tuiles, feuille d'une famille), `SheetBody` (structure commune des feuilles), feuilles du Parcours avec haptique et tremblement, puce « Badges · N / 23 », `Screen.BADGES`, bouton debug « Débloquer le prochain palier ». Correction de fiabilité : écritures DataStore du dépôt d'XP sérialisées dans l'ordre d'appel (`XpRepository.io`, `flush()`).

**Tests** : 615, tous au vert (suite complète lancée 5 fois de suite avant la validation visuelle : 5 × 611 tests, 0 échec).

**Téléphone (Pixel 8 Pro, ×1,3)** : `docs/ref/parcours/5_01_parcours_entete.png` (puce « Badges · 6 / 23 »), `5_02_ecran_badges.png`, `5_03_feuille_pompes_partielle.png`, `5_03_feuille_serie_partielle.png`, `5_04_feuille_famille_complete.png` (Pompes), `5_05_feuille_arene_athlete.png`, `5_06_feuille_niveau_atteint.png` (niveau 5 : le niveau 6 n'a pas de ligne, l'arène Civil en tient lieu), `5_07_feuille_progression.png`, `5_08_rang_athlete_atteint.png`. Rebond : `5_rebond_mesure.txt` (enregistrement d'écran sur l'appareil, une seule fois). Les paliers de test viennent du bouton debug : les compteurs restent à 0 (« 0 / 1 000 » sur Pompes), seuls les paliers sont écrits.

### 4.7 Corrections avant commit (31/10/2026)

**Axe des arènes et de la finale** : forme, halo, pilule, nom, lignes d'info et phrase sont centrés sur l'axe de la **colonne des cartes** (milieu de x = 80 et x = largeur − 16, soit 238 dp de la maquette × `largeur / 412`), pas sur l'écran ; la largeur max du texte est celle de la colonne. **Info d'arène sur deux lignes voulues** : « Débloqué au niveau 20 » / « Atteint le 31 oct. », puis « Niveaux 20 à 29 » ; **phrase à retour à la ligne équilibré** (`LineBreak.Heading`). **Puces sur une seule ligne** : « Niveau 15 » (icône cadeau) et « Badges 7 / 23 » (icône `military_tech` + chevron), `FlowRow` : elles passent à la ligne proprement à partir de ×1,5 ; TalkBack garde « Prochaine récompense au niveau 15 » et « Badges, 7 paliers sur 23 ». Tests : axe des cartes pour la forme, la pilule, le nom, les deux lignes et la phrase de deux arènes et de la finale à ×1,0 / 1,3 / 1,5 / 2,0, texte dans la colonne, pas de mot seul sur la 2ᵉ ligne, puces côte à côte à ×1,3. Captures téléphone ×1,3 : `docs/ref/parcours/6_01_entete_parcours.png`, `6_02_arene_verrouillee.png`, `6_03_arene_atteinte.png`, `6_04_finale.png`.

### 4.8 Ajustement de la finale (31/10/2026)

La finale est **au-dessus de la fin du rail** (rien ne l'encadre à gauche) : couronne, halo, pilule, nom, ligne, phrase **et** carte « Récompense finale » (largeur des autres cartes) sont centrés sur l'axe de l'**écran** ; les arènes restent centrées sur la colonne des cartes. **48 dp de vide** entre la carte et l'anneau de fin de rail ; halo 432 dp (+ 20 %) et plus intense (0,24) ; en haut de la liste, ≥ 32 dp entre le bas de l'en-tête et le haut visible du halo (calcul : `FinaleTopClearance` − fondu + 70 % du rayon du halo − demi-couronne). Tests : axe écran de la finale, axe colonne des arènes, 48 dp, 32 dp à ×1,0 / 1,3 / 2,0. Captures : `docs/ref/parcours/7_01_finale_verrouillee.png`, `7_02_finale_verrouillee_rail.png`, `7_03_finale_atteinte.png`. XP de test remise à 1 300 XP (niveau 10, 175 / 250, 7 paliers).

## 5. Phase 3 — badge de niveau de l'Accueil (proposition du 31/10/2026 ; VALIDÉE puis BRANCHÉE avec la disposition Liftoff : badge à gauche, titre centré, flamme sans fond à droite, tuile Niveau supprimée — voir PROJECT_STATE.md, UI-5c)

### 5.0 Corrections du 31/10/2026 (retour de Damien sur la première livraison) — EN ATTENTE DE VALIDATION
Référence ajoutée : `docs/ref/liftoff/06_rangee_haut.png` (1344 px de large : avatar + « Lv.40 » + barre, puis flamme + nombre comme élément séparé, puis monnaie et cloche). Ces six points remplacent, là où ils diffèrent, la disposition décrite en 5.2 (badge à gauche / titre centré / flamme à droite).

1. **Flamme à GAUCHE, à droite du badge ; le côté droit reste VIDE** (avatar du futur compte Google). La flamme est un élément **indépendant** du badge, jamais un groupe avec lui : zone tactile propre (≥ 48 dp, tap → Série vue J), sémantique TalkBack propre (« Série de N jour(s), ouvrir le détail »), pas de fond. **Espace badge → flamme** : mesuré sur la référence par script (distance entre la fin du badge, barre comprise, et le bord gauche de la flamme, rapportée à la largeur de l'image), puis converti sur la largeur de référence de nos tests (448 dp) : `espace_dp = espace_px_réf / 1344 × 448`, même proportion à toutes les échelles de police. « PushBlock » reste centré sur l'écran et s'abrège avec « … » sans chevaucher badge ni flamme.
   - **Risque connu** : le groupe de gauche (badge + espace + flamme) est plus large qu'avant. Sur 448 dp il devrait laisser la place au titre centré à ×1,3 (à vérifier par la mesure) ; si le titre ne tient plus centré, il se place dans l'espace restant (règle actuelle : jamais de chevauchement), et je le signale dans le tableau plutôt que de rogner l'espace mesuré.
2. **Barre d'XP SOUS la forme à toutes les échelles** (variante « dessous »), et non plus seulement dès ×1,5. Je génère les captures JVM ×1,0 / 1,3 / 1,5 / 2,0 des **deux variantes** (barre à droite = actuelle ; barre dessous = nouvelle) côte à côte dans `docs/ref/parcours/3/comparaison/` pour que Damien choisisse. Sur le téléphone j'installe la variante « dessous ». Contrainte : la rangée doit rester à 48 dp mini à ×1,0 (32 + 4 + 4 = 40 dp de contenu, donc rien ne grandit).
3. **Écran Progrès** : suppression de l'ancienne chip flamme de `TopRow` (le titre reste centré, rien d'autre ne change). Capture téléphone ×1,3 avant / après dans `docs/ref/progres/`. Les tests de `TopRow` éventuels sont adaptés ; aucun autre élément de l'écran n'est touché.
4. **Mesure du numéro dans la forme : vraie zone d'encre.** Le test JVM lit la capture Roborazzi (pixels), isole les pixels de la couleur du numéro (`rankOnColor`) à l'intérieur du cadre de la forme et en déduit la boîte d'encre réelle ; il vérifie une marge minimale (≥ 6 % de la forme) de chaque côté, à ×1,0 / 1,3 / 1,5 / 2,0, niveaux 10, 50 (couronne) et 120. L'estimation « 35 % de la boîte du texte » est supprimée. Même analyse en script (`docs/ref/tools/measure_home_top.py`) pour le tableau. Plus aucune vérification à l'œil.
5. **Tableau de mesures obligatoire** (Référence Liftoff / PushBlock / écart, tolérance ±5 %), calculé par `docs/ref/tools/measure_home_top.py` sur `06_rangee_haut.png` et sur nos captures Roborazzi, toutes grandeurs ramenées à la largeur d'écran (1344 px ↔ 448 dp) : hauteur de la rangée, taille de la forme, épaisseur de la barre, longueur de la barre, espace badge → flamme, taille de la flamme, taille du nombre. Un écart > 5 % est affiché tel quel, avec la valeur proposée pour le corriger ou la raison de le garder (par exemple : contrainte de 48 dp de zone tactile).
   - **Limite à connaître** : sur la référence, la barre passe sous le texte « Lv.40 » et déborde à droite de l'avatar ; chez nous il n'y a pas de texte « Niveau » (TalkBack le porte), la barre est donc comparée par épaisseur et longueur absolues, pas par position.
6. **Animation de la barre coupée sous « Supprimer les animations »** : test JVM avec `LocalMotionEnabled = false` et une mémoire `ShownXpMemory` contenant une valeur plus ancienne : la première composition donne déjà la valeur cible (aucun passage par la valeur précédente) ; avec `LocalMotionEnabled = true`, la même mémoire donne bien la valeur précédente au départ.

**Phases (un arrêt avec captures et tableau à chacune)** :
- **A** — script de mesure de la référence + tableau de départ ; flamme à gauche (indépendante, espace mesuré) ; deux variantes de la barre ; captures de comparaison ×1,0 / 1,3 / 1,5 / 2,0 ; sémantique TalkBack. Arrêt : Damien choisit la variante.
- **B** — variante retenue (par défaut « dessous ») installée ; Progrès sans chip flamme ; captures téléphone ×1,3 de l'Accueil et du Progrès (avant / après). Arrêt.
- **C** — mesure d'encre réelle (test + script), test d'animation, tableau final ; mise à jour de `PROJECT_STATE.md`. Arrêt.

#### Ajustements du 31/10/2026 (validation du plan)
1. La barre d'XP n'est PAS comparée à Liftoff (la leur est longue, épaisse, contourée ; la nôtre fait 4 dp, décidé). Elle est vérifiée contre la spec : 4 dp d'épaisseur ; en variante « dessous », longueur = largeur de la forme. Seuls l'espace badge → flamme, la taille de la flamme et celle du nombre sont comparés à la référence.
2. À ×1,3, « PushBlock » doit tenir en entier ; s'il s'abrège à ×1,3 dans l'une des variantes : arrêt et capture, sans rien rogner.

#### Décisions de design du 31/10/2026 (après la phase A)
- **Variante retenue : barre DESSOUS** (la variante « à droite » ne laissait jamais le titre centré).
- **Règle de la flamme (décision de design, remplace « 47,3 dp fixes du badge »)** : la flamme (flamme + nombre) est **centrée horizontalement dans l'espace libre entre le bord droit du badge (forme et barre) et le bord gauche du titre « PushBlock »**, avec **le même espace des deux côtés, à toutes les échelles** (encre à encre). Le titre reste centré sur l'écran. Il y a **au moins 16 dp entre la fin du nombre et le titre** ; si cela ne tient plus (×2,0), le titre se décale vers la droite jusqu'à retrouver 16 dp, jamais d'abréviation à ×1,3 (seulement si le titre ne tient plus en entier). En conséquence **l'espace badge → flamme n'est plus comparé à la référence Liftoff** (il est vérifié par la règle : égalité ±1 dp et ≥ 16 dp).
- **Correction de la référence** : `06_rangee_haut.png` a été prise à **×1,3**. Flamme, chiffre et flamme → nombre sont donc comparés à la capture **×1,3** de PushBlock (et non ×1,0). Conséquence : la taille du nombre passe de 19 sp à **14,5 sp** (chiffre de 13,3 dp à ×1,3 ; à ×1,0 il fait 10,3 dp).
- Marges d'encre (mesurées sur les captures) prises en compte par la mise en page : chiffre « 1 » ≈ 0,16 em à droite, « P » du titre ≈ 0,08 em à gauche (sans elles l'écart gauche/droite montait à 4–7 dp).

#### Décisions de design du 31/10/2026 (suite : taille de la série, phase C)
- **Loi d'échelle de la flamme** : la flamme et l'espace flamme → nombre suivent l'échelle de police avec **la même loi que la forme du badge** : `shapeScale(fontScale)` = `(1 + (fontScale − 1) × 0,5)` borné à [1 ; 1,4]. Le nombre suit en sp (échelle complète). Valeurs à ×1,0 avant facteur : icône 28,7 dp, marge d'encre gauche 4,8 dp, flamme → nombre 2,6 dp (calées pour qu'à ×1,3 l'icône fasse 33 dp avec le facteur 1,15 ; voir `HomeTopRowDims`). Zones tactiles ≥ 48 dp et marge ≥ 16 dp nombre → titre restent fixes.
- **Taille de la série : `SerieScale = 1,15`** (flamme et nombre ensemble, proportions inchangées entre eux). Comparaison faite : `docs/ref/parcours/3/taille_serie/` (actuelle, +15 %, +30 %, à ×1,3 et ×2,0). **Référence du tableau** : pour la flamme et le nombre, la référence devient **Liftoff × 1,15** (décision de design SerieScale ; notée dans l'en-tête de chaque tableau) ; les autres lignes restent comparées à Liftoff ou à la spec. À ×1,3 : flamme hauteur 27,7 / 28,0 (−1,1 %), largeur 25,3 / 24,5 (+3,3 %), chiffre 15,7 / 15,3 (+2,2 %), flamme → nombre 11,7 / 11,5 (+1,4 %).
- **Correction du rapport flamme / nombre (01/11/2026)** : la première version du 1,15 donnait une flamme +17 % mais un chiffre seulement +10 % (13,3 → 14,7 dp). Cause : la conversion sp → px d'Android est **non linéaire** (agrandissement de police moindre pour les grands textes : à ×1,3 le nombre passait de ×1,30 à ×1,24 puis ×1,20 en grossissant), alors que la flamme (en dp, `shapeScale`) grossit linéairement. Le facteur est maintenant appliqué à la taille du nombre DÉJÀ convertie en px (`NumberSp.sp.toPx() × SerieScale`, `toSp()` en retour), idem pour les marges d'encre (tailles réelles en px, `NumberInkEndEm` recalé de 0,16 à 0,205 em). Résultat à ×1,3 : flamme 23,7 → 27,7 dp (+16,9 %), chiffre 13,3 → 15,7 dp (+17,5 %) ; rapport icône / police constant (1,723 / 1,726 / 1,727 pour les facteurs 1,00 / 1,15 / 1,30, test `numberAndFlameKeepTheirProportionWhenSerieScaleChanges`). L'écart résiduel de ~0,6 point sur la hauteur de la flamme est l'arrondi à 1 px (1/3 dp) de la mesure. Les autres règles (espaces égaux ±1 dp, ≥ 16 dp, barre 4 dp, titre entier) tiennent à toutes les échelles.
- **Cas le plus large** (niveau 50 + série 365, ×1,0 / 1,3 / 1,5 / 2,0 ; captures `docs/ref/parcours/3/cas_large/`) : titre entier, espaces égaux, ≥ 16 dp (16,0 dp exactement à ×2,0 pour le niveau 10), zones tactiles disjointes, tests verts.
- **Mesure d'encre du numéro (phase C)** : le test `LevelBadgeTest` lit les pixels de la capture (fond hors forme repéré par remplissage depuis le cadre, intérieur érodé de 2 px, encre = pixels nettement plus sombres que le remplissage) et exige ≥ 6 % de la largeur de la forme entre l'encre et le cadre. Cette vraie mesure a révélé que la couronne (niveau 50) n'avait que 4,5 % à ×2,0 et le niveau 120 5,97 % : plafonds du numéro abaissés (couronne 0,38 × forme, 3 chiffres 0,36 × forme). Marges relevées ensuite : 6,7 % au minimum (niveau 50, ×2,0) ; niveau 10 : 24 à 28 %. Détail : `docs/ref/parcours/3/rapport_encre.txt`. Le script `measure_home_top.py` applique le même algorithme (sur la bbox d'encre de la forme, donc un peu plus bas).
- **Animation** : `HomeLevelAnimationTest` (JVM) : sous « Supprimer les animations » (`LocalMotionEnabled = false`) la valeur cible est posée dès la première composition et aucune valeur intermédiaire n'est jamais affichée, même avec une valeur plus ancienne en mémoire ; avec les animations la barre part de la dernière valeur affichée (même niveau) ou de 0 (niveau changé) ; mémoire de l'Accueil distincte de celle de l'en-tête du Parcours.
- Tableau final : `docs/ref/parcours/3/tableau_final.txt`.

#### Phase A — FAITE (31/10/2026) ; chiffres ci-dessous = première livraison, remplacés par les « Décisions » plus haut et par le tableau régénéré
- Mesures de la référence par `docs/ref/tools/measure_home_top.py ref` (1 px = 1/3 dp) : espace fin du badge → flamme 47,3 dp (142 px, ne sert plus de cote), flamme **21,3 × 24,3 dp** d'encre, chiffre « 1 » **13,3 dp** de haut, flamme → nombre 10 dp (référence ×1,3). `HomeTopRowDims` : icône 33 dp, nombre 14,5 sp, flamme → nombre 3 dp, marge minimale 16 dp.
- **Tableau régénéré (variante dessous, `tableau_mesures.txt`, ×1,0 / 1,3 / 1,5 / 2,0)** : à ×1,3 flamme hauteur 24,3 / 23,7 (−2,7 %), largeur 21,3 / 21,7 (+1,6 %), chiffre 13,3 / 13,3 (0,0 %), flamme → nombre 10,0 / 10,3 (+3,3 %) ; règle d'égalité des espaces : 39,3 / 40,3 dp à ×1,3 (écart ≤ 1,3 dp à toutes les échelles) ; nombre → titre ≥ 16 dp à toutes les échelles (22,3 dp au minimum, à ×2,0) ; barre 4 dp et longueur = largeur de la forme : OK ; titre jamais abrégé et centré sur l'écran à toutes les échelles (le décalage vers la droite ne se déclenche pas, même à ×2,0). Aucune ligne hors tolérance.
- Flamme à gauche, élément indépendant (zone tactile et sémantique propres, test de non-recouvrement des zones), côté droit vide. Tableaux complets (variante dessous, ×1,0 / 1,3 / 1,5 / 2,0) : `docs/ref/parcours/3/comparaison/tableau_mesures.txt` ; captures régénérées avec la règle de la flamme : `comparaison_x*.png` (les deux variantes l'une sous l'autre, pour mémoire) et `home_dessous_x*_L10.png` ; rapport des deux variantes : `rapport_variantes.txt`.
- Limites : la hauteur d'encre de la forme est ~3 % sous son cadre (forme en fleur) ; la mesure d'encre du NUMÉRO dans la forme reste l'estimation provisoire jusqu'à la phase C ; la référence Liftoff est comparée à ×1,0 seulement (taille de police par défaut présumée).

### 5.1 État des lieux
- **Aujourd'hui** le niveau n'apparaît que par la **tuile « Niveau »** (`HomeTileId.LEVEL`, `home/HomeLayout.kt:7`) : page 2 du carrousel dans la disposition d'origine (`HomeLayout.kt:141`, anneau hebdomadaire, 1ʳᵉ tuile). Texte construit par `HomeTiles.level` (`home/HomeTiles.kt:104`) : valeur « 175 / 250 », libellé « Niveau 10 · XP », icône drapeau (`ui/components/HomeTile.kt:88`), `rewarded` si le niveau a été atteint aujourd'hui ; tap → `onOpenJourney()` (`ui/screen/HomeScreen.kt:180`, branché sur `Tab.JOURNEY` en `MainShell.kt:135`). Elle n'est visible qu'en balayant le carrousel jusqu'à la page 2 : **pas visible en permanence**.
- **Rangée du haut** : `TopRow` (`HomeScreen.kt:259-`, 48 dp) = chip flamme à gauche, « PushBlock » centré (7 appuis = outils développeur), coin haut-droit libre. `TopRow` est aussi utilisée par l'écran Progrès (`ProgressHubScreen.kt:79`), qui ne montre pas le badge.
- Référence : `docs/ref/liftoff/01_niveau_en_haut.jpeg` (avatar + « Lv.39 » + barre fine en haut à gauche ; la forme fait ≈ 70 px sur 897, soit 0,078 de la largeur).

### 5.2 Proposition
- **Badge de niveau** (`ui/components/LevelBadge.kt`, déjà écrit, **pas encore branché sur l'Accueil**) : forme du rang (couleur du rang, prisme pour Gigachad) de **32 dp** (× `shapeScale` : 37 dp à ×1,3) avec le niveau dedans (14 sp, 11 sp à 3 chiffres), **barre d'XP bleue de 4 dp** (`#A8C7FA` sur `#2A2B2C`, 36 dp de long) **à droite** de la forme, dans `TopRow`, **à droite de la chip flamme** (le coin haut-droit reste libre). Zone tactile ≥ 48 dp, aucun texte « Niveau ». Hauteur de la rangée : minimum 48 dp (inchangée à ×1,0 et ×1,3).
- **Grandes polices** : à partir de **×1,5** la barre passe **sous** la forme (même largeur qu'elle), et « PushBlock » passe de centré à **aligné à gauche dans l'espace restant** (il s'abrège avec « … » plutôt que de chevaucher le badge ou la flamme). Testé jusqu'à ×2,0 avec une série à 3 chiffres.
- **Tap** : ouvre l'onglet Parcours (`onOpenJourney`, qui ouvre déjà la liste **centrée sur la position actuelle**) avec haptique légère (`ContextClick`).
- **Animation** : la barre part de la valeur précédemment affichée (`rememberShownFraction` + mémoire de processus dédiée, comme l'en-tête du Parcours) quand on revient sur l'Accueil après un gain d'XP ; posée directement si « Supprimer les animations ».
- **TalkBack** : un seul élément, rôle bouton, « Rang Athlète, niveau 10, 175 sur 250 XP, ouvrir le Parcours » (+ `progressBarRangeInfo`).
- **Tuile « Niveau » du carrousel : je propose de la SUPPRIMER** (doublon). Elle n'apporte que « 175 / 250 », déjà visible dans l'en-tête du Parcours et dans la feuille de la carte de progression (et lisible par TalkBack sur le badge). Conséquences : retrait de `HomeTileId.LEVEL` (catalogue de l'écran « Modifier l'accueil », `HomeTiles.level`, icône, aperçus) ; **disposition d'origine** : la page 2 reçoit `WEEK_PUSHUPS` à la place (anneau hebdomadaire : moyenne d'écran, défis du jour, pompes de la semaine) ; **dispositions déjà enregistrées** : le décodeur transforme déjà une tuile inconnue en emplacement vide, donc l'utilisateur voit un emplacement libre à remplir (aucune migration). Autres choix possibles : **garder** la tuile (doublon, mais info chiffrée visible) ou la **transformer** en tuile « XP du jour » (hors périmètre ici).

### 5.3 Vérifications
Captures JVM ×1,0 / 1,3 / 1,5 / 2,0 (`docs/ref/parcours/3/home_level_x*_L10.png`, rangée du haut seule ; Gigachad et niveau à 3 chiffres testés) ; assertions : le badge ne touche ni le titre ni l'écran, zone ≥ 48 dp, forme ≥ 32 dp, barre de 4 dp, barre à droite de la forme à ×1,3 et dessous dès ×1,5 ; sémantique TalkBack exacte ; proportion forme / largeur d'écran 32 / 448 = 0,071 contre 0,078 sur Liftoff (écart 9 %, en raison de la grille 448 dp). Après validation : branchement sur l'Accueil, retrait de la tuile, captures téléphone ×1,3 (Accueil + tap → Parcours).

## 6. Phase 4 — montée de niveau (avec ouverture animée du cadeau)

- Écran plein écran `LevelUpScreen` (nouveau composable, `ui/screen/LevelUpScreen.kt`), inspiré de `04` et `05` : fond assombri (scrim), « Niveau N » qui apparaît (grosses lettres espacées, accent **bleu** sur le chiffre, équivalent de « LEVEL UP ! »), **forme du rang** en grand avec **halo** ; **quand le niveau franchi ouvre un rang : écran renforcé** (nom du rang en grand, forme qui change de l'ancien rang au nouveau, halo plus large, haptique plus marquée), ligne récompense (« ? » si un niveau à récompense a été franchi), bouton « Continuer » qui apparaît en dernier. Séquence : scrim (~250 ms) → titre → badge avec rebond et halo qui pulse → bouton en fondu. Sans animations : état final directement.
- **Plusieurs niveaux d'un coup** : un seul écran, niveau final ; la récompense = « ? » si au moins un niveau à récompense a été franchi.
- **Mécanisme** : `lastAckLevel` (DataStore). L'écran s'affiche quand `niveau dérivé > lastAckLevel`, donc robuste aux crédits de minuit, aux plusieurs niveaux, aux redémarrages ; « Continuer » écrit `lastAckLevel`.
- **Moment (décision Q11)** : l'écran ne s'affiche **jamais pendant** un défi ni son écran de fin ; il s'affiche **au retour sur l'Accueil** (coque `Screen.HOME` visible, appli au premier plan).
  - défi libre, ou défi de blocage lancé depuis l'Accueil : au retour sur l'Accueil, après l'écran de fin ;
  - défi de blocage déclenché depuis une appli bloquée (activité de blocage) et crédit de minuit : à la prochaine ouverture de PushBlock (hôte posé dans `MainActivity`, jamais dans l'activité de blocage, donc jamais entre le défi et le retour à l'appli bloquée).
- `CelebrationHost` est remplacé par un `LevelUpHost`. Palier de badge obtenu : `PbSnackbar` « Badge Pompes II · +75 XP » (§1ter) ; plus aucun badge sur le chemin, donc plus d'animation de nœud pour eux.
- **Récompense de niveau** : quand un des niveaux franchis porte une récompense (multiple de 5), l'écran de montée de niveau affiche un **cadeau** (l'icône de récompense en grand) qui **s'ouvre en animation** (couvercle qui se soulève, éclat, rebond), puis « Récompense mystère » tant qu'elle n'est pas codée ; sans récompense, pas de cadeau. Coupé sous « Supprimer les animations » : le cadeau apparaît ouvert d'emblée.
- Vérification : outil développeur « Simuler une montée de niveau » (1 niveau, plusieurs niveaux), captures en séquence (début, badge, final) comparées aux trois références avec le script de mesure (Q10) ; un test réel : 10 pompes libres franchissant un niveau (poussé via « Ajouter N XP » juste sous le seuil).

## 7. Risques

| Risque | Mitigation |
|---|---|
| KSP absent / incompatible avec Kotlin 2.3.20 ; build plus lourd sur 7 Go | spike en début de phase 1 ; repli DataStore derrière la même interface |
| Tests DAO en JVM | spike ; sinon tests du moteur seuls + contrôle sur le téléphone |
| `lastAckLevel` et reconstruction future : une reconstruction pourrait faire monter le niveau d'un coup | la reconstruction réinitialise `lastAckLevel` à l'XP reconstruite (sans fête) ; noté dans `XpRebuild` |
| Date de l'appareil modifiée (jours « clos » par un changement d'horloge) | le rattrapage ne crédite que des jours **figés** par `freezePastDays`, qui s'appuie sur la même date que les stats ; je ne renforce pas l'anti-horloge ici (le risque était déjà là pour la série) |
| Libellés qui croisent le chemin à ×1,3 | hauteur de ligne dépendante du contenu, repli décrit en 3.4, jugé sur capture |
| Pointillés irréguliers aux jonctions | contrôle par le script de mesure, calage de phase si besoin |
| Pas de captures à d'autres échelles | tu en fournis, ou on valide à ×1,3 seulement |
| `MaterialShapes.Gem` / `Arch` sont expérimentales (`ExperimentalMaterial3ExpressiveApi`) et pourraient changer | opt-in localisé dans `ParcoursNodes.kt` ; repli : la forme par `RoundedPolygon` de `androidx.graphics:graphics-shapes` (déjà dans le projet) |
| Remplacer les 8 badges touche le moteur, l'état, la file de snackbars, le panneau debug et ~40 tests | un seul `BadgeFamily` déclaratif, tests écrits avant le code, un build complet à chaque étape ; données de test du téléphone : « Réinitialiser l'XP » |
| Familles liées aux limites très difficiles pour un usage « moyen » (un défi de blocage par semaine suffit à tout casser) | voir la simulation §1ter : seul le profil assidu obtient 23 / 23 en un an ; à ajuster après usage réel si ça décourage |

## 8. Décisions (réponses de Damien, 31/10/2026) et questions d'origine

| # | Décision |
|---|---|
| 1 | Plafond défi libre relevé à **200 XP/jour** ; paliers 1–50 à 2 XP, 51–100 à 1 XP, au-delà 0,5 XP ; cumul en demi-XP sur la journée, arrondi inférieur à l'écriture. Note : avec ces valeurs le plafond est atteint à **200 pompes** (pas 300 ; voir §1.2), constante `FREE_DAILY_CAP_XP` |
| 2 | Nœuds mystère aux niveaux 5, 10, 15 … 50 ; pas de récompense aux autres niveaux |
| 3 | Départ propre : 0 XP, rien de rétroactif ; séries et « semaine sans joker » ne comptent que les jours ≥ jour de migration |
| 4 | Jour sans ligne de stats : pas de +15 |
| 5 | Niveaux teal `#43DCD0` / `#00867D`, défi libre teal, sans joker orange ; plus de bleu ni de vert |
| 6 | (b) `PbSnackbar` « Badge … · +N XP » si l'appli est ouverte + animation du nœud à la visite suivante du Parcours |
| 7 | L'animation attend que le nœud soit visible et n'est marquée jouée qu'à ce moment |
| 8 | Le chemin s'arrête au niveau 50, l'en-tête continue au-delà |
| 9 | Titre « Parcours » supprimé |
| 10 | Mesures ±5 % normalisées par la largeur d'écran : badge de niveau en grand, rapport halo / badge, taille du titre, marge et hauteur du bouton (Liftoff 04 et 05) ; taille de la forme de niveau de l'en-tête du Parcours (02). Pas de ±5 % pour l'épaisseur de la barre ni pour l'Accueil (fine barre et cookie voulus) |
| 11 | Montée de niveau jamais pendant un défi ni son écran de fin : au retour sur l'Accueil ; défi de blocage depuis une appli bloquée : prochaine ouverture de PushBlock |
| 12 | Objectif du jour crédité dès qu'il est atteint, une fois par jour, pompes de blocage ET libres ; seuil = max(objectif en début de journée, objectif actuel) |
| 13 | « +N XP » sur l'écran de fin avec la valeur réelle ; mention courte si réduite : « XP réduite après 50 pompes » / « plafond du jour atteint » |
| 14 | `KNEE_PUSHUP` ajouté ; `unlockLevel` et « Débloque le squat » supprimés |
| V | Vérifications : jamais de changement de police ni de densité sur le téléphone ; autres échelles par tests de capture JVM (Roborazzi) ; TalkBack par tests de sémantique Compose ; `ANIMATOR_DURATION_SCALE` derrière une fonction injectable, deux cas testés ; contrôles finaux à la main par Damien (§3.7, §4) |

### Décisions du 31/10/2026 (changement de conception) et questions ouvertes

| # | Décision |
|---|---|
| B1 | Les badges quittent le chemin : collection à 6 familles / 23 paliers (§1ter), phases 2a″ → 2b → 3 → 4 (État) |
| B2 | Placement des badges après les niveaux 2, 5, 8, 10, 13, 18, 22, 40 : **caduc** (validé le 31/10, remplacé par B1) |
| B3 | Chemin = niveaux 1–50 + nœud récompense après chaque multiple de 5 ; gemme ou arche à choisir sur capture JVM ; icône `featured_seasonal_and_gifts` ; obtenu `#7FCFFF` ; contenu « Récompense mystère » (§3ter) |
| B4 | Anciens badges du téléphone = données de test, pas de migration |

| B5 | **Voie à rail (31/10/2026)** : chemin en S, nœuds cookie, arche et dégradé abandonnés ; rail vertical, cartes tonales, huit rangs (Doomscroller, PNJ, Civil, Athlète, Machine, Master, Légende, Gigachad), XP en bleu Google, puces Récompense / Badges, bannières de rang (§3quater). Phases : 2a‴ remplace la 2a″ côté écran ; 2b, 3 et 4 conservées |

Questions ouvertes de la voie à rail : voir §3quater.10. Questions précédentes (réponses du 31/10 : 1 = en 2b, 2 = semaine Lun–Dim close, 3 = palier acquis, 4 = un défi libre par réussite, 5 = arête `#46728C` (abandonnée avec le nœud), 6 = difficulté validée). Rappel des questions précédentes :
1. **Entrée « Badges · N / 23 »** dans l'en-tête : en 2b avec la collection (par défaut) ou dès la 2a″ avec un N provisoire ?
2. **« Sans joker »** = semaine Lun–Dim close, aucun joker, au moins 5 jours de données dont 5 éligibles (par défaut). Plus simple : 7 jours sans joker d'affilée sans tenir compte du calendrier ?
3. **Série** : la série **courante** atteint le seuil (un palier déjà obtenu le reste si la série retombe) ; Série IV = 365 jours (la série n'est pas bornée par les 400 jours de stats : elle est recalculée tant qu'elle dure).
4. **Défis libres** = nombre de défis (une série de plusieurs séries = 1 défi), comme le compteur de l'objectif de la semaine.
5. **Arête du bleu récompense** `#46728C` proposée (tu n'as donné que le remplissage `#7FCFFF`).
6. **Profils de la simulation** : ils obtiennent peu de paliers de limites (moyen 15 / 23, léger 9 / 23, assidu 23 / 23 en 365 jours). Normal ? C'est la conséquence d'un défi de blocage hebdomadaire.

### Questions d'origine (pour mémoire)

1. **Palier « au-delà de 100 pompes à 25 % »** : le plafond de 150 XP est atteint pile à la 100ᵉ pompe libre (50×2 + 50×1), donc ce palier ne sert jamais. Garde-t-on (a) tel quel, (b) un plafond plus haut (par ex. 175 XP pour que le palier compte), (c) pas de palier à 25 % ? Je recommande **(a)** : plafond clair, aucune ligne de code morte à expliquer à l'utilisateur.
2. **Quels niveaux ont une récompense ?** Je propose 5, 10, 15 … 50 (10 nœuds), dont 10/20/30/40/50 pour la Réparation de série. Sinon un nœud mystère à chaque niveau (50 nœuds, chemin très long) ?
3. **Séries et « semaine sans joker » au démarrage** : ton historique actuel contient déjà des jours sous les limites. Départ propre (seuls les jours ≥ jour de migration comptent, donc pas d'XP gratuite au premier lancement) ou série réelle prise en compte ? Je recommande le **départ propre**, cohérent avec « 0 XP au départ ».
4. **Jour sans ligne de stats** (appli non ouverte / téléphone éteint) : +15 ? Je recommande **non** (seuls les jours avec stats et figés rapportent), sinon un trou de données rapporte de l'XP.
5. **Couleur des niveaux** : teal `#43DCD0` / `#00867D` (comme « Pompes »). Le bleu du défi libre et le vert du sans joker disparaissent (défi libre = teal, sans joker = orange). OK ?
6. **Célébration d'un badge** : la feuille actuelle disparaît. Que faire en dehors du Parcours : (a) rien, le nœud s'anime à la prochaine visite du Parcours (seul retour), (b) une snackbar M3 « Badge Série de 7 jours · +50 XP » si l'appli est ouverte. Je recommande **(b)** en plus de l'animation.
7. **Nœud obtenu mais hors de l'écran** à l'ouverture du Parcours : l'animation attend qu'il entre dans la zone visible (et n'est marquée jouée qu'alors). OK ? Alternative : faire défiler jusqu'à lui.
8. **Au-delà du niveau 50** : le chemin s'arrête au nœud « Niveau 50 », l'en-tête continue (Niveau 51, XP). OK ?
9. **Titre « Parcours »** centré en haut : conservé au-dessus de l'en-tête, ou remplacé par l'en-tête de niveau (plus compact) ? Je recommande de le **supprimer** (le nom de l'onglet est dans la barre du bas), ce qui laisse plus de place au chemin à ×1,3.
10. **Portée du « ±5 % »** : les références Liftoff sont une autre appli (919×2048, design différent). Je propose de mesurer, normalisées par la largeur d'écran, uniquement les proportions que tu veux voir reprises : (4 et 5) taille du badge de niveau en grand, rapport halo / badge, taille du titre, marge et hauteur du bouton ; (2) taille de la forme de niveau et épaisseur de la barre de l'en-tête ; (1) forme de niveau + barre en haut de l'Accueil. Mais tu as demandé une « fine barre » pour l'Accueil et un cookie (pas un hexagone), donc ces deux dimensions ne sont pas à ±5 % de Liftoff. Valides-tu cette liste ?
11. **Défi de blocage lancé depuis l'Accueil** (tuile « Appli bloquée ») : il tourne dans `MainActivity`, pas dans l'écran de blocage. Je le traite comme un défi de blocage (montée de niveau au retour sur l'Accueil, pas pendant l'écran de fin). OK ?
12. **Objectif pompes du jour** : crédité dès qu'il est atteint, une fois par jour, avec l'objectif en vigueur à ce moment ; il compte les pompes de blocage ET libres. À confirmer.
13. **XP sur l'écran de fin d'un défi libre** : j'y affiche « +N XP » (la valeur réelle, dégressive), pas seulement les pompes. OK ?
14. **Exercices non implémentés** : j'ajoute `KNEE_PUSHUP` à `Exercise` et je supprime `unlockLevel` / « Débloque le squat ». Aucune autre trace du squat dans l'UI.

## 9. Documents à mettre à jour (à chaque phase)

`docs/DESIGN.md` (sections Parcours et Niveaux et badges, tuile Niveau de l'Accueil), `docs/PROJECT_STATE.md` (état, nombre de tests), ce plan (cases et réponses).
