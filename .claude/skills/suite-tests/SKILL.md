---
name: suite-tests
description: Lance la suite complète des tests JVM de PushBlock avec le garde-fou mémoire (PC de 7 Go qui a déjà planté). À utiliser pour toute suite complète ou tout gros lot de tests de capture.
---

# Suite de tests avec garde-fou mémoire

Le PC a 7 Go de RAM (+ 10 Go de swap). Deux suites l'ont déjà fait planter. Suivre ces étapes dans l'ordre, sans en sauter.

1. Vérifier qu'aucun autre Gradle ne tourne : `pgrep -af "GradleWorkerMain|GradleDaemon"`. Si une ligne apparaît alors que cette session n'a rien lancé, s'arrêter et le dire à Damien.
2. `./gradlew --stop`, puis `pgrep -af KotlinCompileDaemon` : si un processus Java reste (une ligne qui commence par le chemin de `java`, pas les `bash -c` de nos propres commandes), l'arrêter par son PID exact (`kill <PID>`, jamais `pkill` ni `killall`).
3. Relever la mémoire de départ : `free -m` (colonne « disponible »). Si elle est sous 2 500 Mo : ARRÊT, dire à Damien (qui peut fermer Firefox / Android Studio) et NE PAS lancer la suite.
4. Lancer les tests en arrière-plan avec sortie dans un fichier du scratchpad :
   `./gradlew testDebugUnitTest --max-workers=1` (ajouter `--rerun` seulement si on veut forcer, `--tests '<motif>'` pour un sous-ensemble).
5. Surveiller toutes les 10 s : mémoire disponible (`free -m`) et RSS du processus « Gradle Test Executor ». Si la mémoire disponible passe sous 1 000 Mo : `./gradlew --stop` immédiatement, s'arrêter et donner à Damien le tableau des relevés.
6. À la fin, rapport en 3 lignes :
   - total de tests, nombre d'échecs (et le nom des tests en échec avec la ligne de l'assertion) ;
   - durée ;
   - pic du processus de test et minimum de mémoire disponible.

Ne jamais relancer une suite qui a échoué pour « voir si ça passe » sans avoir d'abord expliqué l'échec. Un test qui échoue une fois sur plusieurs exécutions est instable : chercher la cause (boucle de 30 exécutions du test seul avec `--rerun`), ne jamais le classer « à surveiller ».
