# PushBlock — état d'aujourd'hui (12/12/2026)

- **12/12/2026 — Claude Code** : chantier horloge + série **TERMINÉ** (6b (b) et mesure Q31 validées par Damien le 12/12), rangé dans « Chantiers terminés ». Chantier en cours : **glissement d'onglets**, plan en attente de validation.
- **12/12/2026 — Claude Code** : règles nettoyées (décisions de Damien) : plus de commit ni de push par l'agent, Antigravity en relecture seule, validation téléphone allégée.

## Travail de nuit du 09 au 10/12 (Claude Code)
- **Chantiers 1 à 3 VALIDÉS par Damien (10/12)** : tests indépendants de l'ordre ; audit grandes polices (`docs/AUDIT_grandes_polices.md`, 10 défauts, aucune correction) ; étude du glissement entre onglets (`docs/ETUDE_glissement_onglets.md`, glissement bloqué tant que le brouillon des Réglages est modifié).
- **Q31 : code VALIDÉ le 10/12** (`BOOT_COUNT` lu une fois par processus ; `UsageTracker.serviceTick`, un seul `read()` par tick) ; mesure sur le téléphone validée le 12/12 (voir « Chantiers terminés »).
- Questions de nuit closes (captures `panneau_developpeur` remplacées).
- **Retouches de relecture (10/12, Claude Code), VALIDÉES par Damien (commit `b201400`)** : `Q31LecturesTest` renforcé (secondes exactes, verrouillage puis reprise, correction du premier plan au tick) ; `ReinitTablesDePolice` relève les clés d'origine au premier appel ; `clearLedgerForTest` sort si `xp.db` n'existe pas ; `UsageTracker.tick()` supprimé. Suite complète : 1 414 tests, 0 échec.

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

