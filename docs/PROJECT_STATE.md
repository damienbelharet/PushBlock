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
- Build : ./gradlew installDebug --max-workers=2 ; tests : ./gradlew testDebugUnitTest (61 tests au vert).
- Logique de comptage = Kotlin pur, testable sans caméra. Les seuils sont dans PushUpConfig / FrontConfig, réglables dans l'écran de test.
- Détection de l'app au premier plan : AccessibilityService UNIQUEMENT (pas de UsageStatsManager), sans packageNames dans la config XML, filtrage en code.
- Lancement du blocage depuis l'AccessibilityService (restrictions Android 12+/14+ sur l'arrière-plan), fallback overlay SYSTEM_ALERT_WINDOW.

## État des étapes
- Étape 1 (projet qui compile, manifest, config accessibilité) : FAIT.
- Étape 2 (PoseAngleCalculator, PushUpCounter, tests) : FAIT.
- Étape 3 (CameraX + ML Kit, écran de test avec squelette, réglages, rotation/miroir) : FAIT.
- Étape 3 bis A (pompes rapides en PROFIL : tolérance de position, côté verrouillé, filtre médian + exponentiel, détection par amplitude, enregistreur CSV) : FAIT, validé sur téléphone (10/10 en paysage, ~0,9 s par rep, 29 FPS).
- Étape 3 bis B (mode FACE en portrait, signaux candidats, calibration, détecteur de visages) : FAIT. Corrections du 29/10 appliquées (voir "Réglages FACE"), tests unitaires au vert, EN ATTENTE de validation sur téléphone.
- Étapes 4 à 7 : À FAIRE.
  - 4 : AccessibilityService + minuteur cumulé (singleton StateFlow) + DataStore.
  - 5 : écran de blocage + défi branché sur le détecteur + période de grâce.
  - 6 : ForegroundService, BootReceiver, anti-contournement, déblocages d'urgence.
  - 7 : écrans Compose (permissions, réglages, stats), difficulté progressive, audio.

## Réglages par défaut actuels (profil)
Mode RELATIVE, amplitude 50 deg, alpha 0,5, durée min de rep 350 ms, tolérance hors position 400 ms, verrou de côté 500 ms, alignement min 140 deg, inclinaison max 35 deg, confiance min 0,6, seuils fixes 155 / 90 deg.

## Réglages par défaut FACE (après corrections, à valider sur téléphone)
Signal pilote = angle de coude 2D (les autres restent affichés et enregistrés), détection RELATIVE (descente puis remontée d'au moins 50 % de la plage, réglable), seuils fixes 0,55 / 0,40 (utilisés seulement en ABSOLUTE/EITHER), alpha 0,7, plage haut/bas réadaptée après chaque rep = médiane des sommets/creux des 3 dernières reps (jamais sous 60 % de l'amplitude calibrée). Détecteur de visages 1 frame sur 10 (dernier nombre de personnes conservé). Calibration : niveau de départ pris sur une fenêtre stable (8 frames, étendue < 50 % de l'amplitude min), haut/bas = extrêmes de la fenêtre (plus le niveau de départ), et on attend de revenir en haut avant de compter la 1re rep.

## Résultats de tests réels
- PROFIL, paysage : 10/10. Image redressée correctement (auto-rotation requise ou verrouillage paysage).
- FACE, portrait (ancien réglage) : 9/10 sur 10 vraies pompes (~1 s par pompe, sans pause en haut). Cause : le sommet du signal filtré atteint 0,69 de la plage calibrée, seuil à 0,70. Corrigé : replay du CSV = 10/10 (test FrontRealSessionTest, qui donnait 9 sur l'ancien code).
- FPS en FACE : ~15 contre ~29 en profil avant correction (détecteur de visages à chaque frame) ; à re-mesurer après throttling (FPS affiché dans le debug).
- Signaux FACE (une session) : angle de coude 2D = le meilleur (172 deg en haut, 64 deg en bas, sommets en série rapide à 93-96 % du niveau statique). Poignets/épaules correct (sommets à 83-86 %). Coude 3D amplitude faible. Nez/épaules inutilisable.
- Les signaux de coude et poignets n'utilisent pas la tête. Non testé : tête tournée ou baissée.

## Tâche en cours
Valider sur téléphone les corrections FACE (FPS ~29, 10/10 sur une série rapide d'environ 1 s par pompe, personnes détectées toujours mises à jour). Puis étape 4 sur accord de Damien. Pas de commit tant que le test téléphone n'est pas fait.

## Notes outils
- Pixel branché en USB (adb). CSV de session : bouton Enregistrer dans l'écran de test, partage via l'icône, ou adb exec-out run-as com.pushblock.app cat files/sessions/NOM.csv
- Gradle : jvmargs 2g, workers.max=2, kotlin daemon 1536m (gradle.properties).
