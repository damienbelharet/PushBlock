# PushBlock - état du projet (à lire en premier, à mettre à jour à chaque tâche)

## But
Appli Android (sideload, Pixel 8 Pro) qui bloque Instagram après un temps d'usage cumulé et exige N pompes, comptées en direct par la caméra (ML Kit Pose), pour débloquer.

## Stack
Kotlin, Jetpack Compose (Material 3), CameraX, ML Kit Pose + Face Detection, DataStore, minSdk 31. Package com.pushblock.app.

## Règles de travail (tous les outils)
- Réponses et commentaires de code en français.
- Une étape à la fois : tu t'arrêtes à la fin et tu attends l'accord de Damien.
- Ne commence pas l'étape suivante sans accord. Ne fais pas de git commit : Damien commite après avoir testé sur téléphone.
- Un seul outil modifie le projet à la fois. Jamais deux builds Gradle en parallèle (PC de 7 Go de RAM).
- Build : ./gradlew installDebug --max-workers=2 ; tests : ./gradlew testDebugUnitTest (81 tests au vert).
- Logique de comptage = Kotlin pur, testable sans caméra. Les seuils sont dans PushUpConfig / FrontConfig, réglables dans l'écran de test.
- Détection de l'app au premier plan : AccessibilityService UNIQUEMENT (pas de UsageStatsManager), sans packageNames dans la config XML, filtrage en code.
- Lancement du blocage depuis l'AccessibilityService (restrictions Android 12+/14+ sur l'arrière-plan), fallback overlay SYSTEM_ALERT_WINDOW.

