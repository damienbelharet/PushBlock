# Plan — Chantier Typographie (étape 1 : inventaire et captures AVANT)

Date : 01/11/2026. Rien n'est modifié dans l'appli (seul ajout : le test de capture `app/src/test/kotlin/com/pushblock/app/typographie/TypographieCaptureTest.kt`). En attente de ta validation avant l'étape 2.

## 0. Question préalable : d'où vient « 0 min (plafond atteint) »

Ce n'est PAS seulement le panneau développeur : il existe **deux plafonds distincts** dans le code.
- **Plafond de minutes (réel)** : `FreeChallenge.DAILY_CAP_MS = 30 min` gagnées par jour (`block/FreeChallenge.kt`). `gainMs` renvoie 0 quand `remainingMs <= 0`, et `FreeChallenge.gainLabel(0)` produit « 0 min (plafond atteint) » (feuille « Défi libre » : chaque choix l'affiche une fois les 30 min atteintes). Dans le vrai flux, `FreeChallengeFlow.kt:212` met le même titre sur l'écran de fin quand `gainedMs <= 0` et que `remainingMs(freeCreditMs) <= 0`.
- **Plafond d'XP (réel aussi)** : 250 XP/jour, dégressif (`XpRules`). C'est lui qui donne la mention « Plafond du jour atteint » (`XpReduction.CAP`, via `gain?.reduced`) et « +0 XP ».
- **Scénario du panneau développeur** (`mouvement/ResultView.kt:48`) : le titre est une **chaîne écrite en dur** (`staticHeadline = "0 min (plafond atteint)"`, minutes = null) avec `XpReduction.CAP`. Il montre donc les deux plafonds en même temps, ce qui est une combinaison possible mais pas la seule : dans la réalité, on peut avoir le plafond de minutes sans le plafond d'XP (et inversement : le titre reste alors « +N min sur X » ou « Défi libre réussi »).

Donc le « 0 min » vient d'une vraie limite de minutes dans le code, indépendante du plafond d'XP ; le panneau ne fait que la figer.

## 1. Constats sur la police (à lire avant l'inventaire)

1. **Comment Google Sans Flex est chargée aujourd'hui** : embarquée, pas téléchargeable. Fichier `app/src/main/res/font/google_sans_flex.ttf` (3,9 Mo, police variable, axes `opsz 1–144`, `wdth 25–151`, `wght 1–1000`, `ROND 0–100`, `slnt`), chargé par `R.font.google_sans_flex` dans `flex(wght, rond, opsz, wdth)` (`ui/theme/Type.kt`) qui crée une `FontFamily` à UNE seule `Font` avec `FontVariation.Settings`. Aucune `GoogleFont`/`fontProvider`, aucun accès réseau : elle s'affiche hors ligne et au premier lancement. (Le canevas `RingGauge` la charge aussi par `ResourcesCompat.getFont`.) DESIGN.md dit encore « ne pas embarquer de police » : à corriger à l'étape 3.
2. **Roboto en dur** : `PushBlockTypography` (12 styles Material) et `PbText` (4 styles) utilisent `FontFamily.Default`. Sur ce téléphone, `Default` = Roboto (pas Google Sans). Tous les écrans qui n'ont pas de `HealthBody` / `HealthListValue` explicite héritent donc de Roboto. Autres cas : `DetectorTestScreen` (3 `FontFamily.Monospace`, écran de test), `BlockOverlay` (vues classiques du plan B, `Typeface` système).
3. **Piège à éviter à l'étape 2 (graisses)** : chaque `flex(...)` ne crée qu'UNE fonte à graisse fixée (`FontWeight.Normal` + `wght` figé). Si on met simplement cette famille dans `PushBlockTypography`, tout `fontWeight = Medium / SemiBold / Bold` (très fréquent : Réglages, Accueil, barre du bas, blocage, compteur 128 sp en Bold) serait rendu en **gras synthétique** ou ignoré. La famille de l'appli devra donc contenir **une `Font` par graisse** (100…900, chacune avec son `FontVariation.weight`) et `ROND = 100`, plus `opsz` / `wdth` fixés comme dans DESIGN.md. Les familles `Health*` du Parcours (graisses fixes, ajustées sur les captures Health) restent telles quelles : « mêmes graisses et axe ROND 100 que le Parcours ».
4. **Chiffres à chasse fixe (`tnum`)** : la police les supporte. La table GSUB contient la fonctionnalité `tnum` ; à l'instance par défaut, les 10 chiffres passent tous à 1290 unités (sur 2000), alors que sans `tnum` « 1 » = 735 et « 8 » = 1102. Vérification sur pixels (largeur de « 1 » = largeur de « 8 » rendus par l'appli) prévue à l'étape 2 ; je m'arrête si elle échoue.

