# PushBlock — état d'aujourd'hui (18/11/2026)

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

## Chantier en cours : horloge + série
- Plan `docs/PLAN_horloge_serie.md` **validé par Damien le 15/11/2026**, décisions au §12 (elles priment). `docs/AUDIT_xp_serie.md` supprimé (git le garde).
- **Phase 0 validée par Damien le 15/11/2026** : 17 tests de reproduction dans `app/src/test/kotlin/com/pushblock/app/horloge/` (`ReproMinuteurTest`, `ReproSerieTest`, `ReproDefiLibreTest`, `ReproStockageTest`), tous vus rouges sur la bonne assertion, puis `@Ignore("Pn — corrigé en phase k")` : la phase qui corrige les réactive. P11 reformulé (soumis à la confirmation du jour, versant triche ajouté), P8 E retiré, P3 C fusionné avec A.
- **Phase 2 validée par Damien le 15/11/2026** : module pur `app/src/main/kotlin/com/pushblock/app/time/TrustedClock.kt`, branché nulle part (`TrustedClock.advance(ancre, lecture)`, ancre encodée en texte) ; test de triche P11 ajouté à `ReproMinuteurTest` (vu rouge, ignoré jusqu'à la phase 3). Après trois passes de corrections le 15/11 (§12 du plan), le module fait ceci : après un redémarrage, heure de confiance = borne basse, heure du téléphone ignorée jusqu'à confirmation (heure réseau API 33+, « Heure automatique » avant, R4, ou téléphone à ±2 min de la borne basse) ; l'heure de confiance ne recule jamais (une heure confirmée en retard la fait stagner) ; heure réseau instantanée une seule fois par démarrage ; première ancre non confirmée = jour provisoire jusqu'à la confirmation, signalé par `DayChange` de cause `CORRECTION` et par `TrustedTime.correctionMs` (présent même sans changement de jour) ; budget d'écart exact (`driftScaled`). **Passe finale le 15/11 : Q12 à Q25 toutes tranchées (§13), plus aucune question ouverte** ; `TrustedClockTest` 63 tests verts à la validation (66 après l'amendement du 15/11, voir plus bas), `ReproMinuteurTest` 8 ignorés. §14 du plan = à faire en phases 3 et 4 (dont grâce et joker sur `elapsedRealtime`, série à partir du premier jour confirmé). AOSP (`main`) : `currentNetworkTimeClock()` renvoie une heure même avec « Heure automatique » désactivée (§13).
- **Ordre des phases (décidé le 15/11) : 0, 2, 1, puis 3 à 6.**
- **25 problèmes : 3 critiques, 9 élevés, 5 moyens, 8 faibles.** Critiques : P1 (reculer l'horloge ou la régler sur 23 h 59 puis laisser passer minuit : cumuls à 0, applis débloquées sans pompes, jokers et plafond du défi libre rechargés), P2 (changement de fuseau : jour clos en avance et figé validé, deux « aujourd'hui »), P3 (avancer l'horloge : jours validés, série, badges et XP fabriqués, jours à venir déjà validés).
- Élevés à retenir : P4 (stats du disque jetées au chargement : historique perdu, série à 1), P6 (garde d'XP : plus aucune XP après une avance d'horloge), P8 (crédit du défi libre), P9 (XP publiée avant d'être écrite : seule baisse d'XP affichée possible), P11 (redémarrage non reconnu : bloqué à tort toute la journée).
- Correction proposée : module pur `time/TrustedClock` (ancre : heure murale, `elapsedRealtime`, numéro de démarrage, fuseau, jour de confiance), seule source du jour ; troisième état d'un jour, « sauté ». 7 phases (0 = tests rouges, 1 = pertes de données, 2 = module, 3 = minuteur et stats, 4 = XP et série, 5 = défi libre, 6 = téléphone), un arrêt à chaque phase.
- Décisions clés : jour sauté = ni compté ni cassant ; téléphone éteint = sauté, service coupé (même démarrage) = raté ; après un redémarrage, borne basse jusqu'à confirmation (les vrais minuits comptent, l'heure du téléphone non) ; jamais de réancrage en arrière sur l'heure du téléphone ; `BOOT_COUNT` en source principale ; défi libre option A (maquette de l'Accueil à valider avant la phase 5).
- **Phase 1 validée par Damien le 15/11/2026** (commits `374b6ff` + `e879c46`) : P4 (fusion au chargement), P9 (écrire puis publier, écritures en échec reprises, rattrapage des défis de la veille et d'aujourd'hui), plancher d'XP Q9 (`xp_published_max`, entrée `repair:` « Correction », rattrapage et réparation en une écriture), P18 (stats puis minuteur), P20, P23. Détail : `HISTORIQUE.md`.
- **Phase 3 : plan détaillé au §15 (amendé le 15/11, décisions au §12, dont limites provisoires dans le DataStore `stats` et Q19 reformulée). Découpage 3a puis 3b.**
- **Phase 3a VALIDÉE par Damien le 17/11/2026 (commit `d3e617d`, validation `0445578`)** : `time/` (`Moment`, `ClockSource`, `AndroidClockSource` seul lecteur Android, `ClockState`, `AnchorMigration`), `ClockDriver` seul appelant de `TrustedClock.advance`, ancre + grâce elapsed dans le même `edit` que le minuteur, minuteur et temps d'écran sur `Moment` (elapsed, coupe, 4 causes), défis / jokers / XP attendent le chargement. P1, P2, P7, P11, P13 réactivés.
- **Phase 3b VALIDÉE par Damien le 18/11/2026. La phase 3 est terminée.** Détail :
  - `stats/StatsBook.kt` (pur) : lignes + `StatsMeta` (`provisional_days`, `provisional_limits`, `correction_done`, `crossed`), écrits dans le MÊME `edit` que `days`. `StatsRepository.onMoment` après chaque avancement : plage enjambée notée, fin du jour provisoire (`CORRECTION` = décalage depuis une copie, fusion `mergedWith`, jour clos jamais déplacé, clé d'idempotence).
  - Écritures sous le `Moment` : jour de confiance, heures dans `Moment.zone`, instants de défi `max(nowMs, dernier + 1)` (dernier relu dans les stats). Pendant le jour provisoire : jours notés, **ni purge ni clôture** ; limites de début de journée notées dans les stats, `day_limits` reprend à la confirmation ; clôture de chaque jour avec SES limites. Plus de purge au chargement (P17).
  - `todayEpoch()` supprimé ; `HomeViewModel.state` = null avant le premier avancement (Accueil, Personnalisation, Objectif : rien d'affiché ni d'écrit) ; Progrès, Objectif, Parcours sur `ClockState.today` en flux ; `MetricInputs.zone` / `PushUpsSource(zone)`. `HomeUiState.recordToSave` retiré (record = `bestStreak`, l'Accueil n'existe pas avant l'avancement).
  - Défis des lignes « à venir » au chargement (tué entre stats et ancre juste après minuit) : XP rattrapée quand le jour de confiance les atteint (`XpRepository.catchUpChallenges`).
  - **Défaut trouvé et corrigé** : deux sauvegardes (stats puis minuteur + ancre) pouvaient s'entrelacer (file à un thread mais `edit` suspendu) et écrire l'instantané le plus ancien en dernier ; sérialisées par un `Mutex` (`UsageTracker.launchSave`, extrait de `save` le 18/11 pour le test). `horloge/SaveLockTest.kt` (18/11) : vu rouge sur une copie sans verrou (ancres écrites `[ancre-2, ancre-1]`), vert dans le dépôt.
  - **Test corrigé le 18/11** : `TueApresMinuitRedemarrageHorsLigneTest` échouait après `OrdreStatsPuisAncreTest` dans la même JVM (défaut du TEST, déjà présent à `eaedda5`) : même clé `pushups:<d+1 00:00:10>` et journal Room `xp.db` jamais vidé (`XpRepository.database`, singleton). `Processus.wipe()` vide maintenant le journal Room ; le test est sur jours fixes (15/06/2025 et 28/03/2026, classe `…AutreDateTest`) avec une horloge d'XP simulée. Lot `horloge/` + `usage/` : 148 tests, 0 échec, 7 ignorés.
  - **Téléphone le 18/11 (service DEV désactivé, police ×1,3)** : après installation, Android relance l'appli seul ; elle s'ouvre sur l'écran « Service d'accessibilité / Pas encore autorisé » (première image complète, ≈ 4 s après le nouveau processus). Après la croix, la PREMIÈRE image de l'Accueil est déjà remplie (cascade au départ), 0 image vide, sur 2 essais ; cascade jouée une fois, pas rejouée au retour d'onglet. Jour affiché = mercredi 18/11, série 1, record 5 j. Service resté désactivé après les 2 installations. Limite : le cas « Accueil en premier écran juste après un démarrage à froid » n'existe pas service coupé (l'horloge avait déjà avancé quand l'Accueil s'est affiché). Références `docs/ref/horloge/telephone_3b/`.
  - Tests : `horloge/Phase3bStatsTest.kt` (purs : `CorrectionStatsTest`, `ProvisionalFreezeTest`, `CrossedRangeTest`, instants), `Phase3bChargementTest.kt` (Robolectric, processus tué/relancé : ordre, tué après minuit hors ligne, XP figée, P5 A/B, P17, +400 jours provisoire), `Phase3bAccueilTest.kt` (flamme et record, vu rouge sur la 3a : série 8 écrite), `SourceHorlogeTest.kt` (§15.6, 23 exceptions à nombre exact).
- **Phase 4 : plan du §16 VALIDÉ par Damien le 18/11** (décisions Q34 à Q42 au §12 ; ajouts du 18/11 : déconnexion du service notée dans `watch`, chargements dans le tableau des verrous, Accueil sans nouveau texte quand la coupure dépasse 15 min).
- **Phase 4a codée le 18/11, EN ATTENTE DE VALIDATION** (§16.1, §16.2) :
  - `xp/XpClock.kt` supprimé, plus aucun refus ; jour = `XpInputs.today`, instant des bonus = `max(XpInputs.nowMs, dernier + 1)` ; repère `xp_high_water_ms` effacé ; jour d'un niveau = `day` de l'entrée ; année du Parcours = jour de confiance.
  - Fin du jour provisoire : `confirmed_from` (stats), `xp_start_provisional` (journey), `XpRepository.onProvisionalEnd` (mémoire) → `writeCorrection` (2ᵉ étape de `launchSave`, stats → XP → ancre), `XpLedgerStore.shiftDays` (transaction Room + marqueur `correction:`), étape 0 de `load`, relance 1 s → 30 s.
  - `day_goal:<iso>@<atMs>` + `XpLedgerView.hasDayGoal(day)`.
  - Tests vus rouges avant la correction : P6 A, P6 B (`XpSousReculTest`), `XpRepositoryMigrationTest` inversé, `ReculSousLaVeilleXpTest`, P19. Nouveaux tests (`horloge/Phase4aCorrectionTest.kt`, `Phase4aXpTest.kt`) contrôlés en cassant volontairement le code (étape 0, décalage en mémoire, ancienne clé `day_goal`) : ils échouent.
  - Reporté en 4b : « série 1 à la fin de R » (verdict d'un jour).
- **Prochaine étape : validation de la 4a par Damien, puis 4b.**

## Notes de travail
- Tests : les classes qui remplissent des singletons de processus (`LevelUpController`, `LevelSeenRepository`, `XpRepository`, DataStore « journey ») les nettoient APRÈS la destruction de la composition (`LevelUpHostTest` : `RuleChain`), sinon la retenue LEVEL UP des écrans suivants reste vraie.
- Règles de l'apparition de l'Accueil (validées) : `DESIGN.md` (« Accueil — apparition en cascade »). Les vidéos `docs/ref/mouvement/telephone_phase3/` datent d'AVANT la règle « une cascade par session » (elles montrent un rejeu à chaque apparition).
- **Note pour plus tard** : la valeur des tuiles de l'Accueil est à ≈ 23,9 dp à TOUTE échelle de police (11,95 sp à ×2,0, 18,39 sp à ×1,3, 23,91 sp à ×1,0 : taille fixe en dp) : à revoir dans le chantier « grandes polices ».
- Rappel : les barres et chiffres d'XP partent de la dernière valeur vue (persistée) ; tout le reste part de 0 (Accueil : seulement à la première apparition de la session).

## Branche et tests
- Branche `ui-5c`. Pas de commit par Claude.
- Phase 4a (18/11) : lot `horloge/` + `xp/` **175 tests, 0 échec, 6 ignorés** (P3 ×2, P10, P8 ×3) ; `parcours/` + `levelup/` 207 tests, 0 échec ; tests recompilés. Pas de suite complète (prévue à l'ARRÊT de la 4b).
- Dernière suite complète : **1222 tests, 0 échec, 7 ignorés** (phase 0 des phases 4 et 5) (17/11/2026, fin de la 3b, 5 min 31 s ; mémoire disponible minimale 1 431 Mo, pic du processus de test 1,9 Go). Toujours via `/suite-tests`. Captures comparées au pixel par `docs/ref/tools/compare_captures.py` (rapport `app/build/comparaison_captures_3b.txt`, copie de référence `app/build/ref_avant_3b/`).
- Réglages mémoire (PC de 7 Go) : `app/build.gradle.kts` `maxParallelForks = 1`, `maxHeapSize = "1g"`, `forkEvery = 40`, `-XX:+UseSerialGC` ; `gradle.properties` `kotlin.daemon.jvmargs=-Xmx1g`, `org.gradle.jvmargs=-Xmx2g`, `org.gradle.workers.max=2` (toujours passer `--max-workers=1`).
- Une `FontFamily` ne se crée jamais dans un composable ni un test ; pas de captures plein cadre en boucle.

## Points ouverts et décisions ouvertes
- **Captures non déterministes (trouvé le 17/11, préexistant, à étudier)** : (1) `typographie/apres/*_x2_0` : les libellés de la barre du bas sont plus larges quand `TypographieCaptureTest` tourne dans la suite complète que seul (même code : dépendance d'ordre entre classes d'une même JVM) ; (2) `reglages_info` : zone en haut à droite (≈ 120 × 120 px) différente d'une exécution à l'autre sur le même code. `Phase4aCaptureTest` / `Phase4bCaptureTest` / `Phase4bPixelIdentityTest` dépendent de `LocalDate.now()` (changent chaque jour).
- **Crédit du défi libre (RIEN corrigé)** : perdu quand le cumul du jour de l'appli est inférieur au gain, mais compté dans le plafond de 30 min. Option A retenue (Q8), corrigé en phase 5 du chantier horloge + série.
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
- Chantier « grandes polices » (×1,5 / ×2,0).
- Chantier « tests indépendants de l'ordre » (noté le 18/11) : journal d'XP Room partagé entre classes de test, captures de typographie qui dépendent de l'ordre des classes, tests calés sur `LocalDate.now()` (`Phase4aCaptureTest`, `Phase4bCaptureTest`, `Phase4bPixelIdentityTest`).
- `XpRepository.resetForTest` (ou équivalent public de test) à la place de la réflexion dans `Phase3bChargementTest` (noté le 18/11).

## Procédure de release (résumé)
1. Clé : `keytool -genkeypair -v -keystore ~/pushblock-release.jks -alias pushblock -keyalg RSA -keysize 2048 -validity 10000` (une seule fois, à sauvegarder hors du dépôt : sans elle, plus de mise à jour par-dessus).
2. `keystore.properties` à la racine (ignoré par git) : `storeFile`, `storePassword`, `keyAlias=pushblock`, `keyPassword`. Ne jamais l'afficher ni le commiter. Sans lui `assembleRelease` échoue ; `assembleDebug` marche.
3. `./gradlew assembleRelease --max-workers=1` → `app/build/outputs/apk/release/app-release.apk`.
4. `adb install -r …` (garde les données si même signature), puis activer l'accessibilité de « PushBlock » (Infos sur l'appli > ⋮ > Autoriser les paramètres restreints).
5. Version suivante : incrémenter À LA MAIN `versionCode` (+1) et `versionName` dans `app/build.gradle.kts`, refaire 3-4, noter au journal.
Détail historique : `docs/HISTORIQUE.md`, section « Procédure de release ».
