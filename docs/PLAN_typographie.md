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
