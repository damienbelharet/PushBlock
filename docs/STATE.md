# PushBlock — état d'aujourd'hui (15/11/2026)

Vérité du moment. Détail et journal des étapes passées : `docs/HISTORIQUE.md` (à fouiller avec grep, pas à lire). Règles de design : `docs/DESIGN.md`. Règles de travail : `CLAUDE.md`.

## Le projet
- Appli Android (Kotlin, Jetpack Compose, Material 3, minSdk 31) qui bloque des applis (Instagram par défaut) au-delà d'une limite de temps d'usage cumulé.
- On débloque en faisant des pompes comptées en direct par la caméra (CameraX + ML Kit Pose / Face, modes PROFIL et FACE) ; jokers et défi libre en plus.
- Détection de l'appli au premier plan : AccessibilityService uniquement. Blocage par activité (`BlockActivity`), surcouche `TYPE_ACCESSIBILITY_OVERLAY` en plan B.
- Système d'XP (Room `xp.db`, rangs Doomscroller → Gigachad, 50 niveaux, 23 paliers de badges) : l'XP ne baisse jamais.
- Deux applis sur le Pixel 8 Pro (Android 17, police ×1,3) : `com.pushblock.app.debug` « PushBlock DEV » (la refonte, branche `ui-5c`) et `com.pushblock.app` 1.0.0 (release, ne pas toucher). Objectif : Play Store.

