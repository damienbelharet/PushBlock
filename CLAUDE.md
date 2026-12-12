# PushBlock — règles pour Claude Code (chargé automatiquement)

Appli Android (Kotlin, Jetpack Compose, Material 3) qui bloque des applis (Instagram…) au-delà d'une limite de temps ; on débloque en faisant des pompes détectées par la caméra (ML Kit). Blocage via un AccessibilityService. Objectif : Play Store.
Deux applis sur le téléphone : `com.pushblock.app.debug` (« PushBlock DEV », la refonte, c'est elle qu'on installe) et `com.pushblock.app` (release 1.0.0, ne pas toucher).

## À lire au début de chaque session
1. `docs/STATE.md` : état actuel, chantier en cours, prochaine étape. C'est la vérité du moment.
2. `docs/DESIGN.md` avant de toucher à un écran.
3. Le `docs/PLAN_*.md` du chantier en cours, seulement la partie utile.
`docs/HISTORIQUE.md` (journal, détail des étapes passées) : NE PAS le lire en entier ; y chercher (grep) seulement si besoin.

## Méthode de travail
- Réponses et commentaires de code en français. Rapports COURTS : fait / à valider / limites. Pas de récapitulatif des étapes.
- Nouveau chantier : explorer, écrire le plan dans `docs/PLAN_xxx.md`, s'arrêter et attendre la validation de Damien.
- Puis travailler par phases ; chaque phase se termine par un ARRÊT avec captures + tableau de mesures (Référence / PushBlock / écart, tolérance ±5 %).
- Jamais d'estimation « à l'œil » : références dans `docs/ref/`, scripts de mesure dans `docs/ref/tools/`.
- Tests de capture JVM (Roborazzi) à ×1,0 / 1,3 / 1,5 / 2,0, tests de sémantique TalkBack, test « Supprimer les animations ». Sur le téléphone, validation à ×1,3 uniquement (skill `/valider-telephone`).
- Suite de tests complète : toujours via la skill `/suite-tests` (mémoire du PC).
- Les tests n'écrivent JAMAIS dans `docs/ref` (leurs sorties vont dans `app/build/`, par exemple `app/build/docs-ref/…`, `app/build/typographie`). À un arrêt de phase, tu copies dans `docs/ref` les captures à me montrer.
- Fin de tâche : mettre à jour `docs/STATE.md` en REMPLAÇANT ce qui est périmé (jamais empiler ; rester sous 150 lignes) et ajouter UNE ligne datée au journal de `docs/HISTORIQUE.md`. Mettre à jour `docs/DESIGN.md` si une règle de design a changé.
- Toute modification après la dernière suite de tests oblige à recompiler les tests (compileDebugUnitTestKotlin --max-workers=1) avant d'annoncer une phase terminée.
- Démarrage : si `git status` n'est pas propre, arrêt.
- Jamais de commit ni de push : Damien commite et pousse lui-même. À chaque ARRÊT, liste les fichiers modifiés.
- Aucune ligne Co-Authored-By ni signature d'agent dans les commits.
- Antigravity ne fait que relire (GEMINI.md) ; il ne modifie aucun fichier. Seul Claude Code écrit dans le dépôt.
- Validation sur le téléphone allégée : seulement ce qui arrive vraiment aux utilisateurs (séance guidée courte + usage normal) ; les cas rares, la triche et les cas limites se testent en JVM.

## Modifier des fichiers
- Code et docs : outils d'édition (Edit/Write) UNIQUEMENT. Jamais `sed -i`, `perl -i`, `python3 -c` ni script qui réécrit un fichier, même pour un remplacement mécanique. Si l'outil d'édition ne convient pas : s'arrêter et demander.
- Supprimer ou déplacer un fichier : le dire dans le rapport.

## INTERDIT sur le téléphone
`font_scale`, `wm density`, `wm size`, réglages d'accessibilité par adb, `appops`, force-stop / kill de PushBlock, `uiautomator dump`, `KEYCODE_BACK` / `KEYCODE_HOME`. Ne jamais modifier la taille de police ou la densité d'écran, même temporairement : la police du téléphone est déjà à ×1,3, on la lit sans la changer.

## Téléphone
Pixel 8 Pro, Android 17, police ×1,3. Pas toujours branché : vérifier `adb devices` ; s'il est vide, s'arrêter et demander à Damien de le brancher.
Vérifier `mCurrentFocus` avant chaque tap.
Après une installation, Android déconnecte puis reconnecte le service d'accessibilité : attendre 10 s, puis `adb shell dumpsys accessibility` et vérifier que PushBlock DEV est dans « Bound services ». S'arrêter et dire « réactive l'accessibilité » SEULEMENT s'il n'est toujours pas lié.

## Mémoire du PC (7 Go de RAM + 10 Go de swap : il a déjà planté 2 fois)
- Une seule exécution Gradle à la fois. Avant toute exécution de tests : `pgrep -af "GradleWorkerMain|GradleDaemon"` ; si une autre session en lance, s'arrêter.
- `--max-workers=1`. `./gradlew --stop` avant chaque suite complète.
- `app/build.gradle.kts` : `maxParallelForks = 1`, `maxHeapSize = "1g"`, `forkEvery = 40`, `-XX:+UseSerialGC`. `gradle.properties` : `kotlin.daemon.jvmargs=-Xmx1g`. Ne pas les changer sans accord.
- Une `FontFamily` ne se crée JAMAIS dans un composable ni dans un test (objets de niveau supérieur). Pas de captures plein cadre en boucle (une capture par style et par échelle).
- Jamais de pkill -f ni de killall (surtout si le motif figure dans la commande elle-même). Pour arrêter un processus : pgrep -af pour relever le PID exact, puis kill <PID> ; pour Gradle, ./gradlew --stop.

## Règles de design à ne jamais casser (détail dans DESIGN.md)
- Tout suit l'échelle de police ; aucun texte coupé ni chevauchant de ×1,0 à ×2,0 ; un bouton n'est jamais coupé (2 lignes centrées).
- Police Google Sans Flex partout (familles de `ui/theme/Type.kt`) ; chiffres animés en `tnum`.
- Mouvement : courbes et durées uniquement via `PbMotion` ; animations = fonctions pures du temps (testables à horloge figée) ; `LocalMotionEnabled` faux → état final directement, identique au pixel.
- Nombres au format français avec espace insécable (`FrNumber`).
- L'XP ne baisse jamais. Toute écriture de mémoire persistée (`level_seen`, dernière valeur d'XP vue…) est attendue AVANT de publier l'état.
- Fichiers vidéo `.mp4` : jamais dans git (ignorés).

## Skills du projet
- `/valider-telephone` : installation + vérification + captures ×1,3 sur le Pixel.
- `/suite-tests` : suite complète avec garde-fou mémoire.