## 2. Inventaire des écrans et police actuelle

Comptes tirés du code (`Text(` / familles `Health*` / familles par défaut). « Roboto » = `FontFamily.Default` via `PbText` ou `MaterialTheme.typography`.

| Écran / élément | Fichier | Police actuelle | Capture AVANT |
|---|---|---|---|
| Accueil : ligne du haut (badge niveau, flamme, « PushBlock »), phrase, boutons « Défi libre » / « Joker », « Temps restant », « Objectifs » | `HomeScreen.kt` (8 `Text`, 0 `Health*`) | **Roboto** | `accueil_x*` |
| Accueil : anneau et tuiles (« 0 min », « Écran du jour », « Pompes »…) | `RingGauge.kt`, `HomeTile.kt` | Google Sans Flex (`Health*`) | `accueil_x*` |
| Carte d'alerte « Protection désactivée » / notifications | `AlertCard.kt` (4, 0) | **Roboto** | `accueil_x*`, `cartes_objectifs_x*` |
| Cartes d'objectifs | `HomeModules.kt` (4, 0) ; sous-vues `WeekObjectiveViews.kt` | titres **Roboto**, jours de la semaine Google Sans Flex | `cartes_objectifs_x*` |
| Personnalisation de l'Accueil | `EditHomeScreen.kt` (9, 0) | **Roboto** | non capturé (voir §4) |
| Feuille « Défi libre » (3 choix, plafond) | `FreeChallengeFlow.kt` (11, 0) | **Roboto** | `defi_libre_feuille_x*`, `defi_libre_feuille_plafond_x*` |
| Feuille « Où mettre ton temps ? », écran de repos entre séries | `FreeChallengeFlow.kt` (privés) | **Roboto** | non capturé (voir §4) |
| Écran de fin du défi libre | `FreeChallengeResultScreen.kt` | Google Sans Flex (phase 2) ; bouton « Terminer » : paramètre `fontFamily` | déjà couvert par `docs/ref/mouvement/fin_defi/` |
| Écran de blocage « Temps écoulé » + boîte de confirmation du joker | `block/BlockScreens.kt` (13, 0) | **Roboto** | `blocage_x*` |
| Écran de défi (compteur 128 sp Bold, « sur N », sélecteur FACE/PROFIL, message) | `block/BlockScreens.kt` | **Roboto** | `defi_sans_camera_x*` (écran « Autoriser la caméra ») ; l'écran avec caméra n'est pas capturable en JVM |
| Surcouche de blocage (plan B, vues classiques) | `service/BlockOverlay.kt` | Typeface système (hors Compose) | non capturable ; à traiter à part |
| Onboarding (5 pages) | `PermissionsScreen.kt` (9, 0) | **Roboto** | `onboarding_depart_x*` (1re page), `onboarding_reprise_x*` |
| Réglages (+ sélecteur d'applis, boîtes de dialogue) | `SettingsScreen.kt` (37, 0) | **Roboto** | `reglages_x*` (haut de page) |
| Barre du bas (libellés des 4 onglets) | `MainShell.kt` | **Roboto** | visible sur `accueil_x*`, `reglages_x*`, `barre_du_bas_progres_x*` |
| Boutons partagés `PbPillButton`, `PbWideButton`, `PbCard`, `PbBadge` | `PbComponents.kt` (4, 0) | **Roboto** (sauf « Terminer » de l'écran de fin) | visibles dans les captures ci-dessus |
| Parcours, Badges, Progrès (hub, détail, objectif), snackbar, arènes | `JourneyScreen`, `BadgesScreen`, `Progress*`, `GoalDetailScreen`, `PbSnackbar`, `RankArena` | Google Sans Flex | `barre_du_bas_progres_x*` (contrôle) |
| Montée de niveau | `LevelUpScreen.kt` | Google Sans Flex (`flex()` propre aux axes de la maquette) | hors chantier |
| Panneau développeur (`UsageDebugPanel`, `DeveloperToolsScreen`) | (44 / 9 `Text`, 0) | **Roboto** | `panneau_developpeur_x*` |
| Écrans de test (`DetectorTestScreen`, `SessionHistoryScreen`, `IconCheckScreen`, `ComingSoonScreen`) | | **Roboto** (+ `Monospace` pour le détecteur) | non capturés |

`Monospace` (écran de test du détecteur) : je propose de le garder (données de debug).

## 3. Captures AVANT

`docs/ref/typographie/avant/<écran>_x{1_0,1_3,1_5,2_0}.png`, 448 × 997 dp à 3 px/dp (le Pixel 8 Pro), rendu natif Robolectric, échelle de police 1,0 / 1,3 / 1,5 / 2,0, animations coupées. **11 écrans × 4 échelles = 44 captures**, régénérables : `./gradlew testDebugUnitTest --tests "com.pushblock.app.typographie.*"` (constante `PHASE` du test = dossier de sortie).

Écrans : `accueil`, `reglages`, `barre_du_bas_progres`, `cartes_objectifs` (3 cartes + 2 alertes), `defi_libre_feuille`, `defi_libre_feuille_plafond`, `blocage`, `defi_sans_camera`, `onboarding_depart`, `onboarding_reprise`, `panneau_developpeur`.

## 4. Limites de cette étape (à connaître)

- **Le téléphone n'est pas branché** (`adb devices` vide) : toutes les captures sont JVM. La validation sur téléphone est l'étape 3.
- **Accueil** : état par défaut des singletons (2 applis, 0 pompe, carte rouge « Protection désactivée » car le service d'accessibilité est absent en JVM). Les objectifs du bas sont coupés par la barre de navigation dans la capture : c'est le défilement de l'écran, pas un défaut ; les cartes d'objectifs ont leur capture dédiée.
- **Feuilles** : le fond gris est le voile du `ModalBottomSheet` sur un écran vide ; seul le contenu de la feuille compte.
- **Non capturés** : écran de défi avec caméra (CameraX échoue en JVM), choix de l'appli et repos entre séries (composables privés), personnalisation de l'Accueil, sélecteur d'applis des Réglages, boîtes de dialogue (info, abandon, confirmation du joker), pages 2 à 5 de l'onboarding (la page affichée dépend des permissions). Je peux les rendre `internal` pour les capturer à l'étape 2 si tu veux ; sinon ils seront vus sur le téléphone à l'étape 3. Le texte de ces écrans passe de toute façon par `MaterialTheme.typography` / `PbText`, donc par la même correction.
- Ces captures confirment déjà le constat : Accueil (hors tuiles), Réglages, barre du bas, feuille, blocage et onboarding sont en Roboto, les tuiles et l'anneau en Google Sans Flex.

## 5. Étape 2 — ce que je ferai après ta validation

1. **Source** : une famille d'appli `PbFont` (une `Font` par graisse 100–900, `wght` variable, `ROND` 100, `opsz` / `wdth` comme `HealthBody`), utilisée par les 12 styles de `PushBlockTypography` et les 4 de `PbText` ; `FontFamily.Default` supprimé de `Type.kt`. Surcharges locales devenues inutiles (`PbText.Subtitle.copy(fontFamily = HealthBody)`, paramètre `fontFamily` de `PbPillButton`…) supprimées.
2. **`tnum`** : `fontFeatureSettings = "tnum"` sur les styles des nombres animés (XP, minutes, pompes, compteurs, pourcentages, minuteur de joker) ; test sur pixels : largeur de « 1 » = largeur de « 8 » aux 4 échelles.
3. **Captures APRÈS** dans `docs/ref/typographie/apres/`, planches avant/après par écran, test de la famille réellement appliquée sur chaque écran, test de non-coupure / non-chevauchement aux 4 échelles, liste des textes qui ne tiennent plus (aucune taille changée sans ton accord).
4. Hors périmètre à trancher : surcouche du plan B (vues classiques), écran de test du détecteur (Monospace).

## 6. Questions

- **Q1.** Rendre `internal` les composables privés (choix de l'appli, repos, personnalisation, dialogues) pour les capturer ? (oui, changement de visibilité seulement)
- **Q2.** Surcouche du plan B (`BlockOverlay`, vues classiques) : la passer aussi en Google Sans Flex (via `ResourcesCompat.getFont` + variations, sans ROND garanti) ou la laisser en police système, puisqu'elle ne sert qu'en secours ? (la laisser)
- **Q3.** `Monospace` du détecteur de test : garder ? (oui)

## 7. Étape 2 faite (01/11/2026, commit 9e9f6b4)

- Famille d'appli `PbFontBody` / `PbFontDisplay` (`ui/theme/Type.kt`, une `Font` par graisse 100-900, ROND 100), Roboto supprimé ; 1 292 textes de l'inventaire APRÈS, tous en Google Sans Flex. `tnum` sur les nombres animés : écart de largeur entre chiffres 12-39 px sans, **0 px avec** (`tnum_pixels.tsv`, 6 familles × 4 échelles, mesuré sur les pixels). Familles « LEVEL UP ! » désormais de niveau supérieur (`LevelUp*Font`), plus recréées à chaque composition.
- Mémoire des tests (PC de 7 Go) : le test `tnum` faisait 480 captures plein cadre (pic > 6 Go) ; il en fait maintenant une par style et échelle (pic 907 Mo). `forkEvery = 40`, `maxHeapSize = 1g`, `-XX:+UseSerialGC`, `--max-workers=1`. Suite complète : 875 tests, 0 échec, pic du processus de test 2 001 Mo.

## 8. Décisions sur les 7 textes qui ne tenaient plus (étape 2 bis)

| Texte | Décision | Réalisé |
|---|---|---|
| « Réglages » (barre du bas, ×2,0) | plafonner l'échelle de police des libellés | `NAV_LABEL_MAX_FONT_SCALE` = **1,85** (`MainShell.kt`) : mesuré (`barre_du_bas_largeurs.tsv`, test `TabLabelCapMeasureTest`) « Réglages » en semi-gras = 98,0 dp à ×1,80 et 104,7 dp à ×1,90 ; 1,95 ne suffisait pas encore pour l'onglet actif (capture Réglages) ; 1,85 tient dans l'onglet. Les autres libellés sont plus courts. `maxLines = 1`. |
| « Supprimer la page » (×1,3) et « Défi libre » (×2,0) | un bouton n'est jamais coupé : 2 lignes centrées, le bouton grandit | `PbPillButton` : hauteur min 48 dp, `maxLines = 2`, texte centré ; `OutlineChip` (Personnalisation) idem, les deux puces ont la même largeur (poids 1) et la même hauteur ; les deux boutons « Défi libre » / « Joker » de l'Accueil grandissent ensemble (hauteur intrinsèque). Plus aucun signalement pour ces textes. |
| « Instagram Lite » (Accueil, ×2,0) | points de suspension acceptés | `overflow = Ellipsis` ; le texte sémantique de l'élément (lu par TalkBack) reste « Instagram Lite » en entier : l'inventaire (colonne texte) le relève à ×2,0 avec le drapeau « points-de-suspension ». |

Captures avant/après de ces boutons : avant = `docs/ref/typographie/apres/` du commit 9e9f6b4 (`git show 9e9f6b4:docs/ref/typographie/apres/<écran>_x1_3.png`), après = `docs/ref/typographie/apres/<écran>_x{1_3,2_0}.png` (`personnalisation_accueil`, `accueil`, `reglages`, `barre_du_bas_progres`) et planches `docs/ref/typographie/planches/`.

## 9. Les 52 problèmes d'avant le chantier (inventaire AVANT, rien corrigé)

52 cas (écran × échelle × texte) = 45 + 4 + 3, soit 59 signalements dans `inventaire_avant.tsv` (un cas peut cumuler plusieurs drapeaux de chevauchement). Aucun n'est un « débordement » (plus large que sa boîte) ni un texte hors écran ; aucun point de suspension voulu n'était présent avant.

| Type | Textes | Échelles | Écrans |
|---|---|---|---|
| **Chevauchement** (boîtes de deux textes qui se recouvrent) | 45 | ×1,0 : 6 · ×1,3 : 6 · ×1,5 : 10 · ×2,0 : 23 | Accueil et Personnalisation (tuiles : valeur ↔ libellé, à ×1,5 « 2 restants » ↔ « Jokers », à ×2,0 aussi « 0 min » ↔ « Écran du jour », « 15 min » ↔ « Instagram », « 1 j » ↔ « Série » / « Meilleure série », « 0 » ↔ « Défis du jour ») ; boîte d'info des Réglages (toutes échelles : « Réglages » ↔ « Réglages en brouillon », « Applis et limites » ↔ « Tes changements… » : arrière-plan visible sous la boîte, vraisemblablement faux positif) ; sélecteur d'applis des Réglages (toutes échelles : champ « Rechercher » et son libellé) |
| **Coupé : lignes masquées** (`maxLines` plus petit que le texte) | 4 | ×1,5 : 2 · ×2,0 : 2 | Progrès (barre du bas : « Temps d'écran total ») ; Personnalisation (« Supprimer la page », corrigé depuis par l'étape 2 bis) |
| **Coupé : mot coupé au milieu** | 3 | ×2,0 : 3 | Réglages (« Objectif hebdomadaire », y compris dans la boîte d'info) ; Panneau développeur (« Simuler minuit ») |
| **Points de suspension voulus** | 0 | — | — |

**Tri des 12 cas à ×1,0 et ×1,3 (01/11/2026, vus un par un sur les captures `avant/reglages_info_x1_3.png` et `avant/reglages_choix_applis_x1_3.png`) : 12 faux positifs, aucun vrai problème.**

| Cas | Verdict | Pourquoi |
|---|---|---|
| `reglages_info`, ×1,0 et ×1,3 (8 signalements) : « Réglages » ↔ « Réglages en brouillon », « Applis et limites » ↔ « Tes changements… » (dans les deux sens) | **Faux positif** | Le titre d'écran « Réglages » est en haut (y ≈ 60), la boîte de dialogue au milieu (y ≈ 850 à 1 230) : ils ne se touchent pas. Le détecteur comparait les boîtes de deux FENÊTRES (boîte de dialogue et écran derrière), chacune dans le repère de sa propre fenêtre, donc deux textes éloignés à l'écran « se recouvraient » dans leurs repères. |
| `reglages_choix_applis`, ×1,0 et ×1,3 (4 signalements) : champ « Rechercher » | **Faux positif** | Un champ de texte vide expose un texte vide (la saisie) à la même place que son texte indicatif « Rechercher » : c'est le fonctionnement normal d'un champ, rien n'est superposé à l'œil. (La capture est blanche parce que le test pose l'écran seul, sans le fond de l'appli ; sur le téléphone le fond est celui du thème.) |

**Détecteur corrigé** (`TypographieCaptureTest.analyze`) : les chevauchements ne sont cherchés qu'entre textes de la MÊME fenêtre (`SemanticsNode.root`) et jamais pour un texte vide. Effet sur l'inventaire APRÈS : 24 signalements en moins (ces mêmes cas aux 4 échelles, les cas ×1,5 et ×2,0 compris, qui sont les mêmes faux positifs), 27 restants, tous à ×1,5 ou ×2,0 (voir ci-dessous). Les chevauchements réels (tuiles de l'Accueil et de la Personnalisation) ne sont pas touchés. `inventaire_avant.tsv` n'est pas régénéré (c'est le témoin d'avant le chantier, avec l'ancien détecteur).

**À ×1,0 et ×1,3 il ne reste donc AUCUN problème de texte** (inventaire APRÈS). **Pour le futur chantier « grandes polices » (×1,5 et ×2,0), restent notés** : chevauchement valeur ↔ libellé des tuiles (Accueil et Personnalisation : ×1,5 « 2 restants » ↔ « Jokers » ; ×2,0 aussi « 0 min », « 15 min », « 1 j », « 0 »), « Temps d'écran total » (carte du Progrès, lignes masquées ×1,5 et ×2,0), « Objectif hebdomadaire » (Réglages, mot coupé ×2,0), « Simuler minuit » (panneau développeur, mot coupé ×2,0), « Instagram Lite » (points de suspension voulus, ×2,0). Observation sur le téléphone à ×1,3 (pas détectée par l'outil) : sur la carte « Temps d'écran total » du Progrès, la 2e ligne du sous-titre (« dépassée de 33min ») touche le bord bas de la carte, sans marge visible ; idem pour « restantes » (Instagram) et « 120 pompes » (Pompes). Rien n'est coupé, mais la marge basse est nulle : à regarder dans le chantier « grandes polices ».

**Effet de bord de l'étape 2 bis à noter** : dans « Modifier l'accueil » les deux puces ont maintenant la même largeur, donc « Ajouter une page » passe aussi sur 2 lignes à ×1,3 (elle tenait sur une ligne avant). Seul inconvénient : un peu plus de hauteur ; à toi de dire si tu préfères des puces à largeur de contenu.

(Ces comptes sont lus dans `inventaire_avant.tsv` : colonne drapeaux.) Les chevauchements de tuiles à ×1,5 / ×2,0 viennent de l'interligne serré voulu de la tuile (valeur et libellé empilés), pas de la police.