## Chantiers terminés
- Étapes 1 à 8 (détecteur, minuteur d'usage, blocage, défi, grâce, robustesse, réglages en brouillon, compteur par appli) : validées sur téléphone.
- Refonte UI-1 à UI-5c (thème sombre, 4 onglets, Accueil à modules, Progrès, Réglages, onboarding, blocage, défi) : voir `docs/DESIGN.md`, `PLAN_progress.md`, `PLAN_objectifs.md`, `PLAN_UI-5f.md`.
- Parcours phases 1 à 4 (moteur d'XP, onglet à rail et rangs, badge de l'Accueil, badges, montée de niveau) : terminé et validé le 01/11/2026 — `PLAN_parcours.md`, `PLAN_levelup.md`.
- Mouvement phases 1 et 2 (barres d'XP en couleur du rang, rail par rang, écran de fin du défi libre animé) : validées par Damien — `PLAN_mouvement.md`.
- Mouvement phase 3 (Accueil G1 à G5 : cascade UNE fois par session, `HomeSessionViewModel`, glissements purs, flamme persistée) : validée par Damien sur téléphone le 10/11/2026 — `PLAN_mouvement.md` §19 à §22.
- Typographie (Google Sans Flex partout, chiffres `tnum`, boutons sur 2 lignes, étape 3 téléphone) : terminée, avec les ajustements du 01/11/2026 (puces à largeur de contenu, cartes Progrès, aperçu de la surcouche) — `PLAN_typographie.md`.

## Chantier en cours : Mouvement, phase 5 (badges, défi, migration vers `PbMotion`)
- Reste du chantier d'après `PLAN_mouvement.md` §8 : **phase 5 = badges (G9, X8), défi (G10), migration de toutes les animations vers `PbMotion`, tests-gardes**.
- **Phase 4 (Progrès) : 4a et 4b VALIDÉES par Damien et commitées le 11/11/2026** (`PLAN_mouvement.md` §23, §24). G8 : seule une OUVERTURE de l'objectif repart de 0, le retour d'un détail de jour est posé (`goalSettled`).
- **Phase 5 découpée** (`PLAN_mouvement.md` §25) : **5a = contenu + badges : codée, suite du 14/11/2026 après recompilation des tests : 1050 tests, 0 échec, 4 min 17 s, 36 mesures 0 hors ±5 % (`docs/ref/mouvement/phase5a/`), vue sur téléphone ×1,3 le 12/11/2026 (`docs/ref/mouvement/telephone_phase5a/`), en attente de la validation de Damien.** Contenu : `text/Plural.kt` (`pompes(n)`, `pompesCount(n)`, singulier à 0 et 1, 24 appels), durées restantes et réglages via `HomeLogic.durationLabel` (« 75 min » devient « 1 h 15 min » dans les Réglages), `WeekObjective` selon `DurationText.isOver` / `overLimitShort`. Badges : une cascade par session (clés `badges/…`, `badgesAppearance`), `StableCountText` (chiffre qui défile, mise en page sur le texte final), feuille de famille : première ouverture animée puis posée (`badgeSheetAppearance`), `PbMotion.BadgeBounceSpring`. Gardes `Phase5aGardesTest` (durées, pluriel) en place.
- **5b (15/11/2026, codée, vue sur téléphone, EN ATTENTE de la validation de Damien)** : migration vers `PbMotion` (jetons `RingSpec`, `Marker*`, `Arena*Spec`, `RowShakeSpec`, `ColorSpring`, `DpSpring`, `Slide/Fade/SizeSpring`, `PageScroll`), 90 captures avant / après, 0 pixel différent (`Phase5bAvantApresTest` + `Phase5bComparaisonTest`, tableau dans `docs/ref/mouvement/phase5b/`), garde (a) `Phase5bGardesTest`. Décisions du 14/11 faites : fin de défi à 0 pompe = pas d'écran (`onDone()`), changements en attente en `#C2E7FF` + horloge (plus de rouge). Suite du 15/11 : 1078 tests, 0 échec. Téléphone ×1,3 (`docs/ref/mouvement/telephone_phase5b/`) : défi libre réel de 10 pompes, écran de fin resté ouvert sans toucher, « +20 XP » = ligne `pushups_free` 20 XP dans xp.db (805 → 825) ; cas « Plafond de minutes » du panneau dév. (« 0 min (plafond atteint) ») ; anneau du défi de blocage (vidéo hors git, captures 4 / 9 / 10 pompes : un cran par pompe, vert à 10), +20 XP `pushups_block` (825 → 845). Réglages en attente ×1,0 / 1,3 / 1,5 / 2,0 : `docs/ref/mouvement/phase5b/reglages_en_attente_x*.png`. Surcouche « Temps écoulé » : vérifiée le 14/11 ; l'ancienne capture `23_fin_plafond_minutes_x1_3.png` (supprimée, voulu, avec `phase5a/cas_fin_0_pompe_x1_3.png`) montrait l'aperçu du panneau dév. (`showPreviewOverlay`, « Défi 1 sur 4 » codé en dur) et non un repli de `BlockActivity` ; le plafond de 30 min est recapturé dans `telephone_phase5b/04` et `05`.
- **Prochaine étape** : validation de la 5b par Damien, puis commit par lui. Ensuite audit XP / série (voir Points ouverts : crédit du défi libre).
- Tests : les classes qui remplissent des singletons de processus (`LevelUpController`, `LevelSeenRepository`, `XpRepository`, DataStore « journey ») les nettoient APRÈS la destruction de la composition (`LevelUpHostTest` : `RuleChain`), sinon la retenue LEVEL UP des écrans suivants reste vraie.
- Règles de l'apparition de l'Accueil (validées) : `DESIGN.md` (« Accueil — apparition en cascade »). Les vidéos `docs/ref/mouvement/telephone_phase3/` datent d'AVANT la règle « une cascade par session » (elles montrent un rejeu à chaque apparition).
- **Notes pour plus tard** : (1) la valeur des tuiles de l'Accueil est à ≈ 23,9 dp à TOUTE échelle de police (11,95 sp à ×2,0, 18,39 sp à ×1,3, 23,91 sp à ×1,0 : taille fixe en dp) : à revoir dans le chantier « grandes polices » ; (2) `HomeTile` garde 4 `animateColorAsState` (fond, clair, forme, icône) à migrer vers `PbMotion` en phase 5.
- Rappel : les barres et chiffres d'XP partent de la dernière valeur vue (persistée) ; tout le reste part de 0 (Accueil : seulement à la première apparition de la session).

## Branche et tests
- Branche `ui-5c`, dernier commit `96b2fe4` (Mouvement phase 5a). Pas de commit par Claude.
- Dernière suite complète : 1078 tests, 0 échec (15/11/2026, 5 min 2 s, tests recompilés avant ; mémoire disponible minimale 3 060 Mo, pic du processus de test 1,9 Go). Toujours via `/suite-tests`.
- Réglages mémoire (PC de 7 Go) : `app/build.gradle.kts` `maxParallelForks = 1`, `maxHeapSize = "1g"`, `forkEvery = 40`, `-XX:+UseSerialGC` ; `gradle.properties` `kotlin.daemon.jvmargs=-Xmx1g`, `org.gradle.jvmargs=-Xmx2g`, `org.gradle.workers.max=2` (toujours passer `--max-workers=1`).
- Une `FontFamily` ne se crée jamais dans un composable ni un test ; pas de captures plein cadre en boucle.

## Points ouverts et décisions ouvertes
- **Crédit du défi libre (15/11/2026, lecture seule, RIEN corrigé)** : le crédit est perdu quand le cumul du jour de l'appli est inférieur au gain (`applyFreeCredit`, `coerceAtLeast(0L)`) ou quand l'appli est bloquée, mais il est quand même compté dans le plafond de 30 min (`earnFreeCredit` avant l'attribution). L'écran de fin affiche le gain annoncé et non le gain réel (`credit()` ignore la valeur renvoyée, `FreeChallengeFlow.kt:131`). Constat : « 20 min / 20 min » = 0 min utilisée, pas une appli bloquée. Décision à prendre lors de l'audit XP / série.
- **Accessibilité après installation** : Android déconnecte puis reconnecte le service quelques secondes après `installDebug` (`accessibility_enabled` vaut 0 un moment). Procédure : attendre 10 s, puis `dumpsys accessibility` → PushBlock DEV dans « Bound services ». Cause exacte non étudiée ; à regarder avant la release 1.1 (réinstallation par-dessus, `ProtectionMonitor`).
- **Mouvement** : le vrai défi libre (caméra) a été rejoué le 15/11/2026 (phase 5b, OK). Défi de blocage : pas d'écran de fin, décidé (plan §10, Q1).
- **Typographie** : cas ×1,5 / ×2,0 notés pour un futur chantier « grandes polices » (PLAN_typographie.md §9). Surcouche du plan B : vue sur téléphone via le bouton « Afficher la surcouche » du panneau développeur.
- **Release 1.1** : versionCode / versionName à incrémenter à la main avant toute nouvelle release ; R8 désactivé (voir « À faire plus tard »).
- Tuile « Appli bloquée » et sceaux de l'Accueil : hypothèses de `home/HomeTiles.kt` (défi / joker non distingués dans le moteur) à confirmer à l'usage.

## À surveiller
- Crash natif occasionnel du processus `:mlkit_acceleration_mini_benchmark` (bug interne ML Kit, `NoSuchFieldError` dans `mlkit_vision_mediapipe`), sans effet sur l'appli. Si fréquent : tester PoseDetector en CPU seul et comparer les FPS.
- Garder le service d'accessibilité de la DEV DÉSACTIVÉ au quotidien quand la release tourne (deux services compteraient le temps deux fois) ; ne l'activer que le temps d'un test.
- Le DataStore « journey » est un singleton de processus : tout test qui le touche le vide à la fin.

## À faire plus tard
- Activer R8 (minification + réduction des ressources) avec les règles ML Kit (pose, face, CameraX), puis retester le comptage en release. L'APK release fait ~170 Mo.
- Instagram dans un navigateur (Chrome…) n'est pas surveillé.
- Blocage optionnel de la page de réglages d'accessibilité (empêcher de désactiver le service).
- Exercices SQUAT et GAINAGE (prévus dans `journey/Exercise.kt`, non implémentés).
- Chantier « grandes polices » (×1,5 / ×2,0).

## Procédure de release (résumé)
1. Clé : `keytool -genkeypair -v -keystore ~/pushblock-release.jks -alias pushblock -keyalg RSA -keysize 2048 -validity 10000` (une seule fois, à sauvegarder hors du dépôt : sans elle, plus de mise à jour par-dessus).
2. `keystore.properties` à la racine (ignoré par git) : `storeFile`, `storePassword`, `keyAlias=pushblock`, `keyPassword`. Ne jamais l'afficher ni le commiter. Sans lui `assembleRelease` échoue ; `assembleDebug` marche.
3. `./gradlew assembleRelease --max-workers=1` → `app/build/outputs/apk/release/app-release.apk`.
4. `adb install -r …` (garde les données si même signature), puis activer l'accessibilité de « PushBlock » (Infos sur l'appli > ⋮ > Autoriser les paramètres restreints).
5. Version suivante : incrémenter À LA MAIN `versionCode` (+1) et `versionName` dans `app/build.gradle.kts`, refaire 3-4, noter au journal.
Détail historique : `docs/HISTORIQUE.md`, section « Procédure de release ».
