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
- Antigravity : quota hebdomadaire épuisé jusqu'au 04/11/2026, tout passe par Claude Code d'ici là.
- Build : ./gradlew installDebug --max-workers=2 ; tests : ./gradlew testDebugUnitTest (114 tests au vert).
- Logique de comptage = Kotlin pur, testable sans caméra. Les seuils sont dans PushUpConfig / FrontConfig, réglables dans l'écran de test.
- Détection de l'app au premier plan : AccessibilityService UNIQUEMENT (pas de UsageStatsManager), sans packageNames dans la config XML, filtrage en code.
- Lancement du blocage depuis l'AccessibilityService (restrictions Android 12+/14+ sur l'arrière-plan) ; plan B = surcouche TYPE_ACCESSIBILITY_OVERLAY (pas de SYSTEM_ALERT_WINDOW, permission retirée du manifest).

## État des étapes
- Étape 1 (projet qui compile, manifest, config accessibilité) : FAIT.
- Étape 2 (PoseAngleCalculator, PushUpCounter, tests) : FAIT.
- Étape 3 (CameraX + ML Kit, écran de test avec squelette, réglages, rotation/miroir) : FAIT.
- Étape 3 bis A (pompes rapides en PROFIL : tolérance de position, côté verrouillé, filtre médian + exponentiel, détection par amplitude, enregistreur CSV) : FAIT, validé sur téléphone (10/10 en paysage, ~0,9 s par rep, 29 FPS).
- Étape 3 bis B (mode FACE en portrait, signaux candidats, calibration, détecteur de visages) : FAIT, validé sur téléphone (4 nouvelles séries, commit eff259a). Voir "Réglages FACE" et "Analyse des 6 CSV".
- Correctif crash sortie d'écran de test + bouton Historique en icône + masquage de la session en cours dans l'Historique : CODÉ, EN ATTENTE de validation sur téléphone.
- Outil annexe : écran "Historique des enregistrements" (icône Historique de l'écran de test : liste des CSV, partager / renommer / supprimer, tout partager) : CODÉ, tests unitaires au vert, EN ATTENTE de validation sur téléphone.
- Étape 5 (écran de blocage + défi + grâce) : CODÉ, 114 tests au vert, EN ATTENTE de validation sur téléphone (activité de blocage, plan B surcouche, défi FACE/PROFIL, grâce).
- Étape 4 (AccessibilityService + UsageTimer pur + UsageTracker StateFlow + DataStore + panneau de debug sur l'accueil) : CODÉ, 102 tests au vert, EN ATTENTE de validation sur téléphone (correctif sous-comptage Instagram/Reels inclus, à re-tester). Quand le seuil est atteint, seul l'état blockRequired passe à vrai (pas d'écran de blocage).
- Étapes 6 et 7 : À FAIRE.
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

## Étape 4 - minuteur d'usage (package com.pushblock.app.usage)
- UsageTimer : Kotlin pur, horloge (ms epoch) passée en paramètre. Compte seulement si un package surveillé est au premier plan ET écran allumé. Événements com.android.systemui et claviers installés ignorés pour le premier plan. Reset au changement de jour local, resetAfterChallenge(), graceUntil (suspendu tant que now < graceUntil), seuil 15 min par défaut, blockRequired émis une seule fois (callback) et ré-armé par resetAfterChallenge / minuit.
- UsageTracker (singleton, StateFlow<UsageState>) + UsageStore (DataStore "usage" : cumul, jour, seuil, packages, graceUntil). Sauvegarde toutes les 10 s pendant le comptage, à l'arrêt du comptage, à chaque action de config et à la déconnexion du service ; rechargement dans ensureLoaded (service + accueil). blockRequired n'est pas sauvegardé : recalculé (cumul >= seuil) au rechargement, sans ré-émission.
- Service : TYPE_WINDOW_STATE_CHANGED -> package ; ACTION_SCREEN_ON/OFF par receiver dynamique ; tick 1 s lancé/annulé selon UsageState.counting (aucune boucle permanente). À l'arrêt du service l'appli au premier plan est oubliée (pas de rattrapage du temps pendant la coupure).
- Correctif sous-comptage (Reels) : (1) règle de premier plan : seuls les packages lançables (getLaunchIntentForPackage) ou lanceurs (ACTION_MAIN + CATEGORY_HOME) peuvent changer l'appli au premier plan (prédicat injecté isForegroundCandidate, cache par package dans le service) ; as, gms, android, overlays ignorés. <queries> ajouté au manifest (visibilité des packages Android 11+). (2) vérification active : à chaque tick et avant d'accepter un événement vers une autre appli pendant le comptage, getWindows() (TYPE_APPLICATION, active/focused, root.packageName) prime sur le dernier événement ; config XML : flagRetrieveInteractiveWindows, canRetrieveWindowContent=true. (3) keyguard : comptage seulement si écran allumé ET déverrouillé (isKeyguardLocked relu à chaque tick, ACTION_USER_PRESENT). (4) journal des 30 derniers événements (EventLog, Log.d tag PushBlockA11y, liste repliable dans le panneau de debug).
- Limite connue : en split-screen, seule la fenêtre active/focalisée est vérifiée.
- Replays : les 4 nouveaux CSV donnent les totaux attendus (miseenplace 10, rapide2 10, balancement 6, intrusion 8 avec PAUSE_MULTI_PERSON atteint) sans modifier aucun seuil. Le préfixe "face_rapide" de FrontReplayTest est devenu "face_rapide_" car il devenait ambigu avec face_rapide2.

## Étape 5 - blocage, défi, grâce (packages com.pushblock.app.block et service)
- BlockController (pur, testé) : shouldLaunch(premier plan, packages surveillés, blockRequired, graceUntil, maintenant, écran déjà affiché, dernier lancement) ; anti-doublon 3 s ; launchSucceeded(fenêtre active, notre package).
- Service : checkBlock() après chaque TYPE_WINDOW_STATE_CHANGED et chaque tick (écran allumé et déverrouillé seulement). Chemin principal : startActivity(BlockActivity, NEW_TASK | CLEAR_TOP) ; 1,5 s plus tard, si la fenêtre active (getWindows) n'est pas com.pushblock.app (et l'activité pas visible) -> plan B : GLOBAL_ACTION_HOME puis BlockOverlay (TYPE_ACCESSIBILITY_OVERLAY plein écran, vues classiques, bouton qui ouvre le défi). Tag PushBlockA11y : "Chemin utilisé : ACTIVITÉ" ou "SURCOUCHE (plan B) — raison".
- Surcouche retirée si blockRequired devient faux, écran éteint, service arrêté, ou premier plan changé plus de 1,5 s après son affichage. Limite : Accueil pressé alors que le lanceur est déjà au premier plan ne la retire pas (bouton du défi seul issue ; déblocage d'urgence = étape 6).
- BlockActivity : singleTask, taskAffinity com.pushblock.app.block, excludeFromRecents. Retour sans effet sur l'écran de blocage (revient au blocage depuis le défi). Accueil possible ; onStop/onNewIntent ramènent à l'écran de blocage (caméra libérée), et BlockUiState.activityVisible (onStart/onStop) évite les relances en double.
- Défi : ChallengeViewModel (PushUpDetector inchangé, aucune copie de la logique) + CameraPreview / PoseImageAnalyzer / SkeletonOverlay existants, schéma de fermeture identique à l'écran de test (exécuteur par entrée dans l'écran, analyzer.close puis shutdown dans onReleased après clearAnalyzer + unbind). Mode FACE par défaut, dernier mode retenu (DataStore "block"), caméra avant, portrait verrouillé en FACE. Succès quand le total (calibration comprise) >= N.
- Réglages (BlockSettings, DataStore "block") : N = 10, grâce = 5 min, dernier mode. Décision : grâce de 5 min après un défi réussi (UsageTracker.completeChallenge : cumul 0, blockRequired faux, graceUntil = maintenant + grâce), le minuteur est suspendu pendant la grâce puis le cumul repart de 0.
- Debug : "Grâce : mm:ss restantes", "N pompes = 3 (test)", "Grâce = 30 s (test)", "Défi par défaut", "Forcer le blocage" (UsageTimer.forceBlock : cumul = seuil).

## Tâche en cours
Valider l'étape 5 sur téléphone (voir la procédure donnée à la fin de la tâche), ainsi que l'étape 4 et le correctif du crash de sortie d'écran de test. Étape 6 sur accord de Damien. Pas de commit tant que le test téléphone n'est pas fait.

## Notes outils
- Pixel branché en USB (adb). CSV de session : bouton Enregistrer dans l'écran de test, partage via l'icône ou via le bouton Historique (files/sessions/, jamais écrasés ni supprimés automatiquement, nom horodaté + suffixe _2, _3… en cas de collision), ou adb exec-out run-as com.pushblock.app cat files/sessions/NOM.csv
- Gradle : jvmargs 2g, workers.max=2, kotlin daemon 1536m (gradle.properties).

## Journal
- 2026-10-29 — Claude Code / Sonnet 5.5 — écran Historique des enregistrements (SessionHistory pur JVM, ViewModel en Dispatchers.IO, écran Compose, bouton dans l'écran de test), noms de session uniques (plus d'écrasement si deux sessions dans la même seconde ni au renommage) — SessionRecorder.kt, SessionHistory.kt, SessionHistoryViewModel.kt, SessionHistoryScreen.kt, DetectorTestScreen.kt, MainActivity.kt, SessionHistoryTest.kt, PROJECT_STATE.md — testDebugUnitTest : 67 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — FACE : calibration bras tendus + 2 pompes complètes comptées dans le total, polarité fixe, état PAUSE_MULTI_PERSON (visages ou épaules < 15 % de l'image), garde-fou latéral 0,5, tests de replay sur les 6 CSV réels — FrontPose.kt, PushUpDetector.kt, FrontReplayTest.kt, FrontCounterTest.kt, FrontRealSessionTest.kt, PROJECT_STATE.md — testDebugUnitTest : 81 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — étape 4 : UsageTimer pur, UsageTracker + UsageStore (DataStore), AccessibilityService (appli au premier plan, écran, tick 1 s à la demande), panneau de debug sur l'accueil, 4 replays FACE ajoutés (totaux atteints sans toucher aux seuils) — usage/UsageTimer.kt, UsageTracker.kt, UsageStore.kt, service/PushBlockAccessibilityService.kt, ui/screen/UsageDebugPanel.kt, MainActivity.kt (accueil seulement), UsageTimerTest.kt, FrontReplayTest.kt, PROJECT_STATE.md — testDebugUnitTest : 95 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — correctif minuteur (sous-comptage Reels) : règle de premier plan lançable/lanceur, vérification active via getWindows, suspension keyguard, journal des 30 derniers événements (debug + Log.d PushBlockA11y) — usage/UsageTimer.kt, UsageTracker.kt, service/PushBlockAccessibilityService.kt, ui/screen/UsageDebugPanel.kt, res/xml/accessibility_service_config.xml, AndroidManifest.xml, UsageTimerTest.kt, PROJECT_STATE.md — testDebugUnitTest : 102 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — correctif minuteur bloqué après verrouillage/déverrouillage : état écran+keyguard relu à chaque événement d'accessibilité, SCREEN_ON, USER_PRESENT et tick (UsageTimer.onSystemState), filet de sécurité toutes les 2 s tant que écran allumé + appli surveillée + keyguard vu verrouillé, Log.d de chaque broadcast reçu — usage/UsageTimer.kt, UsageTracker.kt, service/PushBlockAccessibilityService.kt, UsageTimerTest.kt, PROJECT_STATE.md — testDebugUnitTest : 104 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — reprise du travail partiel d'Antigravity (quota épuisé) : correctif RejectedExecutionException (listeners ML Kit sur un exécuteur dédié jamais arrêté, drapeau fermé vérifié dans analyze et chaque listener, sortie d'écran = clearAnalyzer puis unbind puis fermeture détecteurs puis arrêt exécuteur, ensureActive avant bind), bouton Historique remplacé par une icône (Enregistrer sur une ligne), session en cours masquée dans l'Historique ; sa version sans exécuteur (thread principal) remplacée par un exécuteur daemon pour garder le traitement hors UI — PoseImageAnalyzer.kt, CameraPreview.kt, DetectorTestScreen.kt, DetectorTestViewModel.kt, SessionHistoryScreen.kt, PROJECT_STATE.md — testDebugUnitTest : 104 tests, 0 échec
- 2026-10-29 — Claude Code / Sonnet 5.5 — étape 5 : BlockController pur, BlockActivity (singleTask, tâche dédiée) + écran de blocage + défi branché sur le détecteur existant, lancement depuis le service à chaque événement/tick, plan B surcouche d'accessibilité, BlockSettings (N, grâce, dernier mode), grâce après défi, boutons de debug (N=3, grâce 30 s, forcer le blocage), permission SYSTEM_ALERT_WINDOW retirée — block/BlockController.kt, BlockUiState.kt, BlockSettings.kt, ChallengeViewModel.kt, BlockActivity.kt, BlockScreens.kt, service/BlockOverlay.kt, service/PushBlockAccessibilityService.kt, usage/UsageTimer.kt, usage/UsageTracker.kt, ui/screen/UsageDebugPanel.kt, AndroidManifest.xml, BlockControllerTest.kt, UsageTimerTest.kt, PROJECT_STATE.md — testDebugUnitTest : 114 tests, 0 échec