## État des étapes
- Étape 1 (projet qui compile, manifest, config accessibilité) : FAIT.
- Étape 2 (PoseAngleCalculator, PushUpCounter, tests) : FAIT.
- Étape 3 (CameraX + ML Kit, écran de test avec squelette, réglages, rotation/miroir) : FAIT.
- Étape 3 bis A (pompes rapides en PROFIL : tolérance de position, côté verrouillé, filtre médian + exponentiel, détection par amplitude, enregistreur CSV) : FAIT, validé sur téléphone (10/10 en paysage, ~0,9 s par rep, 29 FPS).
- Étape 3 bis B (mode FACE en portrait, signaux candidats, calibration, détecteur de visages) : FAIT. Corrections du 29/10 puis refonte calibration + multi-personnes (voir "Réglages FACE" et "Analyse des 6 CSV"), tests unitaires et replays au vert, EN ATTENTE de validation sur téléphone.
- Outil annexe : écran "Historique des enregistrements" (bouton Historique de l'écran de test : liste des CSV, partager / renommer / supprimer, tout partager) : CODÉ, tests unitaires au vert, EN ATTENTE de validation sur téléphone.
- Étapes 4 à 7 : À FAIRE.
  - 4 : AccessibilityService + minuteur cumulé (singleton StateFlow) + DataStore.
  - 5 : écran de blocage + défi branché sur le détecteur + période de grâce.
  - 6 : ForegroundService, BootReceiver, anti-contournement, déblocages d'urgence.
  - 7 : écrans Compose (permissions, réglages, stats), difficulté progressive, audio.

## Réglages par défaut actuels (profil)
Mode RELATIVE, amplitude 50 deg, alpha 0,5, durée min de rep 350 ms, tolérance hors position 400 ms, verrou de côté 500 ms, alignement min 140 deg, inclinaison max 35 deg, confiance min 0,6, seuils fixes 155 / 90 deg.

## Réglages par défaut FACE (après corrections, à valider sur téléphone)
Signal pilote = angle de coude 2D (les autres restent affichés et enregistrés), détection RELATIVE (descente puis remontée d'au moins 50 % de la plage), seuils fixes 0,55 / 0,40 (utilisés seulement en ABSOLUTE/EITHER), alpha 0,7. Une pompe est comptée UNIQUEMENT à la remontée. Détecteur de visages 1 frame sur 10 (dernier nombre de personnes conservé).
- Calibration : démarre (WAITING_START -> CALIBRATING) seulement sur une fenêtre stable (8 frames) BRAS TENDUS (coude 2D filtré >= armsExtendedMinDeg = 150 deg) ; des bras pliés stables ne démarrent jamais la calibration. Exige calibrationReps = 2 pompes COMPLÈTES (descente d'au moins 30 deg, retour à 75 % de la plage). Haut = médiane des frames stables bras tendus, bas = moyenne des minima du signal filtré de chaque pompe. Si haut <= bas ou plage coude < minCalibrationRangeDeg (60 deg) : recommence avec le message "Amplitude insuffisante". Polarité : le haut est le coude le plus grand, jamais inversé (pour les signaux non angulaires, haut/bas sont lus sur les mêmes frames que le coude).
- Les 2 pompes de calibration sont ajoutées au compteur à la fin de la calibration. Plage haut/bas ensuite réadaptée = médiane des sommets/creux des 3 dernières reps (jamais sous 60 % de l'amplitude calibrée).
- Multi-personnes : état PAUSE_MULTI_PERSON si le détecteur de visages voit plus d'un visage OU si la largeur d'épaules du squelette < minShoulderWidthFraction = 15 % de la largeur de l'image, condition tenue 0,5 s (multiPersonEnterMs, évite un faux positif isolé : face_normale a 10 frames à 2 personnes pendant 0,4 s). Pause : pas de calibration ni de comptage, message "Une seule personne dans le champ", pompe en cours annulée. Reprise après 0,5 s stable (multiPersonClearMs) : compteur conservé, retour bras tendus exigé avant la pompe suivante ; pause pendant la calibration = calibration recommencée.
- Garde-fou latéral : maxLateralShiftWidths 1,0 -> 0,5 (vraies pompes < 0,2 largeur d'épaules, l'utilisateur qui se relève dépasse 0,5) et la pompe en cours est annulée immédiatement au dépassement. La référence latérale suit l'utilisateur pendant WAITING_START et est figée au début de la calibration (sinon, un utilisateur qui se décale en se mettant en place restait bloqué sur "ne te décale pas").

## Analyse des 6 CSV réels (app/src/test/resources/sessions/, "reel-N" du nom de fichier non fiable)
- COUNTING : aucune pompe manquée (creux à 0,0-0,1 de la plage pour un seuil à 0,40, sommets à ~1,0 pour 0,55) : seuils inchangés.
- Bug d'inversion (face_rapide) : calibration démarrée à t=4,3 s sur une position stable bras PLIÉS (~80 deg) -> haut ~60, bas ~163, front_position inversée, comptage à la descente, première pompe perdue, faux comptage en se relevant. Corrigé (démarrage bras tendus + polarité fixe).
- face_normale : calibration finie après UNE seule pompe, bas à ~93 deg au lieu de ~50. Corrigé (2 pompes complètes, bas = minimum de chaque pompe).
- face_personne-derriere : ML Kit suit la personne derrière (épaules ~55 px contre ~115 px, image 480 px de large), person_count = 2 sur 54 % des frames, 0 compté. Corrigé (pause).
- FPS en FACE ~24, inchangé.

## Résultats de tests réels
- PROFIL, paysage : 10/10. Image redressée correctement (auto-rotation requise ou verrouillage paysage).
- FACE, portrait (ancien réglage) : 9/10 sur 10 vraies pompes (~1 s par pompe, sans pause en haut). Cause : le sommet du signal filtré atteint 0,69 de la plage calibrée, seuil à 0,70. Corrigé : replay du CSV = 10/10 (test FrontRealSessionTest, qui donnait 9 sur l'ancien code).
- FPS en FACE : ~15 contre ~29 en profil avant correction (détecteur de visages à chaque frame) ; à re-mesurer après throttling (FPS affiché dans le debug).
- Signaux FACE (une session) : angle de coude 2D = le meilleur (172 deg en haut, 64 deg en bas, sommets en série rapide à 93-96 % du niveau statique). Poignets/épaules correct (sommets à 83-86 %). Coude 3D amplitude faible. Nez/épaules inutilisable.
- Les signaux de coude et poignets n'utilisent pas la tête. Non testé : tête tournée ou baissée.

## Résultats des replays (FrontReplayTest, réglages par défaut, total final calibration comprise)
face_lente 12 (attendu 12), face_normale 10 (10), face_rapide 10 (10), face_tete-baissee 10 (10), profil 10 (10, mode PROFIL sans régression), face_personne-derriere 0 avec PAUSE_MULTI_PERSON atteint et COUNTING jamais atteint. Tous les totaux sont atteints sans changer les seuils de comptage. Avant le garde-fou latéral à 0,5, face_tete-baissee donnait 11 : l'utilisateur se relève après la 10e pompe (épaules qui bougent de plus d'une largeur, poignets aberrants) et une fausse remontée était comptée.
Ancienne session FrontRealSessionTest (10 vraies pompes) : 12 avec la calibration.

## Tâche en cours
Valider sur téléphone la calibration FACE (démarrage bras tendus uniquement, 2 pompes de calibration comptées dans l'affichage, pause "Une seule personne dans le champ" avec quelqu'un derrière, reprise sans remise à zéro). Puis étape 4 sur accord de Damien. Pas de commit tant que le test téléphone n'est pas fait.

## Notes outils
- Pixel branché en USB (adb). CSV de session : bouton Enregistrer dans l'écran de test, partage via l'icône ou via le bouton Historique (files/sessions/, jamais écrasés ni supprimés automatiquement, nom horodaté + suffixe _2, _3… en cas de collision), ou adb exec-out run-as com.pushblock.app cat files/sessions/NOM.csv
- Gradle : jvmargs 2g, workers.max=2, kotlin daemon 1536m (gradle.properties).

## Journal
- 2026-10-29 — Claude Code / Sonnet 5.5 — écran Historique des enregistrements (SessionHistory pur JVM, ViewModel en Dispatchers.IO, écran Compose, bouton dans l'écran de test), noms de session uniques (plus d'écrasement si deux sessions dans la même seconde ni au renommage) — SessionRecorder.kt, SessionHistory.kt, SessionHistoryViewModel.kt, SessionHistoryScreen.kt, DetectorTestScreen.kt, MainActivity.kt, SessionHistoryTest.kt, PROJECT_STATE.md — testDebugUnitTest : 67 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — FACE : calibration bras tendus + 2 pompes complètes comptées dans le total, polarité fixe, état PAUSE_MULTI_PERSON (visages ou épaules < 15 % de l'image), garde-fou latéral 0,5, tests de replay sur les 6 CSV réels — FrontPose.kt, PushUpDetector.kt, FrontReplayTest.kt, FrontCounterTest.kt, FrontRealSessionTest.kt, PROJECT_STATE.md — testDebugUnitTest : 81 tests, 0 échec