- Mouvement phases 4 et 5 (Progrès, badges, défi, migration de toutes les animations vers `PbMotion`, tests-gardes) : **5b VALIDÉE par Damien le 15/11/2026, commit `a29531a`. Le chantier Mouvement est terminé** — `PLAN_mouvement.md` §23 à §25, références `docs/ref/mouvement/`.
- **Horloge + série : TERMINÉ, validé par Damien le 12/12/2026** (phases 0 à 6, 15/11 → 12/12) — `PLAN_horloge_serie.md` (décisions §12 et §13, elles priment), détail par phase dans `HISTORIQUE.md`, références `docs/ref/horloge/`.
  - Heure de confiance : `time/TrustedClock.kt` (pur ; ancre, `BOOT_COUNT` lu une fois par processus, confirmation par l'heure réseau, l'heure automatique ou ±2 min ; ne recule jamais) ; `AndroidClockSource` seul lecteur Android, `ClockDriver` seul appelant. Jour provisoire puis `CORRECTION` ; jour « sauté » (ni compté ni cassant) ; un verdict par jour (`home/DayVerdict.kt`) pour série, semaine, Progrès et XP ; écrire puis publier, plancher d'XP `xp_published_max` ; `unmonitoredMs` > 15 min = « PushBlock désactivé ».
  - Défi libre option A : supplément `freeBonus` ajouté à la limite du jour, pastille teal sur l'Accueil (`DESIGN.md`, « Supplément du défi libre sur l'Accueil »).
  - Téléphone : (a) triche d'heure 5 / 5 conforme ; (b) deux jours d'usage, redémarrage reconnu, jours figés avec leurs limites (`docs/ref/horloge/phase6/`).
  - **Q31 VALIDÉE le 12/12** (`phase6/mesures_q31.txt`) : 1 `read()` par tick ; tick au 99ᵉ centile 3,405 → 2,852 ms à conditions égales (lot qui contient l'installation) ; lot stabilisé : `read()` 0,879 ms (< 1 ms), tick ≤ 2,017 ms (déduit du cumul).
  - Limites acceptées : démarrage plus lent (lot 1 : `read()` 99ᵉ 2,064 ms, max 20,553 ms) ; 2 `read()` par changement de fenêtre (écart avec le §18.1, code inchangé) ; moment de la confirmation après un redémarrage non enregistré ; arrêt du processus la nuit par Android compté en coupure (2,4 s le 11/12) ; cas non testables sur le téléphone : §18.5 (JVM seule).

## Chantier en cours
**Glissement d'onglets** (Claude Code, 12/12/2026) : `docs/PLAN_glissement_onglets.md` **en attente de validation**, aucun code écrit.

## Notes de travail
- Tests : les classes qui remplissent des singletons de processus (`LevelUpController`, `LevelSeenRepository`, `XpRepository`, DataStore « journey ») les nettoient APRÈS la destruction de la composition (`LevelUpHostTest` : `RuleChain`), sinon la retenue LEVEL UP des écrans suivants reste vraie.
- Règles de l'apparition de l'Accueil (validées) : `DESIGN.md` (« Accueil — apparition en cascade »). Les vidéos `docs/ref/mouvement/telephone_phase3/` datent d'AVANT la règle « une cascade par session » (elles montrent un rejeu à chaque apparition).
- **Note pour plus tard** : la valeur des tuiles de l'Accueil est à ≈ 23,9 dp à TOUTE échelle de police (11,95 sp à ×2,0, 18,39 sp à ×1,3, 23,91 sp à ×1,0 : taille fixe en dp) : à revoir dans le chantier « grandes polices ».
- Rappel : les barres et chiffres d'XP partent de la dernière valeur vue (persistée) ; tout le reste part de 0 (Accueil : seulement à la première apparition de la session).

## Branche et tests
- Branche `ui-5c`. Damien commite et pousse lui-même ; l'agent liste les fichiers modifiés à chaque ARRÊT.
- Dernière suite complète : **1 412 tests, 0 échec, 0 ignoré** (10/12/2026 vers minuit, après Q31 ; 5 min 42 s ; mémoire disponible minimale 2 330 Mo). Toujours via `/suite-tests`, avec `--rerun`. `Phase5bAvantApresTest` écrit dans `avant/` ou `apres/` selon `build/tmp/phase5b_phase.txt` (absent d'un build neuf).
- Réglages mémoire (PC de 7 Go) : `app/build.gradle.kts` `maxParallelForks = 1`, `maxHeapSize = "1g"`, `forkEvery = 40`, `-XX:+UseSerialGC` ; `gradle.properties` `kotlin.daemon.jvmargs=-Xmx1g`, `org.gradle.jvmargs=-Xmx2g`, `org.gradle.workers.max=2` (toujours passer `--max-workers=1`).
- Une `FontFamily` ne se crée jamais dans un composable ni un test ; pas de captures plein cadre en boucle.

## Points ouverts et décisions ouvertes
- **Ouvert par la 4b (18/11)** : carte « 7 jours » du détail à ×2,0 : lettres « M M » de mardi / mercredi qui se chevauchent et rognées en bas (préexistant, chantier « grandes polices »). Les points (2) à (4) du 18/11 sont corrigés le 19/11.
- **Vu le 21/11 (préexistant)** : au retour d'un défi, la première image de l'Accueil (≈ 90 ms) montre encore l'état d'avant (état mis en cache par `HomeViewModel`), le nouvel état arrive ensuite (aucune valeur ne recule). La pastille de la tuile, comme toute la tuile, a une taille fixe en dp (chantier « grandes polices »).
- **Défi libre, jour de la mise à jour 5a** : les crédits pris avant (ancienne règle : cumul diminué, sans `freeBonus`) peuvent encore faire rater ce jour-là (P12, accepté au §17.3).
- **Accessibilité après installation** : Android déconnecte puis reconnecte le service quelques secondes après `installDebug` (`accessibility_enabled` vaut 0 un moment). Procédure : attendre 10 s, puis `dumpsys accessibility` → PushBlock DEV dans « Bound services ». Cause exacte non étudiée ; à regarder avant la release 1.1 (réinstallation par-dessus, `ProtectionMonitor`).
- **Typographie** : cas ×1,5 / ×2,0 notés pour un futur chantier « grandes polices » (PLAN_typographie.md §9). Surcouche du plan B : vue sur téléphone via le bouton « Afficher la surcouche » du panneau développeur.
- **Release 1.1** : versionCode / versionName à incrémenter à la main avant toute nouvelle release ; R8 désactivé (voir « À faire plus tard »).
- Tuile « Appli bloquée » et sceaux de l'Accueil : hypothèses de `home/HomeTiles.kt` (défi / joker non distingués dans le moteur) à confirmer à l'usage.

## À surveiller
- Crash natif occasionnel du processus `:mlkit_acceleration_mini_benchmark` (bug interne ML Kit, `NoSuchFieldError` dans `mlkit_vision_mediapipe`), sans effet sur l'appli. Si fréquent : tester PoseDetector en CPU seul et comparer les FPS.
- La release 1.0.0 n'est jamais utilisée (service toujours désactivé). Le service de la DEV est actif au quotidien ; s'il est désactivé pour un test, le dire dans le rapport et rappeler à Damien de le réactiver.
- Le DataStore « journey » est un singleton de processus : tout test qui le touche le vide à la fin.

## À faire plus tard
- Activer R8 (minification + réduction des ressources) avec les règles ML Kit (pose, face, CameraX), puis retester le comptage en release. L'APK release fait ~170 Mo.
- Instagram dans un navigateur (Chrome…) n'est pas surveillé.
- Blocage optionnel de la page de réglages d'accessibilité (empêcher de désactiver le service).
- Exercices SQUAT et GAINAGE (prévus dans `journey/Exercise.kt`, non implémentés).
- Chantier « grandes polices » (×1,5 / ×2,0) : défauts relevés et pistes dans `docs/AUDIT_grandes_polices.md` (nuit du 09/12).

## Procédure de release (résumé)
1. Clé : `keytool -genkeypair -v -keystore ~/pushblock-release.jks -alias pushblock -keyalg RSA -keysize 2048 -validity 10000` (une seule fois, à sauvegarder hors du dépôt : sans elle, plus de mise à jour par-dessus).
2. `keystore.properties` à la racine (ignoré par git) : `storeFile`, `storePassword`, `keyAlias=pushblock`, `keyPassword`. Ne jamais l'afficher ni le commiter. Sans lui `assembleRelease` échoue ; `assembleDebug` marche.
3. `./gradlew assembleRelease --max-workers=1` → `app/build/outputs/apk/release/app-release.apk`.
4. `adb install -r …` (garde les données si même signature), puis activer l'accessibilité de « PushBlock » (Infos sur l'appli > ⋮ > Autoriser les paramètres restreints).
5. Version suivante : incrémenter À LA MAIN `versionCode` (+1) et `versionName` dans `app/build.gradle.kts`, refaire 3-4, noter au journal.
Détail historique : `docs/HISTORIQUE.md`, section « Procédure de release ».
