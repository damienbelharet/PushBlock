# Plan — Horloge + série (audit du 15/11/2026)

**Plan validé par Damien le 15/11/2026** avec les décisions du §12 (elles priment sur le reste du texte). Remplace la version du 11/11/2026 de ce fichier. `docs/AUDIT_xp_serie.md` (11/11, F1 à F14) a été supprimé le 15/11 (Q11) : ses constats sont repris ici avec les numéros de ligne du commit `a29531a` ; l'historique git le garde.

Audit **statique** : lecture du code, aucun test lancé, aucun téléphone. Chaque scénario est déduit du code et reste à reproduire par un test JVM (phase 0). Chemins relatifs à `app/src/main/kotlin/com/pushblock/app/`. J = jour réel, J−1 la veille, J+1 le lendemain.

## 1. Décisions déjà prises (11/11/2026)

1. Horloge qui avance : comparaison avec `elapsedRealtime` ; les jours sautés ne donnent ni XP ni série.
2. L'écran total ne compte pas pour la série.
3. Pas de joker de série (la Réparation de série viendra plus tard).

## 2. Inventaire

| Domaine | Fichiers | Horloge utilisée | Stockage |
|---|---|---|---|
| Minuteur d'usage (cumuls, blocage, jokers, grâce, défis du jour, semaine, crédit libre) | `usage/UsageTimer.kt`, `usage/UsageTracker.kt` | heure murale pour les durées ET le jour ; `elapsedRealtime` seulement pour juger un changement de jour ; fuseau figé à la création | DataStore `usage` (toutes les 10 s en comptage, à chaque action) |
| Temps d'écran total | `usage/ScreenTimeTracker.kt` | durées en `elapsedRealtime`, jour en heure murale, fuseau figé | via les stats |
| Statistiques par jour, clôture (`frozen`) | `stats/StatsData.kt`, `stats/StatsRepository.kt` | `LocalDate.now()` (fuseau vivant) | DataStore `stats` (un seul texte, 400 jours) |
| Limite retenue du jour | `usage/DayLimits.kt` | `StatsRepository.todayEpoch()` | DataStore `day_limits` |
| Moteur d'XP, dégressif, plafond 250, bonus, badges | `xp/XpEngine.kt`, `xp/XpRules.kt`, `xp/BadgeFamilies.kt` | jour reçu de `todayEpoch()` | — (pur) |
| Journal d'XP, garde d'horloge | `xp/XpRepository.kt`, `xp/XpLedgerStore.kt`, `xp/XpClock.kt` | heure murale, repère du plus récent instant vu (10 min) | Room `xp.db` (ajout seul), DataStore `journey` |
| Série, record, flamme | `home/HomeLogic.kt`, `home/StreakRecordRepository.kt`, `xp/StreakSeenRepository.kt` | `todayEpoch()` | stats ; DataStore `home` et `journey` |
| Niveaux, `level_seen`, dernière XP vue | `xp/LevelSeen.kt`, `xp/LevelSeenRepository.kt`, `xp/XpShownRepository.kt` | aucune | DataStore `journey` (écrit puis publié) |
| Défi libre : barème, plafond, crédit, écran de fin | `block/FreeChallenge.kt`, `ui/screen/FreeChallengeFlow.kt`, `UsageTimer.earnFreeCredit` / `applyFreeCredit` | minuit du minuteur | `free_credit_ms` dans `usage` |
| Objectifs de la semaine | `home/WeeklyGoals.kt`, `progress/WeekObjective.kt` | `weekStart` du minuteur + `todayEpoch()` | `week_start` dans `usage` |

Il y a donc **deux sources du jour** (le minuteur, fuseau figé ; `LocalDate.now()`, fuseau vivant) et **trois horloges** (murale, `elapsedRealtime`, repère d'XP), chacune avec sa tolérance (2 min, 10 min).

## 3. Ce qui tient

- **L'XP ne baisse pas par les règles** : journal en ajout seul (`xp/XpLedgerStore.kt:34`), montants jamais négatifs (`xp/XpEngine.kt:111`), total = somme (`xp/XpState.kt:51`). Seul chemin de baisse trouvé : P9.
- **Aucun double crédit d'XP** : une clé par bonus, filtrée en mémoire (`xp/XpRepository.kt:258`) puis par Room. Dégressif et plafond de 250 calculés sur le journal du jour (`xp/XpEngine.kt:103-118`) : rejouer ou tuer l'appli ne contourne rien.
- **Aucun double comptage du temps** : tick et événements passent par le même point (`countedUntil`), le temps avant minuit va à la veille une seule fois (`usage/UsageTimer.kt:234-250`). Exceptions : P13 (saut d'horloge) et le double appui de P8.
- **`level_seen`, dernière XP vue, flamme** : écrits (attendus) avant d'être publiés ; un niveau vu ne rejoue pas ; un niveau sous le dernier vu est remis en cohérence sans écran (`xp/LevelSeen.kt:21-25`) ; la barre ne part jamais d'une valeur au-dessus de l'arrivée (`mouvement/XpFill.kt:51`). Ils ne font que subir P9.
- **Heure d'été / d'hiver** : aucun effet sur les jours, les cumuls ni la série (l'heure epoch ne saute pas ; début de jour par `atStartOfDay`). Seul défaut : P22 (graphique).
- **Limite retenue** en usage normal (`usage/DayLimits.kt:27-31`) ; elle cède seulement avec P1.
- **L'écran total ne compte pas pour la série** : déjà vrai (`home/HomeLogic.kt:146-158`), mais aucun test ne le verrouille.
- **Redémarrage ordinaire** du téléphone (jour changé ou non) et appli tuée puis relancée dans le même démarrage : corrects, sauf P11.

## 4. Problèmes

25 problèmes : **3 critiques, 9 élevés, 5 moyens, 8 faibles**. (Fn) = numéro dans l'audit du 11/11.

### Critiques

**P1 — Reculer l'horloge puis laisser passer minuit remet tout à zéro (F1)**
- Où : `usage/UsageTimer.kt:200-204` (comparaison au **dernier point**), `:254` (le faux jour est adopté), `:257-258` (le point de comparaison est remplacé même quand l'horloge vient d'être jugée modifiée) ; même logique `usage/ScreenTimeTracker.kt:58-62`.
- Scénario : J 14 h, Instagram bloqué, 2 jokers utilisés, 30 min de défi libre gagnées. Régler l'heure sur 23 h 59 (même jour : aucun contrôle, il n'y a pas de changement de date), ou sur J−1 23 h 50. Attendre que minuit passe. Remettre l'heure automatique.
- Attendu : rien ne change avant le vrai minuit.
- Actuel : « vrai minuit » : cumuls à 0 et applis débloquées sans pompes (`:242-243`), jokers rechargés (`:245`), plafond du défi libre à 0 (`:247`), assouplissements en attente appliqués (`:244`), limites « de début de journée » réenregistrées (`usage/DayLimits.kt:69-80`). Les tests existants (`ClockEmergencyTest`, `FreeCreditTest`) ne vérifient que l'instant du saut.
- Correction : ancre de confiance (§5).

**P2 — Changement de fuseau : deux « aujourd'hui » (F2)**
- Où : fuseau figé à la création du processus (`usage/UsageTimer.kt:145`, `usage/ScreenTimeTracker.kt:24`) ; fuseau vivant partout ailleurs (`stats/StatsRepository.kt:27`, utilisé par `usage/UsageTracker.kt:122`, `:134`, `:150`, `:315`, `stats/StatsRepository.kt:60`, `:68`, `:85`, et les écrans).
- Scénario (triche) : J après midi, passer sur UTC+14 : la date devient J+1 sans que l'heure epoch bouge (aucun garde ne le voit). `freezePastDays` clôt J et le fige **validé**, +30 XP. Revenir. Dépasser, faire des défis de blocage : le verdict figé ne change plus (`home/HomeLogic.kt:135`). Répétable chaque jour : la série ne casse jamais.
- Scénario (voyageur honnête) : Paris → New York sans redémarrage du processus. Le minuteur remet les cumuls à zéro à minuit de Paris (18 h locales) tous les jours ; l'usage du soir part dans la ligne du lendemain. Paris → Tokyo : J clos tout de suite, cumuls remis à zéro à 8 h locales.
- Avec un redémarrage du processus : le nouveau minuteur voit un autre jour avec des écarts cohérents : remise à zéro complète (`usage/UsageTimer.kt:467`).
- Attendu : un seul jour pour tout ; un jour clos une seule fois ; fuseau suivi sans gain.
- Correction : source unique du jour, fuseau lu à chaque avancement (§5, R6). Hypothèse à vérifier en phase 0 : Android met à jour le fuseau par défaut d'un processus vivant.

**P3 — Avancer l'horloge fabrique des jours validés, de la série et de l'XP (nouveau : c'était la « limite connue »)**
- Où : `stats/StatsRepository.kt:27`, `usage/UsageTracker.kt:133-145` (clôture sur `LocalDate.now()`), `xp/XpEngine.kt:145-152` (+30 par jour clos) et `:186-190`, `home/HomeLogic.kt:134` (jour sans ligne = validé) et `:135` (verdict figé, même pour aujourd'hui), `ui/screen/HomeScreen.kt:197` (record sauvegardé).
- Scénario A (un jour, ou jour par jour ; l'ancien scénario C y est fusionné le 15/11) : J 14 h, sous les limites. Régler la date sur J+1 puis revenir. J est clos et figé validé (+30). De retour sur J, « aujourd'hui » porte déjà un verdict figé : dépasser la limite, faire des défis de blocage ne le change plus. Répété jour par jour (avancer d'un jour, ouvrir une appli une seconde, 30 fois) : chaque faux jour a une ligne, close et validée au pas suivant : 30 × 30 XP, 4 semaines × 75 XP, badges « Semaines réussies » et « Série » ; de retour à la vraie date, les 30 jours à venir sont **déjà validés**.
- Scénario B (plusieurs jours, d'un coup) : régler J+30. Aucune ligne pour ces jours, donc la série prend +30 : badges Série I et II (+250 XP), record de série sauvegardé pour toujours.
- Attendu (décision 1) : rien avant le vrai minuit ; jours sautés sans XP ni série.
- Actuel : tout ce qui précède. Seul le minuteur résiste (cumuls gardés, `ClockEmergencyTest:47`). Avec un redémarrage du téléphone après le saut, le minuteur cède aussi (question Q2).
- Correction : §5 (R2, R4, R5) + état « sauté » d'un jour (§6).

### Élevés

**P4 — Chargement des statistiques : le disque est jeté au lieu d'être fusionné (F5)**
- Où : `stats/StatsRepository.kt:43`. Le commentaire `:41` annonce une fusion.
- Scénario : le processus redémarre pendant que le téléphone sert (tué par le système, mise à jour). Le service reçoit des événements avant la fin du chargement (`usage/UsageTracker.kt:310-316` : seules la clôture et la sauvegarde attendent `loaded`). Un changement de fenêtre vers une appli quelconque puis un autre événement suffisent : `screenTime.sync` ajoute du temps d'écran en mémoire (`stats/StatsRepository.kt:52-55`) avant la lecture du disque (`usage/UsageTracker.kt:95-97`).
- Attendu : historique du disque + ce qui a été compté pendant le chargement.
- Actuel : 400 jours d'historique perdus à la sauvegarde suivante. **Série remise à 1**, objectifs et graphiques vides. L'XP n'est pas touchée. Rare (fenêtre de quelques dixièmes de seconde) mais irréversible.
- Correction : fusion jour par jour (somme des champs), ou ne rien compter avant le chargement. Court, indépendant de l'horloge : à faire en premier.

**P5 — Recul d'horloge : les faits du jour sont rangés dans un jour déjà clos (F3)**
- Où : `usage/UsageTimer.kt:254` puis `:266`, `stats/StatsRepository.kt:60`, `:68`, `:85`, `home/HomeLogic.kt:135` et `:73`.
- Scénario A : le matin de J, régler J−1 (clos, validé). Dépasser, se débloquer par défis et jokers : tout va dans la ligne de J−1, verdict inchangé. Le soir, remettre l'heure : J est vide, validé à minuit.
- Scénario B : horloge du téléphone fausse au démarrage (1970, 2000) : une ligne naît à cette date et devient le premier jour de stats ; la série affichée remonte jusqu'au dernier jour raté (les jours sans ligne sont validés), et le record, qui ne fait que monter, est sauvegardé.
- Attendu : toute écriture sous le jour de confiance, jamais dans un jour passé.
- Correction : §5 (R5).

**P6 — Garde d'XP : après une avance d'horloge, plus aucune XP ; pendant un recul, les pompes sont perdues pour toujours (nouveau)**
- Où : `xp/XpClock.kt:14-15`, `xp/XpRepository.kt:176`, `:250-251`.
- Scénario A : l'horloge passe une fois à J+3 (erreur de réglage, astuce pour un jeu) pendant qu'un événement est traité : le repère vaut J+3. De retour à l'heure, **tout crédit est refusé pendant 3 jours** (défis, objectif du jour, jours validés, badges), sans un mot.
- Scénario B : heure reculée de plus de 10 min (réglage manuel en voyage). 50 pompes : comptées dans les stats, 0 XP, et rien ne les recrédite ensuite (la reconstruction n'est jamais appelée). L'écran de fin n'a pas de gain à afficher.
- Attendu : de vraies pompes rapportent toujours leur XP ; seuls les jours et bonus de calendrier attendent une horloge cohérente.
- Correction : `XpClock` remplacé par l'ancre (§5, R7) : l'XP est datée du jour de confiance, plus de refus global.

**P7 — Joker et grâce en heure murale : reculer l'horloge les prolonge (nouveau)**
- Où : `usage/UsageTimer.kt:393` (`graceUntil = now + graceMs`), `:263` (minuteur suspendu jusque-là), `:438`, `usage/UsageTimer.kt:58-61` et `service/PushBlockAccessibilityService.kt:133` (blocage comparé à l'heure murale).
- Scénario : appli bloquée, prendre un joker de 5 min, reculer l'heure de 3 h (même jour : aucun contrôle). Le joker dure 3 h 05, cumul suspendu.
- Attendu : 5 min réelles.
- Correction : le minuteur ne reçoit que l'heure de confiance (ancre + temps écoulé), jamais l'heure murale brute.

**P8 — Crédit du défi libre perdu mais compté dans le plafond, écran de fin faux (Points ouverts de STATE.md, F14)**
- Où : `usage/UsageTimer.kt:358-363` (le plafond est consommé avant l'attribution), `:369-376` (`coerceAtLeast(0L)`, 0 si l'appli est bloquée), `usage/UsageTracker.kt:232-242` (les stats enregistrent le gain annoncé, `:238`), `ui/screen/FreeChallengeFlow.kt:131-135` (`credit()` ignore la valeur renvoyée et n'a pas de garde), `:161`, `:211` et `:218` (l'écran affiche `gainedMs`).
- Scénario A (le plus courant) : 9 h, Instagram à 0 min sur 15. 30 pompes. Attendu : 20 min utilisables. Actuel : écran « +20 min sur Instagram », 0 min retirée, plafond à 20 / 30.
- Scénario B : Instagram à 8 min, 20 pompes (+12). Actuel : 8 min retirées, écran « +12 min », plafond +12.
- Scénario C : deux applis, processus tué (ou état du défi perdu) sur « Où mettre ton temps ? » : plafond consommé, rien attribué.
- Scénario D : deux appuis dans la même image sur deux lignes : deux crédits pour un seul gain compté.
- (Scénario E, dernière pompe à 00 h 01, retiré le 15/11 : l'option A le règle.)
- Appli bloquée : non atteignable par l'interface aujourd'hui (le défi libre n'est proposé que sans blocage), mais `applyFreeCredit` renvoie alors 0 en silence.
- Correction : options au §7, à trancher par Damien.

**P9 — XP publiée avant d'être écrite : seule baisse d'XP affichée possible (F10)**
- Où : `xp/XpRepository.kt:262` (état publié), puis `:271-273` (écriture Room en arrière-plan) ; portée sans gestionnaire d'erreur (`:90`).
- Scénario : défi réussi, écran de fin et montée de niveau affichés, dernière XP vue et `level_seen` écrits. Le processus est tué avant l'insertion. Au redémarrage : XP plus basse que celle déjà montrée, niveau éventuellement redescendu. Le défi est dans les stats mais rien ne le recrédite. Une erreur d'écriture Room fait planter l'appli et perd l'entrée.
- Attendu : « publié » implique « écrit » (règle du projet).
- Correction : écrire (attendu) puis publier pour les crédits ; au chargement, rejouer les défis du jour présents dans les stats et absents du journal (mêmes clés `pushups:<instant>`, donc sans double crédit) ; erreurs d'écriture rattrapées et rejouées.

**P10 — Un jour sans mesure valide la série (F4)**
- Où : `home/HomeLogic.kt:134`, `progress/ProgressSources.kt:122` ; l'objectif de la semaine dit « pas de données » pour le même jour (`progress/WeekObjective.kt:194`).
- Scénario : couper le service d'accessibilité deux jours (ou éteindre le téléphone). Série +2, badges de série. Ou le couper chaque jour le temps d'utiliser Instagram : ligne presque vide, jour validé, +30.
- Attendu : une seule règle pour la série et la semaine.
- Correction (Q4, décidé le 15/11) : téléphone éteint (numéro de démarrage changé) ou jours enjambés = **sauté**. Service d'accessibilité coupé alors que le téléphone était allumé (même démarrage) = **raté** (sinon c'est un joker de série gratuit, contraire à la décision 3). Coupure partielle d'un jour : notée dans la ligne, traitée plus tard.

**P11 — Redémarrage non reconnu : minuit refusé, bloqué à tort toute la journée (nouveau)**
- Où : `usage/UsageTimer.kt:202` (un redémarrage n'est reconnu que si `elapsedRealtime` est plus petit que le dernier sauvegardé).
- Scénario : le téléphone s'éteint 3 min après un démarrage (batterie vide). Il redémarre dans la nuit sur le chargeur ; déverrouillage le matin, 6 h après ce démarrage. `elapsedRealtime` (6 h) dépasse le dernier sauvegardé (3 min) : pas vu comme un redémarrage ; écart mural de 10 h contre 6 h : « horloge modifiée ». Le jour est adopté sans remise à zéro.
- Attendu (reformulé le 15/11, borne basse) : le redémarrage est reconnu ; nouveau jour, cumuls à 0 et jokers rechargés **par la borne basse, sans confirmation** : dernière heure de confiance (21 h) + 6 h écoulées depuis le démarrage = 3 h le lendemain, minuit est réellement passé.
- Actuel : cumuls, blocage, jokers et plafond de la veille gardés jusqu'au minuit suivant. Pour se débloquer il faut un défi de blocage : **jour raté, série cassée à tort**.
- Versant triche (même cause, sens inverse) : date avancée d'un jour puis redémarrage. `elapsedRealtime` baisse, le changement de jour est accepté : cumuls à 0, applis débloquées, jokers et plafond rechargés. Attendu : rien de remis à zéro (la borne basse n'a pas passé minuit, l'heure du téléphone est ignorée). Test `p11_redemarrage_date_avancee_non_confirmee_ne_remet_rien_a_zero` (vu rouge le 15/11, ignoré jusqu'à la phase 3).
- Correction : numéro de démarrage (`Settings.Global.BOOT_COUNT`) dans l'ancre ; après un redémarrage, heure de confiance = borne basse jusqu'à confirmation (R8).

**P12 — Le temps gagné au défi libre n'entre pas dans la validation du jour (F9)**
- Où : `home/HomeLogic.kt:152` (temps brut de la ligne contre la limite) ; le blocage, lui, utilise le cumul diminué (`usage/UsageTimer.kt:369-376`).
- Scénario : limite 15 min. 10 min d'usage, 20 pompes en défi libre (+12 min, cumul ramené à 0), puis 10 min d'usage. Jamais bloqué, aucun joker. La ligne dit 20 ≥ 15 : **jour raté, série cassée**, alors que `DESIGN.md` dit qu'un défi libre ne casse pas la série.
- Correction (option A, décidé le 15/11) : l'usage brut n'est **jamais modifié** ; le temps gagné réellement appliqué est stocké à part, par appli et par jour ; la validation compare `usage brut ≤ limite + gagné` (même comparateur qu'aujourd'hui).

### Moyens

**P13 — Le minuteur mesure les durées en heure murale (nouveau)**
- Où : `usage/UsageTimer.kt:261-266` (`now − from`), `:237`. Le temps d'écran, lui, utilise `elapsedRealtime` (`usage/ScreenTimeTracker.kt:69`).
- Scénario : appli surveillée au premier plan, l'heure automatique corrige l'horloge de +40 min (sortie du mode avion après un réglage manuel). Le cumul prend 40 min : blocage immédiat, jour raté. Saut de plusieurs jours : des jours entiers d'usage dans la ligne.
- Correction : heure de confiance en entrée du minuteur (comme P7).

**P14 — Minuit pendant un défi de blocage (F8)**
- Où : `block/BlockActivity.kt:77-87`, `usage/UsageTracker.kt:217-225`.
- Scénario : bloqué à 23 h 58, dernière pompe à 00 h 01. Minuit a déjà levé le blocage ; le défi est compté sur J+1, raté dès sa première minute, difficulté progressive à +5.
- Correction : mémoriser le jour de début ; si le jour a changé et que l'appli n'est plus bloquée : pompes et XP comptées, pas de « défi de blocage ».

**P15 — Badge de série : éligibilité vérifiée seulement aujourd'hui (F6)** — `xp/XpEngine.kt:186-190`. 29 jours avec une appli non éligible, ajouter Instagram le 30ᵉ : Série I et II (+250 XP). Correction : ne compter que les jours clos avec appli éligible.

**P16 — Appli éligible ajoutée à 23 h 58 (F7)** — `usage/UsageTracker.kt:141`. Le jour entier devient éligible, +30 à minuit, répétable. Correction : éligible = présente dans les limites de début de journée.

**P17 — Date très en avance : l'historique est purgé (nouveau)** — `stats/StatsData.kt:116-117` et `:134-137`, `stats/StatsRepository.kt:43`. Date réglée 400 jours ou plus en avant (erreur d'année), une seconde d'usage : toutes les lignes plus anciennes sont supprimées, sans retour. Correction : la purge utilise le jour de confiance.

### Faibles

- **P18 — Écritures non atomiques** (`usage/UsageTracker.kt:327-330`, trois stockages) : tué entre deux, un défi de blocage peut être dans le minuteur (appli débloquée) mais pas dans les stats (jour non raté, pompes perdues), ou l'inverse (pompes à refaire). Fenêtre de quelques millisecondes. Correction : ordre stats puis minuteur, réconciliation de P9.
- **P19 — Le jour de l'XP suit le fuseau et la tolérance (F11)** : `day_goal` et `day_complete` de la veille accessibles après coup. Réglé par la source unique du jour.
- **P20 — Reconstruction : dégressif recalculé sur un journal vide (F12)**, `xp/XpRebuild.kt:18`. Dormant ; à corriger avant de brancher le rattrapage de P9.
- **P21 — `onClockEvent` n'avance pas le minuteur (F13)**, `usage/UsageTracker.kt:278-282`. Devient le point d'entrée de l'ancre.
- **P22 — Heure d'hiver** : l'heure répétée (2 h – 3 h) peut dépasser 60 min dans le graphique horaire (`stats/StatsData.kt:208-221`). Affichage seulement.
- **P23 — Snackbar de badge perdue** si le processus est tué avant l'écriture (`xp/XpRepository.kt:268-269`, `:284-287`). Le badge et son XP ne sont pas concernés au-delà de P9.
- **P24 — Semaine des objectifs en retard** : dans la branche « horloge modifiée », `weekStart` n'avance pas (`usage/UsageTimer.kt:249-254`) : l'Accueil garde l'ancienne semaine jusqu'au minuit cohérent suivant (un jour avec P11). Réglé par l'ancre.
- **P25 — Série du jour en cours** : elle compte aujourd'hui avant sa clôture (`home/HomeLogic.kt:71-81`) ; un badge de série tombe à 00 h 00 et reste acquis si le jour est raté ensuite. Choix assumé jusqu'ici : question Q7.

Non traité : base `xp.db` corrompue ou restauration d'une sauvegarde plus ancienne (XP plus basse). Voir Q9.

## 5. Principe de correction : une horloge de confiance

Un module pur, `time/TrustedClock` (aucun Android, horloges en paramètre), **seule source de l'heure et du jour** pour le minuteur, le temps d'écran, les stats, la clôture, les limites du jour, l'XP et les écrans.

**Ancre** (sauvegardée) : heure murale, `elapsedRealtime`, numéro de démarrage, fuseau, jour de confiance.

- R1. Même démarrage : `heure attendue = ancre murale + (elapsed − ancre elapsed)`. Écart sous la tolérance : horloge **cohérente**, l'ancre avance.
- R2. Sinon **incohérente** : l'ancre ne bouge pas, l'heure de confiance est l'heure attendue. Le jour de confiance continue de changer au vrai minuit (cumuls, jokers, plafond, assouplissements, clôture). Rien n'est sauté, rien n'est gagné. (P1, P3, P7, P13)
- R3. L'heure du téléphone revient dans la tolérance : cohérente à nouveau, sans trace.
- R4. Écart **stable** en avant pendant une durée H de temps réel (l'utilisateur a vraiment corrigé son heure) : on réancre, les jours enjambés sont **sautés**. En arrière (décidé le 15/11) : on ne réancre **jamais** sur l'heure du téléphone ; l'heure de confiance reste ancre + temps écoulé, les jours changent au vrai minuit, les cumuls repartent normalement. Réancrage en arrière seulement sur l'heure réseau ou au redémarrage suivant.
- R5. **Le jour de confiance ne recule jamais** ; un jour n'est clos qu'une fois ; toute écriture de stats se fait sous le jour de confiance (P5, P17).
- R6. Fuseau lu à chaque avancement. Date du nouveau fuseau adoptée si elle est en avant, ignorée si elle est en arrière. Gain total d'un aller-retour borné à un décalage du début de journée (P2, P19).
- R7. L'XP est datée de l'heure et du jour de confiance ; `XpClock` disparaît, son repère devient la première ancre. Les pompes réelles sont toujours créditées (P6).
- R8 (réécrit le 15/11, §12). Redémarrage = numéro de démarrage (`Settings.Global.BOOT_COUNT`) différent **ou** baisse d'`elapsedRealtime` (les deux tests, même quand le numéro est lisible) (P11). Après un redémarrage, que l'heure du téléphone soit avant ou après l'ancre : heure de confiance = **borne basse** = dernière heure de confiance + temps depuis le démarrage ; l'heure du téléphone est ignorée jusqu'à confirmation (heure réseau à partir de l'API 33, « Heure automatique » avant, ou R4 en avant). D'ici là le jour avance sur la borne basse (vrais minuits). À la confirmation on passe à l'heure confirmée ; les jours entre la borne basse et l'heure confirmée sont **sautés**. Le défi de blocage reste toujours possible.

## 6. État d'un jour : validé, raté, sauté

Troisième état, **sauté** : pas de `day_valid`, ne compte pas dans la série, « pas de données » pour la semaine. Sert aux jours enjambés (R4), aux redémarrages non confirmés (Q2) et, selon Q4, aux jours sans mesure (P10). Ce qu'il fait à la série : Q1.

Stockage (décidé le 15/11) : champ ajouté **en fin de ligne** des stats ; découpage `split('|', limit = 6)` (aujourd'hui limite 5, `stats/StatsData.kt:193`), nouveau champ lu seulement si `f.size >= 6`. Test qui relit une ancienne ligne à 5 morceaux et une nouvelle à 6 (applis éligibles intactes).

## 7. Crédit du défi libre : options — **A retenue le 15/11**

Avant la phase 5, Damien valide une maquette de l'Accueil (limite du jour + gain) ; rien à coder sur l'affichage avant.

| Option | Ce que voit l'utilisateur | Effet | Coût |
|---|---|---|---|
| **A. Minutes mises de côté pour la journée** | « +20 min sur Instagram » est toujours vrai | le gain devient un supplément de limite de l'appli pour la journée (limite 15 → 35), remis à zéro au minuit de confiance ; le plafond compte ce qui est réellement accordé | nouveau champ par appli dans le minuteur, la sauvegarde et les stats ; Accueil et notification affichent la limite du jour ; règle le scénario A et P12 d'un coup |
| **B. Défi refusé** | la feuille grise les choix sans effet (« Rien à récupérer pour l'instant ») ; possible quand même « pour le Parcours » | on ne peut gagner que du temps déjà consommé | petit ; mais faire ses pompes le matin ne sert à rien : contraire à l'esprit du défi libre |
| **C. Gain réel affiché** | feuille et écran de fin affichent le gain réel (« +8 min », ou « Défi libre réussi » à 0) | mécanique inchangée ; le plafond ne compte que le temps réellement retiré | le plus petit ; le scénario A reste décevant (0 min), mais plus rien n'est faux |

**Recommandation : A**, parce que c'est la seule option où des pompes faites d'avance valent quelque chose, et qu'elle corrige P12 par construction. Si A paraît trop large pour ce chantier : C tout de suite (rien d'affiché n'est faux, plafond juste), A plus tard.

Dans les trois cas : garde « déjà crédité » (scénario D), crédit en attente sauvegardé et attribué au retour (scénario C), `freeMinutes` des stats = gain réel.

## 8. Phases

Chaque phase finit par un **ARRÊT** avec un tableau « scénario / attendu / obtenu ». Captures et mesures (±5 %, ×1,0 / 1,3 / 1,5 / 2,0) seulement quand un écran change (phases 5 et 6). Suite complète par `/suite-tests` à chaque arrêt (sauf phase 2 : seulement `TrustedClockTest` et `ReproMinuteurTest`).

**Ordre (décidé le 15/11) : 0 (validée), 2 (validée le 15/11), 1 (validée le 15/11, commits `374b6ff` + `e879c46`), puis 3 à 6. Plan détaillé de la phase 3 : §15 (phase 3 validée le 18/11). Plan détaillé de la phase 4 : §16 (phase 4 validée le 19/11). Plan détaillé de la phase 5 : §17 (phase 5 validée le 09/12). Plan détaillé de la phase 6 : §18 (en attente de validation).**

- **Phase 0 — Reproduire.** Tests rouges sur le code actuel pour P1, P2, P3, P4, P6, P7, P8, P9, P10 (selon Q4 modifié), P11, P13. Chaque test est vu rouge une fois, puis commité avec `@Ignore("Pn — corrigé en phase k")` ; la phase qui corrige le réactive. La suite reste à 0 échec. Vérifications : `BOOT_COUNT` lisible sans permission, fuseau par défaut d'un processus vivant, `SystemClock.currentNetworkTimeClock()` (Q2). **ARRÊT** : liste des tests rouges, problèmes confirmés ou retirés.
- **Phase 1 — Pertes de données, sans horloge.** P4 (fusion au chargement), P9 (écrire puis publier, rattrapage au chargement, erreurs), P20, P18, P23. **ARRÊT.** **Validée par Damien le 15/11/2026** (commits `374b6ff` + `e879c46`).
- **Phase 2 — Module pur (avant la phase 1).** `time/TrustedClock` (R1 à R8) et `TrustedClockTest`, branché nulle part ; ancre encodée en texte. Choix d'écriture et questions ouvertes : §13. **ARRÊT.**
- **Phase 3 — Minuteur, temps d'écran, stats, limites du jour.** Tout prend l'heure et le jour du module ; suppression des deux `isRealDayChange` ; l'ancre remplace `lastWallMs` / `lastElapsedMs` ; plus aucun `todayEpoch()` dans la logique ; `onClockEvent` déclenche un avancement. Corrige P1, P2, P5, P7, P11, P13, P17, P21, P24. **ARRÊT.**
- **Phase 4 — XP et série.** État « sauté », `catchUp`, série et semaine ; `XpClock` remplacé ; P3, P6, P10 (selon Q4), P14, P15, P16, P19 ; test qui verrouille la décision 2. Mise à jour de `DESIGN.md` (« un seul jour, celui de l'horloge de confiance »). **ARRÊT.**
- **Phase 5 — Défi libre.** Option A (§7), précédée de la maquette de l'Accueil validée par Damien ; P8, P12. Écrans touchés : feuille « Défi libre », écran de fin, et avec A l'Accueil. **ARRÊT** avec captures et mesures.
- **Phase 6 — Panneau développeur et téléphone.** État de l'horloge (cohérente, incohérente depuis…, ancre, jours sautés) ; `/valider-telephone`. Les changements d'heure, de fuseau et le redémarrage sont faits **à la main par Damien** dans les Réglages Android (aucune commande adb sur l'heure). Pendant ces essais, Damien désactive le service d'accessibilité de la release 1.0.0 (sinon ses stats sont faussées). **ARRÊT.**

## 9. Tests prévus

Tous en JVM, purs, avec horloge murale, `elapsedRealtime`, numéro de démarrage et fuseau factices.

- `TrustedClockTest` : R1 à R8 ; recule, avance d'un jour, de 30 jours, de 400 jours ; 23 h 59 du même jour ; recul puis minuit ; petite correction réseau ; dérive lente par petits sauts ; fuseau est, ouest, aller-retour ; les deux bascules d'heure d'été ; redémarrage (numéro de démarrage), redémarrage avec `elapsedRealtime` plus grand que l'ancien (P11), heure fausse au démarrage (1970) ; ancre sauvegardée puis relue ; restauration sur un autre téléphone.
- `UsageTimerTest`, `ClockEmergencyTest`, `FreeCreditTest`, `ScreenTimeTrackerTest` : scénarios de P1 jusqu'au minuit suivant ; joker sous recul (P7) ; saut pendant le comptage (P13).
- `StatsRepositoryTest` (P4 : ajout avant chargement puis chargement) ; `StatsDataTest` (nouveau champ, anciennes lignes, aucune écriture sous un jour passé, purge au jour de confiance).
- `XpRepositoryTest` : processus « tué » entre le crédit et l'écriture (stockage factice qui échoue), puis redémarrage : l'XP relue n'est jamais inférieure à la dernière publiée ; rattrapage sans double crédit ; XP créditée sous horloge incohérente (P6).
- `XpEngineTest`, `XpAntiCheatTest`, `HomeLogicTest`, `WeekObjectiveTest`, `StreakDayTest` : jour sauté (ni `day_valid`, ni série, « pas de données ») ; scénarios A et B de P3 ; P10, P15, P16 ; décision 2 verrouillée.
- `FreeChallengeTest` + test d'interface de l'écran de fin : scénarios A à D de P8, plafond = gain réel, texte = gain réel ; P12.
- Défi à cheval sur minuit (P14).
- Test de source : aucun `LocalDate.now()`, `System.currentTimeMillis()` ni `ZoneId.systemDefault()` dans la logique de jour hors du module.
- Sémantique TalkBack et « Supprimer les animations » pour les écrans de la phase 5.

## 10. Risques

- Le jour est lu à une vingtaine d'endroits (`todayEpoch()`), dont les écrans : la phase 3 est la plus large ; le test de source évite d'en oublier.
- Un utilisateur dont l'heure est réellement fausse reste « incohérent » pendant H : l'appli affiche alors un jour qui n'est pas celui du téléphone (Q6).
- Migration : l'ancre naît au premier lancement de la nouvelle version ; si l'heure est fausse à cet instant, R4 la corrige après H.
- L'option A du §7 touche le minuteur, la sauvegarde, les stats et l'Accueil.

## 11. Questions pour Damien (toutes tranchées le 15/11 : voir §12)

- **Q1. Un jour sauté casse-t-il la série ?** (Non : il ne compte pas et ne casse pas, comme « pas de données » dans la semaine.)
- **Q2 (réponse modifiée, §12). Après un redémarrage, à quoi se fier ?** Un saut en avant suivi d'un redémarrage est indiscernable d'un téléphone resté éteint. (Attendre l'heure réseau, `currentNetworkTimeClock`, API 33 et plus ; d'ici là les jours sont « à confirmer » : ni XP ni série, crédités ensuite ; repli sur « Heure automatique activée » avant l'API 33. Les remises à zéro du blocage restent accordées tout de suite, pour ne jamais enfermer quelqu'un.)
- **Q3. Tolérance et durée H.** (Une seule tolérance de 2 min, budget d'écart cumulé de 5 min par 24 h, H = 24 h.)
- **Q4 (réponse modifiée, §12). Jours sans mesure (P10) dans ce chantier ?** (Oui, en phase 4 : un jour sans aucune mesure est « sauté » ; le cas « service coupé une partie du jour » reste pour plus tard, on note seulement la coupure dans la ligne.)
- **Q5 (réponse modifiée, §12). Recul durable de l'heure.** Le jour de confiance attend que la date le rattrape ; les cumuls ne repartent pas pendant ce temps. (Acceptable, avec l'heure réseau de Q2 comme sortie.)
- **Q6. Que voit l'utilisateur quand l'horloge est incohérente ?** (Rien sur l'Accueil ; l'état dans le panneau développeur ; on réévalue après le téléphone.)
- **Q7. Badges de série sur le jour en cours (P25) ?** (Jours clos seulement pour les badges ; la flamme de l'Accueil continue de compter aujourd'hui.)
- **Q8. Crédit du défi libre : A, B ou C ?** (A ; sinon C maintenant et A plus tard. Voir §7.)
- **Q9. Plancher d'XP ?** Mémoriser le plus haut total publié et, si le journal relu est en dessous (P9 résiduel, base corrompue), ajouter une entrée de réparation. (Oui, en phase 1 : c'est la seule garantie directe de « l'XP ne baisse jamais ».)
- **Q10. Verdict figé : peut-il évoluer vers « raté » ?** Un jour clos validé qui reçoit ensuite un défi de blocage ou un dépassement. (Non : avec R5 plus rien ne s'écrit dans un jour clos ; on garde « figé = définitif ».)
- **Q11. `docs/AUDIT_xp_serie.md`** : le supprimer maintenant que ce plan le reprend ? (Oui, après validation du plan ; l'historique git le garde.)

## 12. Décisions du 15/11

Prises par Damien à la validation du plan ; elles priment sur le reste du texte.

- **Q1** : un jour sauté ne compte pas et ne casse pas la série.
- **Q2 (modifiée ; REMPLACÉE le 15/11 par la correction 1 de la phase 2, plus bas : borne basse)** : après un redémarrage avec une date en avant, **aucune remise à zéro** (cumuls, jokers, plafond, assouplissements) tant que le nouveau jour n'est pas confirmé. Confirmation : heure réseau (`SystemClock.currentNetworkTimeClock()`, API 33+) ; avant l'API 33 : « Heure automatique activée » accepté, trou connu noté (heure avancée + heure auto activée en mode avion + redémarrage). Le défi de blocage reste toujours possible : personne n'est enfermé.
- **Q3** : choix par défaut (une tolérance de 2 min, budget d'écart cumulé de 5 min par 24 h, H = 24 h).
- **Q4 (modifiée)** : téléphone éteint (numéro de démarrage changé) ou jours enjambés = sauté. Service d'accessibilité coupé alors que le téléphone était allumé (même démarrage) = **raté** (sinon joker de série gratuit, contraire à la décision 3). Coupure partielle d'un jour : notée dans la ligne, traitée plus tard.
- **Q5 (modifiée) et R4** : en arrière, on ne réancre jamais sur l'heure du téléphone : l'heure de confiance reste ancre + temps écoulé, les jours changent au vrai minuit, les cumuls repartent normalement. Réancrage en arrière seulement sur l'heure réseau ou au redémarrage suivant. En avant : R4 inchangé.
- **Q6** : choix par défaut (rien sur l'Accueil, état dans le panneau développeur, réévalué après le téléphone).
- **Q7** : choix par défaut (badges de série sur les jours clos seulement ; la flamme compte aujourd'hui).
- **Q8** : option A (§7). Avant la phase 5, Damien valide une maquette de l'Accueil (limite du jour + gain) ; rien à coder sur l'affichage avant.
- **Q9** : choix par défaut (plancher d'XP en phase 1).
- **Q10** : choix par défaut (figé = définitif).
- **Q11** : `docs/AUDIT_xp_serie.md` supprimé le 15/11.
- **R8** : redémarrage = `Settings.Global.BOOT_COUNT` différent **ou** baisse d'`elapsedRealtime` (les deux, même quand le numéro est lisible : plus sûr).
- **P12 / option A** : l'usage brut n'est jamais modifié ; le temps gagné réellement appliqué est stocké à part, par appli et par jour ; la validation compare usage brut ≤ limite + gagné (même comparateur qu'aujourd'hui).
- **§6 stockage** : `split('|', limit = 6)`, nouveau champ lu seulement si `f.size >= 6` ; test qui relit une ancienne ligne à 5 morceaux et une nouvelle à 6 (applis éligibles intactes).
- **Phase 0** : chaque test de reproduction est vu rouge une fois, puis commité avec `@Ignore("Pn — corrigé en phase k")` ; la phase qui corrige le réactive. La suite reste à 0 échec.
- **Phase 6** : le service d'accessibilité de la release 1.0.0 est désactivé par Damien pendant les essais d'heure.
- **Validation de la phase 0 (15/11)** : P11 reformulé (attendu soumis à la confirmation du jour, versant triche ajouté) ; scénario E de P8 retiré (l'option A le règle) ; scénario C de P3 fusionné avec A. Ordre des phases : 0, 2, 1, puis 3 à 6.
- **Corrections de la phase 2 (15/11, après relecture Claude + Gemini)** ; elles remplacent Q2 (modifiée) ci-dessus et l'ancienne lecture de Q5 au redémarrage :
  1. **Redémarrage** : toujours la borne basse (dernière heure de confiance + temps vu avant l'arrêt depuis l'ancre + temps depuis le démarrage), `unconfirmed`, heure du téléphone ignorée jusqu'à confirmation. Pendant ce temps le jour avance sur la borne basse (`MIDNIGHT`). À la confirmation : heure confirmée, jours entre les deux `REBOOT` (sautés). R4 en avant (écart stable 24 h) vaut confirmation sans réseau.
  2. **Avant l'API 33** : la confirmation par « Heure automatique » repart de l'heure du téléphone, jamais de l'heure de confiance. Seul trou connu : mode avion.
  3. **Première ancre sans heure réseau** : jour provisoire ; la première confirmation peut le corriger, en arrière aussi (durée et forme du signal : remplacées par les dernières corrections, point 3).
  4. **Budget** : reconstitution indépendante de la fréquence des avancements.
  5. **Fuseau** : R6 inchangé (décalage borné accepté, journée longue vers l'ouest).
  6. **R8** : numéro différent OU baisse d'`elapsedRealtime`.
  7. **P11 honnête** : nouveau jour par la borne basse, sans confirmation.
- **Dernières corrections de la phase 2 (15/11, après une seconde relecture Gemini)** ; elles priment sur la liste précédente (son point 3 est remplacé) :
  1. **Invariant** : l'heure de confiance ne recule jamais d'un avancement à l'autre. Une confirmation (heure réseau, « Heure automatique » avant l'API 33, R4) peut l'avancer, jamais la faire reculer : heure de confiance = max(heure actuelle, heure confirmée) ; si l'heure confirmée est en retard, l'ancre est posée sur elle et l'heure de confiance stagne jusqu'à ce qu'elle la rattrape. Seule exception : la correction d'un jour provisoire.
  2. **Heure réseau dans un même démarrage** : adoptée instantanément seulement si l'ancre est `unconfirmed`, `provisional`, ou pas encore confirmée par le réseau dans ce démarrage. Ensuite, un saut de l'heure réseau de plus de 2 min suit les règles de l'heure du téléphone (R4 en avant, ignoré en arrière).
  3. **Jour provisoire (Q19)** : il dure jusqu'à la confirmation, pas jusqu'au premier changement de jour ; d'ici là les jours suivent l'ancre provisoire (heure du téléphone à l'installation + temps écoulé, `MIDNIGHT`), et non l'heure du téléphone : un saut d'heure est traité par R1 / R2 / R4 (reformulé le 15/11). À la confirmation, si le jour diffère : `DayChange` de cause `CORRECTION`, sans jour enjambé, qui porte le décalage en ms (`correctionMs`). Ce n'est pas un minuit.
  4. **Q20** : après un redémarrage, heure du téléphone à ±2 min de la borne basse = confirmation immédiate (rien à gagner). Au-delà : inchangé.
  5. **Q21** : oui, gardé (avant l'API 33, la première confirmation d'un jour provisoire repart aussi de l'heure du téléphone).
  6. **Point 5 de Gemini** (téléphone éteint en soirée hors ligne = jour vécu, validable) : rien n'est fait (§13).
- **Amendement de la phase 3 (15/11, après relecture Damien, Claude, Gemini)** ; ces décisions priment sur le §13 et le §15 :
  - **Q22 révisée** : redémarrage sur un jour provisoire, puis confirmation.
    - Jour confirmé **en avant** du jour provisoire → cause `REBOOT` : remise à zéro ; les stats restent sur leur jour, rien n'est déplacé.
    - Jour en arrière → `CORRECTION`, comme avant.
    - Raison : sinon cumuls, blocages et jokers de la veille seraient gardés toute la journée.
    - Fait dans `time/TrustedClock.kt` le 15/11.
  - **Q25 révisée** : au redémarrage, la borne basse repart de l'heure réelle estimée (`wallMs + (lastElapsedMs − elapsedMs)` de l'ancre, plus le temps de ce démarrage), et non de `lastNowMs`.
    - L'heure de confiance continue de stagner (elle ne recule jamais) au lieu d'avancer.
    - Raison : un redémarrage pendant une stagnation faisait passer minuit en quelques minutes.
    - Fait dans `time/TrustedClock.kt` le 15/11.
  - **Q26** : l'ancre de migration n'est **pas** provisoire. L'heure réseau est adoptée au premier avancement, sans `CORRECTION` ni décalage de l'historique.
  - **Q27 à Q33** : recommandations du §15.10 retenues. **Découpage** : 3a puis 3b.
  - **Corrections du 15/11 (Damien, après relecture Gemini)** ; elles priment sur le §15 (reportées au §15.4 et au §15.7) :
    - **Limites des jours provisoires** : la table jour → limites est stockée dans le DataStore `stats` (clé `provisional_limits`), dans le même `edit` que les lignes, `provisional_days` et `correction_done`. `day_limits` (DataStore des limites) n'est pas touché pendant le jour provisoire et reprend la main à la confirmation. La correction tient alors en **une seule écriture**, protégée par une seule clé. Test ajouté à `CorrectionStatsTest` : tué après l'écriture des stats, limites correctes à la relance.
    - **Décalage sur un jour existant** : si la cible `d + (to − from)` existe déjà, les deux lignes sont fusionnées (`mergedWith`), jamais écrasées. Cas impossible sur une installation neuve, verrouillé par un test.
    - **Q19 reformulée** : pendant le jour provisoire, les jours suivent l'**ancre provisoire** (heure du téléphone à l'installation + temps écoulé), et non l'heure du téléphone. Un saut d'heure est traité par R1 / R2 / R4 comme d'habitude. Code inchangé ; seul le texte change (point 3 ci-dessus, §13, §15.4).
    - **Ligne `CORRECTION` du tableau du §15.4** : « même jour, en arrière, ou en avant sans redémarrage ». Test ajouté à `TrustedClockTest` : installation neuve, jour provisoire, pas de redémarrage, heure réseau un jour en avant → `CORRECTION` (pas `REBOOT`).
- **Phase 4 (18/11, relecture Damien + Gemini du §16)** ; ces décisions priment sur le §16 :
  - **Q34, Q35, Q36, Q37, Q39, Q40** : recommandations du §16.9 retenues.
  - **Q38** : texte « PushBlock désactivé » (liste) et « PushBlock était désactivé » (phrase). Nouvel état d'écran : captures de l'objectif de la semaine aux quatre échelles (×1,0 / 1,3 / 1,5 / 2,0) à l'ARRÊT de la 4b, avec vérification que rien n'est coupé ni chevauchant.
  - **Q41 (remplace « coupure partielle : traitée plus tard » de Q4)** : chaque ligne de jour note sa durée sans surveillance, mesurée sur `elapsedRealtime` dans un même démarrage (téléphone éteint = sauté, `REBOOT`). Au-delà de **15 min**, le jour est RATÉ (`NotMonitored`), même si la ligne existe. Une reconnexion d'Android après une installation (quelques secondes) ne dépasse jamais ce seuil. Détail : §16.3.
  - **Q42** : `gaps_known_from` = **lendemain** du premier avancement du code de la phase 4, posé une seule fois.
- **Phase 5 (19/11, §17 validé par Damien, corrigé après relecture Gemini)** ; ces décisions priment sur le §17 :
  - **Q43 (a)** : une appli bloquée (état durable du minuteur, joker actif compris) ne reçoit pas de supplément ; le défi de blocage reste la seule sortie d'un blocage.
  - **Q44** : crédit en attente au retour → « Où mettre ton temps ? » réaffichée à la prochaine ouverture ; `ON_STOP` n'attribue plus rien.
  - **Q45** : crédit en attente au minuit de confiance → expire ; pompes et XP gardées, `freeMinutes` à 0.
  - **Q46** : délai avant l'écran de fin : médiane ≤ 300 ms et maximum ≤ 1 s sur 5 essais.
  - **Q47** : 5a (mécanique) puis 5b (affichage selon la maquette, validée le 19/11 : §17.6).
  - **Relecture Gemini** (reportée au §17) : gains de défis successifs additionnés dans `free_pending` (un seul choix) ; relecture du supplément APRÈS l'avancement et `StatsRepository.onMoment`, au chargement et à chaque changement de jour en direct ; toutes bloquées → pas de choix affiché ; « appli éligible » du §17 = surveillée et non bloquée ; Progrès ajoute `freeBonus` aux limites figées.

## 13. Phase 2 : questions Q12 à Q25 tranchées (15/11)

Module `time/TrustedClock.kt` : `TrustedClock.advance(ancre ou null, lecture)` → heure et jour de confiance, cohérence, `unconfirmed`, `provisional`, changement de jour (cause `MIDNIGHT` / `REBOOT` / `REANCHOR`, jours enjambés, sautés ou non).

- **Q12 (redémarrage sans date en avant)** : tranchée par la borne basse. L'heure du téléphone est ignorée après tout redémarrage ; 23 h 59 + redémarrage ne donne rien.
- **Q13 (API 33+ sans heure réseau)** : tranchée. Le jour avance sur la borne basse ; R4 en avant confirme après 24 h de temps réel.
- **Q14 (R8 contre Q5)** : tranchée. Plus de distinction avant / après l'ancre : borne basse dans tous les cas.
- **Q15 (heure réseau)** : modifié. Elle n'est adoptée instantanément qu'à la première confirmation d'un démarrage (ou sur une ancre `unconfirmed` / `provisional`) ; ensuite elle suit les règles de l'heure du téléphone. Elle ne fait jamais reculer l'heure de confiance.
- **Q16 (budget)** : gardé. Écart net signé ; reconstitution exacte (une unité par ms, `driftScaled`).
- **Q17 (écart stable)** : gardé. ±2 min autour de la valeur de départ pendant 24 h de temps réel.
- **Q18 (jours enjambés)** : seuls les jours strictement entre l'ancien et le nouveau jour sont signalés. Le cas « à confirmer plusieurs jours » disparaît : ces jours passent en `MIDNIGHT` sur la borne basse.

Conséquences des décisions, constatées par les tests (pas des choix du code) :
- Triche « date +1 j, redémarrage, hors ligne » (API 33+) : rien avant le vrai minuit ; après 24 h de temps réel, R4 confirme et le jour saute d'un cran (`REBOOT`), comme R4 dans un même démarrage.
- Nuit éteinte puis hors ligne : le nouveau jour commence en retard (minuit de la borne basse), puis l'heure est rattrapée 24 h plus tard par R4 (changement de jour en pleine journée).
- Q4 (« téléphone éteint = sauté ») : hors ligne, le premier jour franchi par la borne basse est `MIDNIGHT` (non sauté) alors que le téléphone était éteint ; seuls les jours entre la borne basse et l'heure confirmée sont sautés.

- **Q19 (jour provisoire corrigé)** : tranchée. `DayChange` de cause `CORRECTION` avec `correctionMs`, aucun jour enjambé ; le jour provisoire dure jusqu'à la confirmation. D'ici là, les jours suivent l'ancre provisoire (heure du téléphone à l'installation + temps écoulé), pas l'heure du téléphone ; un saut d'heure suit R1 / R2 / R4 (reformulé le 15/11, §12). Ce que la phase 3 en fait : §14.
- **Q20 (pendant `unconfirmed`)** : tranchée. Téléphone à ±2 min de la borne basse = confirmation immédiate ; au-delà, inchangé (R4 en avant après 24 h, jamais en arrière sans heure réseau).
- **Q21 (jour provisoire avant l'API 33)** : oui, gardé.

Non traité, volontairement : **point 5 de Gemini**. Un téléphone éteint en soirée puis rallumé hors ligne : la borne basse fait vivre la soirée comme du temps du même jour, et ce jour reste un jour vécu, donc validable. Rien n'est fait dans le module ; à revoir avec la série (phase 4) si besoin.

**`currentNetworkTimeClock()` quand « Heure automatique » est désactivée (source AOSP, branche `main`, lue le 15/11)** : oui, elle renvoie une heure. `SystemClock.currentNetworkTimeMillis()` appelle `TimeDetectorService.latestNetworkTime()`, qui rend la dernière suggestion réseau (`TimeDetectorStrategyImpl.getLatestNetworkSuggestion()`) et ne lève `DateTimeException` que s'il n'y en a aucune. `suggestNetworkTime()` enregistre la suggestion avant tout test du réglage ; ce réglage ne sert qu'à décider si l'horloge système est modifiée (`doAutoTimeDetection` : `setSystemClockAndConfidenceIfRequired` seulement si la détection automatique est activée). `NetworkTimeUpdateService` interroge le serveur NTP périodiquement et à chaque connexion réseau, sans regarder le réglage (activer le réglage ne fait qu'ajouter une interrogation). Limites : lu sur `main`, pas sur la branche Android 13 (où le même appel lisait le cache `NtpTrustedTime`) ; pas vérifié sur le Pixel ; après un redémarrage il n'y a pas d'heure réseau avant la première synchronisation.

Conséquences des dernières corrections, constatées par les tests :
- Une heure confirmée en retard fait **stagner** `nowMs` (jusqu'à plusieurs jours si l'heure de confiance avait pris de l'avance) : pendant ce temps `nowMs` ne mesure plus les durées.
- Dans un démarrage déjà confirmé par le réseau, une heure réseau en arrière est ignorée jusqu'au redémarrage suivant.

Passe finale (décisions de Damien, 15/11) : plus aucune question ouverte sur la phase 2.
- **Q22 (ancre provisoire ET non confirmée)** : tranchée. `CORRECTION` gardé, aucun jour enjambé. **Révisée le 15/11 (§12) : jour confirmé en avant = `REBOOT`.**
- **Q23 (confirmation à ±2 min et jour provisoire)** : confirmé. ±2 min met fin à `unconfirmed`, pas à `provisional`.
- **Q24 (jour provisoire confirmé sans changement de jour)** : tranchée. `TrustedTime.correctionMs` (`Long?`) est non nul seulement à l'avancement où un jour provisoire est confirmé avec un écart de plus de `TOLERANCE_MS`, même sans changement de jour. `DayChange.correctionMs` reste.
- **Q25 (stagnation)** : tranchée. Grâce et joker sont mesurés sur `elapsedRealtime` en phase 3 ; après un redémarrage pendant une stagnation, la borne basse repart de la dernière heure de confiance (code inchangé). **Révisée le 15/11 (§12) : elle repart de l'heure réelle estimée, et l'heure de confiance continue de stagner.**

## 14. À faire en phases 3 et 4 (décidé le 15/11)

- **Sur `CORRECTION`** : déplacer les lignes de stats et les limites du jour du jour provisoire vers le vrai jour (phase 3b, règles au §15.4). Les **entrées d'XP** du jour provisoire sont déplacées en **phase 4**, pas en phase 3. ~~Décaler `graceUntil` / `countedUntil` de `correctionMs`~~ : sans objet (amendement du 15/11, Q30). Grâce et durées sont en `elapsedRealtime`, et les instants des défis ne sont jamais décalés (ce sont les clés d'XP).
- **Pendant `provisional`** : pas de clôture de jour ni d'XP de jour.
- **Jours enjambés** : traités comme une plage (aucune ligne par jour).
- **P10 en deux tests précis** : service coupé (même démarrage) = série 1 ; téléphone éteint = série 2.
- **Inverser `XpStorageTest`** (P6 B).
- **Série** : elle part du premier jour confirmé ; les jours d'avant (jour provisoire) ne sont ni ratés ni sautés.
- **Grâce et joker** : mesurés sur `elapsedRealtime`, pas sur l'heure de confiance (qui peut stagner).
- **Phases 3/4 (ajouté à la validation de la phase 1)** : test « horloge reculée sous la veille, défi refusé par la garde d'horloge puis rattrapé au chargement : jamais crédité au dégressif d'un jour passé » (fermé par R5).
- **Phase 5 (ajouté à la validation de la phase 1)** : mesurer sur le téléphone le délai avant l'écran de fin du défi libre (`XpRepository.flush` attend toutes les écritures en cours).

## 15. Phase 3 : plan détaillé (15/11, amendé le 15/11 après relecture Damien, Claude, Gemini)

Lignes relevées sur `e879c46`. Chemins relatifs à `app/src/main/kotlin/com/pushblock/app/`. Questions Q26 à Q33 tranchées (§12, §15.10). Seul code déjà écrit : Q22 et Q25 révisées dans `time/TrustedClock.kt` (§12).

### 15.1 Lecture Android : un seul adaptateur

- **`time/ClockSource.kt`** (pur) : `fun interface ClockSource { fun read(): ClockReading }` ; c'est tout ce que le reste du code voit du téléphone.
- **`time/AndroidClockSource.kt`** : SEUL fichier Android de `time/`, seul lecteur des horloges du système.
  - heure murale `System.currentTimeMillis()` ; `SystemClock.elapsedRealtime()` ;
  - `Settings.Global.getInt(cr, Settings.Global.BOOT_COUNT)`, `SettingNotFoundException` → null (repli R8 sur la baisse d'`elapsedRealtime`) ;
  - fuseau `ZoneId.systemDefault()`, lu à chaque lecture (R6) ;
  - API 33+ : `SystemClock.currentNetworkTimeClock().millis()`, `DateTimeException` → null ;
  - API 31-32 : `Settings.Global.AUTO_TIME` (le même réglage que lit déjà `ui/screen/UsageDebugPanel.kt:62`) ; `apiLevel = Build.VERSION.SDK_INT`.
  - Coût : `currentNetworkTimeClock()` est un appel au système (binder). À chaque avancement (tick d'1 s pendant le comptage), c'est acceptable ; à mesurer en phase 6 (Q31).
- **`time/ClockState.kt`** (objet, pur côté JVM) : ce que les écrans lisent, sans jamais avancer l'horloge.
  - `today: StateFlow<Long>` (jour de confiance) et `status: StateFlow<ClockStatus>` (cohérente, `unconfirmed`, `provisional`, ancre : pour le panneau de la phase 6) ;
  - `elapsedNow()` (passe par la source) et `estimateNowMs()` = dernière heure de confiance + (elapsed − dernier elapsed), sans rien modifier (affichage seulement).
  - Avant le premier avancement, `today` vaut **null** (amendement du 15/11). Les écrans attendent le premier avancement et affichent leur état de chargement, comme avant le chargement des stats. Aucune valeur initiale au jour du téléphone, donc aucune exception « jour » dans le test de source.
- **Remplacement dans les tests** : `UsageTracker.clockSource` (`internal var`, comme `XpRepository.clock`) et `ClockState.source`. Dans les sources de test, `FakeClockSource` (champs modifiables : mur, elapsed, numéro de démarrage, fuseau, heure réseau, heure auto, API).
- Pour les tests purs du minuteur : `TimerHarness` (tests seulement). Il garde une ancre, avance `TrustedClock` depuis (mur, elapsed) et appelle le minuteur. Les tests existants gardent leur forme (`h.onTick(at(30, 5, 0))`) et leur sens ; seule la construction change.

### 15.2 Ancre : stockage, ordre d'écriture, migration

- **Où** : DataStore `usage`, clé texte `trusted_anchor` (`TrustedAnchor.encode()`). Elle est écrite dans **le même `edit {}`** que l'instantané du minuteur (`usage/UsageStore.kt:78-92`), donc ancre et minuteur sont toujours cohérents entre eux. Clés ajoutées dans ce même `edit` :
  - `apps_grace_elapsed` (§15.5).
- **Ordre (logique de P18, `UsageTracker.persistInOrder`)** : stats d'abord, puis minuteur + ancre en une écriture.
  - Tué entre les deux : l'ancre relue est l'ancienne. L'avancement suivant refait le même calcul : même changement de jour, signalé à nouveau, sur un instantané du minuteur aussi ancien. Il est donc refait une fois, pas deux.
  - Côté stats : les lignes déjà écrites se fusionnent, et la clôture est idempotente (un jour n'est figé qu'une fois).
  - Seule opération à protéger : la correction (§15.4), rendue idempotente par une clé.
- **Sauvegarde forcée** à chaque `dayChange` ou `correctionMs` non nul, et **quand une appli devient bloquée** (amendement du 15/11). Aujourd'hui, on sauvegarde seulement sur demande, à l'arrêt du comptage et toutes les 10 s. Hors de ces cas, l'ancre n'est sauvegardée qu'avec le minuteur : au plus une minute de retard (battement de la notification). Ce n'est pas une perte : elle se recalcule.
- **Cadence de sauvegarde** : `lastSaveMs` (`usage/UsageTracker.kt:83`, `:119`, `:329-334`) passe en `elapsedRealtime`. Un saut d'heure ne doit ni bloquer ni déclencher les sauvegardes périodiques.
- **Publication** : le jour de confiance peut être publié (`ClockState.today`) avant l'écriture de l'ancre, parce qu'il se recalcule à l'identique. La règle « écrire avant de publier » du projet vise la mémoire d'XP (`level_seen`, XP vue), qui ne se recalcule pas ; elle reste respectée.
- **Migration (téléphone déjà installé, pas de `trusted_anchor`)**, **non provisoire** (Q26, décision du 15/11) :
  - Graine : `TrustedAnchor(wallMs = lastWallMs, elapsedMs = lastElapsedMs, bootCount = null, zone actuelle, trustedDay = dayEpoch sauvegardé, lastElapsedMs, lastNowMs = lastWallMs, provisional = false)`, puis `TrustedClock.advance(graine, lecture)`. Le module applique ses règles sans cas particulier :
    - même démarrage (elapsed plus grand) : R1 / R2 ;
    - elapsed plus petit : redémarrage, borne basse.
  - L'heure réseau est adoptée au premier avancement (graine sans `networkConfirmed`) : jamais de `CORRECTION`, jamais de décalage de l'historique. Le jour ne recule pas (R5).
  - Pas de `provisional_since` : le jour provisoire n'existe que pour une installation neuve.
  - Sans `lastWallMs` / `lastElapsedMs` (très ancienne sauvegarde) ou sans sauvegarde : `advance(null, lecture)`, comme une installation neuve.
  - Fonction pure `time/AnchorMigration.kt`, testée seule. Les anciennes clés `last_wall_ms` / `last_elapsed_ms` sont lues une fois, puis plus écrites (Q27).
  - Ancienne grâce en heure murale : convertie une fois. Reste = grâce − heure murale, borné à [0, durée du joker réglée], d'où la fin en elapsed = elapsed actuel + reste.

### 15.3 Un seul point d'avancement, et le jour jusqu'aux écrans

- **Un seul appel à `TrustedClock.advance`** : `UsageTracker.advanceClock()`, privé, appelé :
  - en tête de `mutate` (`usage/UsageTracker.kt:316-318`, à la place de `System.currentTimeMillis()`) ;
  - une fois dans `ensureLoaded` (`:102`, après la lecture de l'ancre).
  - Le résultat est un `Moment(nowMs, elapsedMs, day, zone)`, avec le `DayChange` et le `correctionMs` éventuels. Il est passé au minuteur, au temps d'écran et aux stats. Plus personne d'autre ne lit l'heure pour décider d'un jour ou d'une durée.
- Passent donc tous par cet avancement :
  - événements d'accessibilité, tick d'une seconde ;
  - `heartbeat()`, appelé chaque minute par la notification (`service/MonitorForegroundService.kt:52`) : le jour change donc au plus une minute après minuit, même sans événement ;
  - `refresh()` au retour de l'appli, défis, jokers, réglages ;
  - **`onClockEvent`** (`ACTION_TIME_CHANGED` / `ACTION_TIMEZONE_CHANGED`, `service/PushBlockAccessibilityService.kt:263`) : il passe par `mutate`, donc il avance enfin l'horloge (**P21**).
- **Avant la fin du chargement** (`loaded` faux), il n'y a pas d'ancre : aucun avancement, aucun temps compté, seul l'état (premier plan, écran) est noté. Perte au plus de quelques dixièmes de seconde, au lieu de compter dans un jour encore inconnu (Q28).
- **Écrans** : `ClockState.today`, en flux.
  - `HomeViewModel` le combine avec ses autres sources. L'Accueil change donc de jour tout seul ; aujourd'hui, il relit `todayEpoch()` à chaque reconstruction.
  - `ProgressHubScreen`, `ProgressDetailScreen`, `GoalDetailScreen` et `JourneyScreen` le collectent (`collectAsStateWithLifecycle`).
  - Heure du jour de l'Accueil (tuile de 21 h, `ui/screen/HomeViewModel.kt:126`) : `ClockState.estimateNowMs()` dans le fuseau de l'ancre.
- `StatsRepository.todayEpoch()` **disparaît** (`stats/StatsRepository.kt:30`). Le compilateur liste alors tous les appelants, et le test de source interdit le nom.

### 15.4 Chaque cause de changement de jour

« Remise à zéro » = ce que fait aujourd'hui le vrai minuit (`usage/UsageTimer.kt:241-250`) :
- cumuls à 0 et blocages levés ;
- `onRealMidnight` (assouplissements en attente) ;
- jokers rechargés, défis du jour à 0, plafond du défi libre à 0 ;
- semaine suivante.

| Cause | Minuteur | Temps d'écran | Stats | Limites du jour (`DayLimitsRepository`) |
|---|---|---|---|---|
| `MIDNIGHT` (temps prouvé ; aussi la borne basse après un redémarrage) | remise à zéro ; intervalle compté coupé par la formule ci-dessous | même coupe | clôture des jours < `to` (sauf `provisional`) ; jours enjambés : aucune ligne, plage notée « non sautée » | `ensureDay(to)` après le minuit (comme aujourd'hui) |
| `REBOOT` (heure confirmée après un redémarrage, y compris sur un jour provisoire confirmé **en avant**, Q22 révisée) | remise à zéro (c'est un vrai nouveau jour) ; même formule de coupe (en pratique tout va à `to`) | même coupe | clôture des jours < `to` ; plage `crossed` notée « sautée » ; sur un jour provisoire : les lignes restent sur leur jour, **rien n'est déplacé** | `ensureDay(to)` |
| `REANCHOR` (R4 en avant, heure réseau) | comme `REBOOT` | même coupe | comme `REBOOT` | `ensureDay(to)` |
| `CORRECTION` (jour provisoire d'une **installation neuve** remplacé : même jour, en arrière, ou en avant sans redémarrage ; en avant après un redémarrage c'est `REBOOT`) | **pas** de remise à zéro (ce n'est pas un minuit) : `dayEpoch = to`, `weekStart = mondayOf(to)` (seul cas où la semaine peut reculer), jokers, cumuls, plafond gardés ; l'intervalle en cours va entièrement à `to` | tout à `to` | jours écrits pendant le jour provisoire décalés de `to − from` (règles ci-dessous) ; clé d'idempotence | limites de chacun de ces jours décalées de même |

- **Coupe d'un intervalle compté au changement de jour** (amendement du 15/11 ; minuteur et temps d'écran, même fonction pure) :
  - `durée` = elapsed écoulé depuis le dernier point ;
  - le nouveau jour reçoit `min(durée, max(0, nowMs − début du jour to dans Moment.zone))` ;
  - l'ancien jour reçoit le reste.
  - La somme vaut toujours la durée : aucun temps créé ni perdu, même si l'heure de confiance a sauté (fuseau, correction de 2 min) ou stagne.
  - Tests : changement de fuseau vers l'est pendant le comptage ; saut de +2 min à 23 h 59 (dans la tolérance) ; stagnation.
- **Règles de `CORRECTION` côté stats (phase 3b, amendement du 15/11)** :
  - Seulement pour le jour provisoire d'une **installation neuve** (la migration n'est jamais provisoire, Q26).
  - Ne décale **que les jours écrits pendant le jour provisoire**, notés explicitement : clé `provisional_days` du DataStore `stats`, un jour ajouté à chaque écriture faite pendant `provisional`, dans le même `edit` que les lignes. Jamais un jour clos : il n'y a aucune clôture pendant `provisional`, et un jour clos rencontré est laissé en place et journalisé (cas impossible, verrouillé par un test).
  - Calcul **depuis une copie prise avant** : `nouvelles lignes = lignes hors provisional_days + {d + (to − from) : copie[d]}`, en une passe. Jamais de décalage en place jour par jour, donc pas de cascade J → J+1 → J+2 quand les jours provisoires se suivent.
  - Si la cible `d + (to − from)` existe déjà : fusion avec `mergedWith`, jamais d'écrasement (cas impossible sur une installation neuve, verrouillé par un test).
  - **Limites du jour** déplacées pour **tous** ces jours (corrigé le 15/11, §12). Pendant `provisional`, les limites de début de journée de chaque jour provisoire sont stockées dans le DataStore `stats` (clé `provisional_limits`, table jour → limites), dans le **même `edit`** que les lignes, `provisional_days` et `correction_done`. `day_limits` n'est pas touché pendant le jour provisoire et reprend la main à la confirmation. La correction tient donc en une écriture, protégée par une seule clé. À la confirmation, chaque jour est clos avec ses propres limites.
  - Les **entrées d'XP** du jour provisoire sont déplacées en **phase 4**, pas en phase 3 (§14).
  - `provisional_days` est vidé dans la même écriture que la correction.

- **Plage de jours enjambés** (§14) : aucune ligne par jour. Elle est notée dans les stats : clé `crossed` du DataStore `stats`, liste `de-à:sauté|non`, écrite dans le même `edit` que les jours. La phase 4 en tire l'état « sauté » ; la phase 3 l'écrit seulement (Q29).
- **Pendant `provisional`** :
  - `freezePastDays` ne clôt rien (donc pas de `day_valid`, pas d'XP de jour) ;
  - **aucune purge des stats** : `StatsData.update(day)` purge sous le jour écrit (`stats/StatsData.kt:117`), donc un jour provisoire très en avance effacerait l'historique. Test : jour provisoire +400 jours, historique gardé ;
  - le minuteur suit l'ancre provisoire (heure du téléphone à l'installation + temps écoulé, `MIDNIGHT`, Q19 reformulée) ; un saut d'heure suit R1 / R2 / R4 ;
  - la clôture se fait à la première confirmation.
- **Décalages** (Q30, §14 amendé) : grâce, joker et durées sont en `elapsedRealtime` (§15.5), qu'une correction ne touche pas. Les instants des stats ne sont **pas** décalés :
  - `challengeLog.atMs` est la clé d'XP `pushups:<instant>` : la décaler ferait rattraper le défi une seconde fois au chargement ;
  - heures du graphique : seul l'affichage horaire du jour provisoire est imprécis.
- **Idempotence de la correction** : clé `correction_done = "<from>><to>"`, écrite dans le même `edit` que les lignes décalées, `provisional_limits` décalé et `provisional_days` vidé. Ordre :
  1. stats (lignes + limites provisoires + clé) ;
  2. minuteur + ancre non provisoire.
  - Tué entre les deux : l'ancre relue est encore provisoire et la correction revient, mais `provisional_days` est vide et la clé est là : rien n'est décalé deux fois, et les limites relues sont celles de la même écriture.
- `correctionMs` sans changement de jour : rien à faire en phase 3 (aucun instant de logique en heure de confiance n'est stocké). Il est seulement journalisé.

### 15.5 Grâce et joker sur `elapsedRealtime` (Q25)

- `UsageTimer.graceUntil` devient `graceUntilElapsed` (fin en `elapsedRealtime`). Le renommage oblige le compilateur à lister chaque lecteur :
  - `UsageState.graceUntil` / `graceOf` / `blockTarget(now)` : `usage/UsageTimer.kt:26`, `:49`, `:58-61` ;
  - `useEmergency` `:393`, `setGraceUntil` `:438`, suspension du minuteur `:263` ;
  - `completeChallenge` (`usage/UsageTracker.kt:223`).
- Appelants qui passent aujourd'hui l'heure murale, et passeront `ClockState.elapsedNow()` :
  - `service/PushBlockAccessibilityService.kt:124`, `:154`, `:189`, `:207` (et `:168`, `overlayShownAtMs`, comparé au même `now`) ;
  - `block/BlockActivity.kt:44`, `:53`, `:71` ;
  - `block/BlockController.shouldLaunch` (grâce et anti-rebond `lastLaunchMs` sur la même base) ;
  - `ui/screen/HomeViewModel.kt:70`, `:75`, `:113` (décompte du joker) ;
  - `ui/screen/UsageDebugPanel.kt:57`, `:71-75`.
- **Notification** (`service/MonitorNotificationModel.from`) : `from(s, elapsedNow, wallNow)`. Le chronomètre système veut une heure murale : `endMs = wallNow + (fin − elapsedNow)`. Conversion d'affichage, exception légitime.
- **Durées du minuteur** (P13) : mesurées en `elapsedRealtime` comme le temps d'écran (`usage/ScreenTimeTracker.kt:69`). `countedUntil` devient `countedSinceElapsed`. L'heure de confiance ne sert qu'à couper au changement de jour, par la formule du §15.4 (nouveau jour = `min(durée, max(0, nowMs − début du jour))`, ancien jour = le reste). Elle peut stagner (§13) ; l'elapsed, non.
- **À travers un redémarrage** (sauvegarde : `apps_grace_elapsed`, dans le même `edit` que l'ancre) :
  - reste au dernier avancement = fin − `ancre.lastElapsedMs` ;
  - après le redémarrage : fin = elapsed actuel + max(0, reste − elapsed actuel), puisqu'au moins le temps de ce démarrage s'est écoulé.
  - Le temps entre le dernier avancement et l'arrêt est perdu en faveur de l'utilisateur : au plus une minute (battement). Pour savoir qu'il y a eu redémarrage, il faut ajouter **`TrustedTime.rebooted`** au module (champ de sortie, test ajouté à `TrustedClockTest`) ; c'est le seul changement du module qui reste pour la phase 3a (Q32). Q22 et Q25 révisées sont déjà faites (15/11).

### 15.6 Inventaire complet des lectures d'heure (code principal)

Phase 3 = remplacé en phase 3 ; Phase 4 = côté XP et série (R7) ; Légitime = reste, avec sa raison.

| Fichier:ligne | Lecture | Sort |
|---|---|---|
| `stats/StatsRepository.kt:30` | `todayEpoch()` = `LocalDate.now()` | Phase 3 : supprimé |
| `stats/StatsRepository.kt:50` | `purge(todayEpoch())` au chargement | Phase 3 : plus de purge au chargement (P17) ; la purge reste dans `update(day)` (`stats/StatsData.kt:117`), sous le jour de confiance, et **jamais pendant `provisional`** |
| `stats/StatsRepository.kt:55`, `:60` | `endMs = System.currentTimeMillis()` par défaut | Phase 3 : `endMs` et zone passés par le `Moment` |
| `stats/StatsRepository.kt:67-68`, `:75-76` | instant et jour du défi | Phase 3 : `max(Moment.nowMs, dernier instant + 1)`, strictement croissant même après un redémarrage du processus (dernier instant relu dans `challengeLog` au chargement des stats), et `Moment.day` |
| `stats/StatsRepository.kt:93` | jour du joker | Phase 3 |
| `stats/StatsData.kt:78`, `:88` | `zone = ZoneId.systemDefault()` par défaut | Phase 3 : paramètre obligatoire |
| `usage/UsageTimer.kt:145`, `:190`, `:193` | fuseau figé, `dayOf`, `startOfDay` | Phase 3 : jour du `Moment`, coupe au minuit dans `Moment.zone` |
| `usage/UsageTimer.kt:200-204`, `:226-258` | `isRealDayChange`, `lastWallMs` / `lastElapsedMs` | Phase 3 : supprimés |
| `usage/ScreenTimeTracker.kt:24`, `:50`, `:52`, `:58-62` | idem | Phase 3 |
| `usage/UsageTracker.kt:41`, `:54` | `SystemClock.elapsedRealtime()` | Phase 3 : par la source |
| `usage/UsageTracker.kt:44` | heure du message de journal | Légitime : diagnostic (heure du téléphone affichée) |
| `usage/UsageTracker.kt:102`, `:318` | `now` du chargement et de `mutate` | Phase 3 : `advanceClock()` |
| `usage/UsageTracker.kt:122`, `:126`, `:135`, `:151`, `:162`, `:326` | `todayEpoch()` (limites, chargement de l'XP, clôture, entrées de l'XP) | Phase 3 (`:126` et `:151` : l'XP reçoit le jour de confiance dès la phase 3 ; son horloge interne reste en phase 4) |
| `service/PushBlockAccessibilityService.kt:124`, `:154`, `:168`, `:189`, `:207` | grâce, blocage, surcouche | Phase 3 (elapsed) |
| `service/PushBlockAccessibilityService.kt:116`, `:253` | rafraîchissement des claviers | Légitime : minuterie interne en elapsed |
| `service/MonitorForegroundService.kt:59`, `:73` | modèle de la notification | Phase 3 : elapsed + mur (chronomètre) |
| `block/BlockActivity.kt:44`, `:53`, `:71` | `blockTarget(now)` | Phase 3 (elapsed) |
| `ui/screen/HomeViewModel.kt:70`, `:75`, `:95`, `:107`, `:126` | horloge de l'Accueil, jour, heure du jour | Phase 3 |
| `ui/screen/ProgressHubScreen.kt:85`, `ui/screen/ProgressDetailScreen.kt:125`, `ui/screen/GoalDetailScreen.kt:120`, `ui/screen/JourneyScreen.kt:160` | `todayEpoch()` | Phase 3 (flux `ClockState.today`) |
| `ui/screen/UsageDebugPanel.kt:57`, `:71-75`, `:143-157` | grâce affichée, jour des outils d'XP | Phase 3 |
| `ui/screen/UsageDebugPanel.kt:62` | `AUTO_TIME` | Phase 6 : l'état vient de `ClockState.status` |
| `ui/screen/ProgressDetailScreen.kt:419` | `todayEpoch()` dans un `@Preview` | Phase 3 (le nom disparaît) : jour fixe |
| `progress/ProgressSources.kt:66` | zone par défaut (pompes par heure) | Phase 3 : zone passée (la même que les heures des stats) |
| `progress/ProgressDebug.kt:35` | zone et `nowMs` par défaut | Légitime : faux jeu de données du panneau développeur (le jour est passé par l'appelant) |
| `xp/XpRepository.kt:85`, `:235`, `:268`, `:315`, `:324` | horloge de l'XP | Phase 4 (R7) |
| `xp/XpRepository.kt:177`, `:254`, `:336`, `xp/XpRebuild.kt:44`, `xp/XpClock.kt` | garde d'horloge | Phase 4 (`XpClock` supprimé, P6) |
| `xp/XpState.kt:44`, `:56` | jour d'un niveau d'après `atMs` | Phase 4 (jour de l'entrée) |
| `journey/ParcoursSemantics.kt:24` | `LocalDate.now().year` | Phase 4 (année du jour de confiance) |
| `service/ServiceJournal.kt:12`, `:59` | journal du service | Légitime : diagnostic |
| `recording/SessionRecorder.kt:110` | nom de fichier vidéo | Légitime |
| `ui/screen/HomeScreen.kt:418` | 7 appuis pour les outils développeur | Légitime : délai entre appuis |
| `time/AndroidClockSource.kt` | — (nouveau) | Légitime : l'adaptateur, seule exception de `time/` (`ClockState.today` vaut null avant le premier avancement : aucune lecture d'heure) |

**Test de source** (`horloge/SourceHorlogeTest.kt`, sur le modèle de `mouvement/Phase5bGardesTest.kt`) :
- Il parcourt `app/src/main/kotlin` et cherche `todayEpoch`, `LocalDate.now(`, `LocalDateTime.now(`, `Instant.now(`, `ZonedDateTime.now(`, `OffsetDateTime.now(`, `Calendar.getInstance(`, `Date(`, `System.currentTimeMillis()`, `System.nanoTime(`, `Clock.system`, `SystemClock.elapsedRealtime()`, `ZoneId.systemDefault()`, `TimeZone.getDefault(`, `currentNetworkTime`, `BOOT_COUNT`, `AUTO_TIME`, et `TrustedClock.advance(` (seulement dans `UsageTracker`).
- `Date(` est cherché comme appel isolé (précédé d'un caractère qui n'est ni une lettre ni un chiffre), pour ne pas prendre `LocalDate(` ni `update(`.
- Exceptions : une liste (fichier, motif, **nombre exact**, raison). Une occurrence de plus dans un fichier excepté fait échouer le test.
- Fin de phase 3 : les lignes Légitime et Phase 4 du tableau (y compris `UsageDebugPanel.kt:62` jusqu'à la phase 6).
- Phase 4 : les exceptions `xp/` et `journey/` disparaissent.
- Phase 6 : il ne reste que l'adaptateur et les diagnostics.

### 15.7 Tests

- **Phase 0 réactivés**, scénarios et assertions inchangés ; seule l'entrée passe par `TimerHarness` / `FakeClockSource` :
  - `ReproMinuteurTest` : P1 ×2, P2 ×2, P7, P11 ×2, P13 (8 tests).
  - P11 « elapsed plus grand » passe par la migration (instantané sans ancre). On ajoute la variante avec ancre et `BOOT_COUNT` (le vrai cas après la phase 3).
  - P2 : le test fait aujourd'hui `TimeZone.setDefault` (fuseau du processus). Il passe au fuseau de `FakeClockSource`, même attendu.
- **Nouveaux** (§9 et ce plan) :
  - `AnchorMigrationTest` : même démarrage, redémarrage, sans `lastWallMs`, ancienne grâce convertie et bornée.
  - `AnchorMigrationTest` (suite) : la migration n'est jamais provisoire ; heure réseau adoptée au premier avancement sans `CORRECTION` ni décalage de l'historique.
  - `UsageStoreAnchorTest` : ancre et grâce elapsed relues.
  - `DayCauseTimerTest` : les quatre causes du §15.4, une ligne du tableau par test, minuteur et temps d'écran. Plus : jour provisoire, nuit éteinte, réseau au matin → `REBOOT` et remise à zéro, lignes de stats laissées sur leur jour (Q22 révisée).
  - `CoupeMinuitTest` (fonction pure de coupe, minuteur et temps d'écran) : changement de fuseau vers l'est pendant le comptage ; saut de +2 min à 23 h 59 ; stagnation ; dans tous les cas, somme des deux parts = durée elapsed.
  - `CorrectionStatsTest` : même jour, jour en arrière ; jours provisoires consécutifs décalés sans cascade (copie prise avant) ; seuls les jours de `provisional_days` bougent ; jour clos jamais déplacé ; limites de chaque jour déplacées ; rejouée sans double décalage (clé) ; tué après l'écriture des stats, limites correctes à la relance ; cible déjà existante fusionnée (`mergedWith`), jamais écrasée.
  - `ProvisionalFreezeTest` : aucune clôture ni purge pendant `provisional` (jour provisoire +400 jours : historique gardé) ; clôture à la confirmation, chaque jour avec ses limites.
  - Sauvegarde : forcée quand une appli devient bloquée ; cadence `lastSaveMs` en elapsed (un saut d'heure ne déclenche ni ne bloque la sauvegarde périodique).
  - `CrossedRangeTest` : plage notée, sautée ou non, pas de ligne par jour.
  - Grâce : joker pendant un recul de 3 h (P7) ; joker à travers un redémarrage ; joker pendant une stagnation.
  - `onClockEvent` avance (P21) ; semaine après un changement d'heure (P24).
  - Purge : date +400 jours, historique gardé (P17). Écritures jamais sous un jour passé (P5 A et B : 1970 au démarrage).
  - Instants de défi strictement croissants pendant une stagnation, **et après un redémarrage du processus** (dernier instant relu dans les stats).
  - Test de source (§15.6) ; `TrustedClockTest` : `rebooted` ; installation neuve, jour provisoire, pas de redémarrage, heure réseau un jour en avant → `CORRECTION` (pas `REBOOT`).
  - Test d'ordre : stats puis (minuteur + ancre), tué entre les deux, état relu cohérent.
  - **XP figée entre les phases 3 et 4** (§15.9) : défi daté en heure de confiance sous un recul d'horloge, refusé par `XpClock` comme aujourd'hui. Le test fige ce comportement ; la phase 4 l'inverse.
  - **Tué juste après minuit, entre les stats et l'ancre, puis redémarrage hors ligne** :
    - le défi est dans la ligne du nouveau jour des stats ; l'ancre relue est celle d'avant minuit, et la borne basse peut être encore la veille ;
    - attendu : défi et XP **retardés, jamais perdus**, crédités quand le jour de confiance atteint ce jour (rattrapage « veille + aujourd'hui » du chargement) ;
    - aucune écriture sous un jour passé entre-temps.
- **Tests existants qui changent de sens** :
  - `ClockEmergencyTest.reboot_then_new_day_resets` (`usage/ClockEmergencyTest.kt:74`) : la borne basse (29 à 23 h 01) n'a pas passé minuit, donc plus de remise à zéro sans confirmation. Il devient « redémarrage + heure réseau → remise à zéro » ; sa version sans réseau devient « rien remis ».
  - `ClockEmergencyTest.clock_moved_forward_past_midnight_does_not_reset` (`:47`) et `clock_moved_backward_does_not_reset_either` (`:65`) : même attendu ; seul le message « horloge modifiée » (`onLog`) change de source (Q33). Même chose pour `restore_with_clock_changed_without_reboot_does_not_reset` (`:87`) et `FreeCreditTest.cap_is_not_reset_when_the_clock_is_changed`.
  - `ScreenTimeTrackerTest.elapsed_going_backwards_after_reboot_counts_nothing_but_adopts_the_day` : le jour adopté est celui de la borne basse, pas le jour mural.
  - `UsageTimerTest.midnight_clears_block_required` (`simulateMidnight`, `UsageTimer.kt:442-446`) : `simulateMidnight` devient « applique une remise à zéro `MIDNIGHT` sans toucher à l'ancre » (outil développeur), même effet visible.
  - `ClockEmergencyTest.emergency_is_grace_without_reset_then_block_returns` et les 9 lecteurs de grâce de `PerAppUsageTest` : les instants de grâce passent en elapsed (même scénario).
  - `ReproStockageTest.kt:40` (`todayEpoch()`) : jour de `ClockState`.
  - Tous les constructeurs `UsageTimer(zone, elapsedNow = …)` des 10 classes listées par `grep` (`UsageTimerTest`, `PerAppUsageTest`, `ClockEmergencyTest`, `ChallengesTodayTest`, `FreeCreditTest`, `ScreenTimeTrackerTest`, `SettingsStateTest`, `WeeklyGoalsTest`, `ReproMinuteurTest`, `ReproDefiLibreTest`) passent par `TimerHarness`. C'est un changement mécanique, sans changer d'attendu.
- Captures : aucun écran ne change d'apparence en phase 3, donc pas de capture. Les tests de capture existants doivent rester identiques au pixel (jour figé par `FakeClockSource`).

### 15.8 Découpage : 3a puis 3b, un ARRÊT chacune (retenu le 15/11)

La phase touche une vingtaine de fichiers principaux et une dizaine de classes de test. Le minuteur est réécrit en profondeur, et l'erreur la plus probable est un mélange de deux sources du jour. Couper permet de valider le cœur (jamais enfermé à tort, jamais débloqué sans pompes) avant de déplacer des données.

- **3a — Horloge branchée, minuteur et temps d'écran.**
  - Adaptateur, `ClockState`, `TimerHarness` / `FakeClockSource`.
  - Ancre dans `usage`, avec migration non provisoire. Sauvegarde forcée au changement de jour et au blocage ; `lastSaveMs` en elapsed.
  - `advanceClock()` unique (P21) ; `TrustedTime.rebooted`.
  - `UsageTimer` et `ScreenTimeTracker` sur `Moment` : durées en elapsed (P13), coupe au changement de jour (§15.4), grâce et joker en elapsed avec le redémarrage (P7), causes `MIDNIGHT` / `REBOOT` / `REANCHOR` / `CORRECTION` côté minuteur, semaine (P24).
  - ~~`todayEpoch()` renvoie déjà le jour de confiance ; avant le premier avancement, il n'est appelé par personne~~ : **faux** (grep du 15/11 : purge au chargement des stats, défis et jokers pendant le chargement, ViewModel de l'Accueil, écrans Progrès, panneau développeur, tests d'écran). **Décision du 15/11 (option C)** :
    1. `ensureLoaded` lit l'ancre et avance l'horloge AVANT de charger les stats (la purge au chargement reçoit le jour de confiance ; sa suppression, P17, reste en 3b).
    2. Défis, défi libre, jokers et XP (`completeChallenge`, `completeFreeChallenge`, `applyFreeCredit`, `useEmergency`, `evaluateXp`) **attendent** la fin du chargement, jamais ignorés (Q28 ne vise que les événements d'accessibilité). Ils lisent le jour par `UsageTracker.trustedDay()`, qui lève une erreur sans avancement.
    3. `todayEpoch()` = **affichage seulement** : jour de confiance, ou jour du téléphone avant le premier avancement (repli d'affichage, supprimé en 3b). Aucun code d'écriture ne l'appelle.
    4. Tests d'écran : `FakeClockSource` / `ClockState` (`TrustedDayRule`), sans charger `UsageTracker`. P2 réactivé en 3a.
  - **Limite entre 3a et 3b : repli d'affichage.** Avant le premier avancement (quelques dixièmes de seconde au démarrage), les écrans affichent le jour du téléphone ; les écritures, jamais.
  - Réactive P1, P2, P7, P11, P13.
  - ARRÊT : tableau scénario / attendu / obtenu, classes touchées lancées, `TrustedClockTest`, compilation des tests.
- **3b — Jours et stats.**
  - Stats sous le `Moment` (jour, instants strictement croissants, zone) : P5, purge P17.
  - Clôture et purge suspendues pendant `provisional`.
  - `CORRECTION` côté stats et limites (`provisional_days`, copie prise avant, limites par jour, clé d'idempotence), plage `crossed` notée.
  - `todayEpoch()` supprimé, écrans en flux (attente du premier avancement).
  - Test de source et sa liste d'exceptions.
  - ARRÊT avec **suite complète** (`/suite-tests`).

Entre 3a et 3b, une correction de jour provisoire laisse les lignes de stats à l'ancien jour. C'est la limite connue de 3a, sans effet sur un téléphone qui a l'heure réseau dès le premier avancement (le Pixel).

### 15.9 Risques

- **Stagnation** de l'heure de confiance (§13) : deux défis peuvent recevoir le même instant, donc la même clé d'XP `pushups:<instant>`, et le second ne serait pas crédité. Parade : l'instant du défi est `max(nowMs, dernier instant + 1)`, le dernier instant étant relu dans les stats au chargement (le processus peut redémarrer pendant une stagnation). Test dédié.
- **Phase 3 sans la phase 4** : l'XP reçoit le jour de confiance mais garde `XpClock` (heure murale). Sous un recul d'horloge, les crédits restent refusés comme aujourd'hui (P6 B, phase 4). Le défi est d'ailleurs daté en heure de confiance, donc « dans le futur » pour `XpClock` : même refus, pas de nouveau trou. À vérifier par un test qui fige ce comportement jusqu'à la phase 4.
- **Coût de `currentNetworkTimeClock()`** à chaque tick : à mesurer sur le Pixel (Q31).
- **Migration non provisoire** (Q26) : si l'heure du téléphone est en avance au moment de la mise à jour, le jour sauvegardé est gardé (R5), et l'heure réseau ne le fait pas reculer. Les jours changent de nouveau quand l'heure réelle le rattrape (stagnation). C'est le prix de « jamais de décalage de l'historique ».
- **Tué entre les stats et l'ancre juste après minuit** : le défi peut se trouver dans un jour encore « à venir » pour l'ancre relue. Il est retardé, jamais perdu (test au §15.7).
- **Avant chargement** : quelques dixièmes de seconde d'usage non comptés (Q28).
- **Ampleur des tests** : environ 100 tests passent par `TimerHarness`. Le risque est d'en changer le sens sans le voir ; chaque test qui change d'attendu est listé au §15.7, tous les autres gardent leurs assertions mot pour mot.

### 15.10 Questions (tranchées par Damien le 15/11, §12)

Décisions : Q22 et Q25 révisées (§12, déjà faites dans le module) ; **Q26 : non** (migration jamais provisoire) ; **Q27 à Q33 : recommandations retenues** ; **découpage 3a puis 3b**.

- **Q26. Migration : l'ancre de migration est-elle provisoire ?** Recommandation d'alors : oui. **Décision : non.** L'heure réseau est adoptée au premier avancement, sans `CORRECTION` ni décalage de l'historique.
- **Q27. Anciennes clés `last_wall_ms` / `last_elapsed_ms`** : les effacer à la première sauvegarde, ou les laisser ? Recommandation : **les effacer** (une seule vérité ; un retour à une version précédente repartirait de toute façon sur l'ancien comportement).
- **Q28. Événements reçus avant la fin du chargement** : ne rien compter (recommandé), ou compter dans un jour mural provisoire puis fusionner ? Recommandation : **ne rien compter** (quelques dixièmes de seconde au pire, aucune écriture dans un jour inconnu).
- **Q29. Noter la plage de jours enjambés dès la phase 3** (clé `crossed` des stats), pour que la phase 4 sache quels jours ont été sautés ? Recommandation : **oui** ; sinon les sauts vécus entre la phase 3 et la phase 4 sont perdus.
- **Q30. Amender le §14 « décaler `graceUntil` / `countedUntil` / instants de `correctionMs` »** : grâce et durées en elapsed rendent le décalage inutile ; les instants des défis ne sont jamais décalés (clés d'XP). Recommandation : **amender**.
- **Q31. Heure réseau** : la lire à chaque avancement, ou au plus une fois par minute (dernière valeur gardée) ? Recommandation : **à chaque avancement en 3a**, mesure du coût en phase 6, passage à une fois par minute seulement si la mesure le demande.
- **Q32. Joker à travers un redémarrage** : reste diminué du temps depuis le démarrage (recommandé, champ `TrustedTime.rebooted` ajouté au module), ou joker terminé à tout redémarrage (plus simple, plus dur pour l'utilisateur) ? Recommandation : **reste diminué**.
- **Q33. Journal « horloge modifiée »** (`onLog`, panneau développeur) : le message vient désormais de `TrustedTime.coherent` (passage à incohérent, puis retour). Recommandation : **oui**, un message à chaque passage, pas à chaque avancement.
- **Découpage** : 3a puis 3b (§15.8). Recommandation : **oui**.

## 16. Phase 4 : plan détaillé (18/11, corrigé après relecture Damien + Gemini, VALIDÉ par Damien le 18/11 avec trois ajouts : déconnexion du service, chargements, Accueil)

Lignes relevées sur `2ea6b88`. Chemins relatifs à `app/src/main/kotlin/com/pushblock/app/`. Le §12 prime (décisions Q34 à Q42 du 18/11). Aucun code écrit.

### 16.1 `XpClock` remplacé : chaque lecteur d'heure de l'XP

Principe (R7) : l'XP ne lit plus aucune horloge. Le jour vient de `XpInputs.today` (jour de confiance, déjà vrai depuis la 3a). L'instant d'une entrée vient soit des stats (défis : `pushups:<atMs>`, instant de confiance strictement croissant, §15.9), soit de l'heure de confiance passée par l'appelant. **Plus aucun refus global** (P6). `xp/XpClock.kt` est supprimé.

| Lecteur (fichier:ligne) | Aujourd'hui | Devient |
|---|---|---|
| `xp/XpRepository.kt:104` `clock` | `System.currentTimeMillis()`, remplaçable par les tests | **supprimé** (et `resetForTest` `:254`) |
| `:105` `highWater`, `:78` `HIGH_WATER`, `:187`, `:218`, `:252` | repère du plus récent instant vu | **supprimés** ; la clé `xp_high_water_ms` est effacée au premier chargement (comme Q27) |
| `:189` `now` du chargement ; `:192` réparation `repair:$now` | heure murale | instant de réparation = dernier `atMs` du journal + 1 (0 si vide) : clé unique et croissante, aucune horloge |
| `:196` `XpClock.check(now, hw)` avant le rattrapage | rattrapage refusé sous recul | **supprimé** : rattrapage toujours fait (veille + aujourd'hui, jours ≤ `today`) |
| `:197` `missingChallenges(…, now)` | filtre `isFuture` | paramètre `nowMs` supprimé ; seul reste le filtre de jour `fromDay..today` |
| `:273` `recordChallenge` : `XpClock.isFuture(atMs, clock())` | défi « futur » refusé | **supprimé** : `atMs` vient des stats (heure de confiance) ; le jour est `inputs.today` |
| `:292` `catchUpChallenges(…, clock())` | idem | paramètre supprimé |
| `:298` `evaluate(…, System.currentTimeMillis())` | instant des bonus | `XpInputs.nowMs` (heure de confiance du dernier avancement, `UsageTracker.trustedNowMs()`), puis `max(nowMs, dernier atMs + 1)` |
| `:311` `rebuildFromHistory(…, clock())` | idem | `XpInputs.nowMs` |
| `:345`, `:354` `debugAddXp` / `debugUnlockNextBadge` | `System.currentTimeMillis()` | paramètre `nowMs` = `ClockState.estimateNowMs()` (panneau développeur, `ui/screen/UsageDebugPanel.kt:147-161`), même règle `max(…, dernier + 1)` |
| `:366` `change()` : `XpClock.check` + écriture de `HIGH_WATER` | refus global | **supprimé** |
| `xp/XpRebuild.kt:44` | `XpClock.isFuture` | supprimé (filtre de jour seul) |
| `xp/XpState.kt:56`, `:75` | jour d'un niveau = `atMs` dans `ZoneId.systemDefault()` | jour d'un niveau = **`day` de l'entrée** qui le fait atteindre (paramètre `zone` supprimé) |
| `journey/ParcoursSemantics.kt:24` | `LocalDate.now().year` | `thisYear` obligatoire, donné par l'appelant depuis `ClockState.today` |

- `XpInputs` gagne `nowMs: Long` (défaut `Long.MIN_VALUE` pour les tests : l'instant devient alors « dernier + 1 »).
- Test de source (§15.6) : les exceptions `xp/` et `journey/` disparaissent ; `XpClock` ajouté aux motifs interdits.
- Effet sur l'XP : seuls des refus disparaissent ; montants, clés, dégressif et plafond inchangés.

### 16.2 Jour provisoire d'une installation neuve : entrées d'XP déplacées (`CORRECTION`) et jour de départ

**Constat** : sur une installation neuve, le journal d'XP naît au premier chargement, donc sur le jour provisoire. Jusqu'à la confirmation, **toutes** ses entrées appartiennent aux jours provisoires. Si on ne les déplace pas, le jour corrigé `to` repart avec un plafond de 250 neuf (deux plafonds pour un jour), `day_goal` peut être crédité deux fois, et le vrai jour provisoire, quand il arrive, trouve son plafond déjà entamé.

**Premier jour confirmé (`confirmed_from`)** : clé du DataStore `stats`, écrite par `StatsBook.endProvisional` dans le même `edit` que les lignes, **seulement s'il y a eu un jour provisoire**, une seule fois (jamais réécrite). Valeur = **jour de confiance du premier `Moment` non provisoire** (`m.day`), quelle que soit la façon dont le provisoire finit. Fait en 4a : chaque moment provisoire note son jour dans `provisional_days` même sans écriture (`StatsBook.markProvisional`), sinon un provisoire sans aucune donnée ne poserait jamais `confirmed_from`.

| Fin du provisoire | `DayChange` | Stats | `confirmed_from` | `correction_done` | XP |
|---|---|---|---|---|---|
| `CORRECTION` de `from` vers `to` (≠) | `CORRECTION` | lignes provisoires décalées de `to − from` | `to` | `"<from>><to>"` | décalage + marqueur |
| correction de 0 jour (même jour, `correctionMs` > 2 min) | aucun (`Moment.correctionMs` seul) | rien ne bouge | `from` (= `to`) | **absent** | **aucun décalage, aucun marqueur** ; fin du provisoire écrite (`journey`) |
| `REBOOT` en avant (Q22 révisée) | `REBOOT` | lignes laissées sur leur jour ; jours entre les deux = plage sautée | nouveau jour | **absent** | aucun décalage, aucun marqueur ; entrées laissées sur leur jour ; fin du provisoire écrite |

**Provisoire de plusieurs jours, puis `CORRECTION`** (installation hors ligne restée 3 jours) : jours provisoires P0, P1, P2 (minuits de l'ancre provisoire), confirmation pendant P2, jour réel R. Décalage δ = R − P2 : P0 → t0 = R − 2, P1 → t1 = R − 1, P2 → R. `confirmed_from = R`.
- t0 et t1 sont **`HORS_SERIE`** (règle 2 du §16.3 : `day < confirmed_from`). La règle 2 passe avant la règle 3 : leurs lignes ne décident jamais du verdict.
- Leurs lignes (jamais closes pendant le provisoire) sont closes au premier avancement confirmé par `freezeBefore(R)`, avec leurs limites provisoires décalées : elles gardent leurs données pour Progrès (temps, pompes), leur `frozen.validated` est écrit mais ignoré par le verdict.
- XP : aucun bonus de jour pour t0 et t1 (départ effectif = R) ; leurs pompes gardent leur XP, sur t0 et t1 (entrées décalées).
- R compte : c'est le premier jour de série et de bonus.

**Jour de départ (`xp_start_day`)** :
- Au premier chargement, s'il est posé pendant le jour provisoire, on le note : clé `xp_start_provisional = true` (même `edit` que `xp_start_day`).
- **Jour de départ effectif** = `confirmed_from` si `xp_start_provisional` est vrai, sinon `xp_start_day`. C'est un calcul pur, donc l'ordre des écritures ne compte pas : tué entre le décalage dans Room et l'écriture de `journey`, le départ effectif est déjà juste (`confirmed_from` est dans les stats, écrites en premier).
- À la fin du jour provisoire (les trois cas du tableau), une écriture `journey` le fige : `xp_start_day = confirmed_from` et `xp_start_provisional` retiré. La refaire donne le même résultat. Si elle manque au chargement (`xp_start_provisional` vrai et `confirmed_from` présent), `ensureLoaded` la refait (étape 0 ci-dessous).
- Conséquence voulue, identique à la série (§14) : les jours provisoires ne rapportent **aucun bonus de jour** (`day_valid`, `day_complete`, semaine). Leurs pompes gardent leur XP.
- Sans jour provisoire (heure réseau dès l'installation, le Pixel) : rien ne change, le départ est le jour de confiance de l'installation. Migration (Q26) : jamais provisoire, rien ne change. Journal d'XP né après la confirmation (`xp_start_provisional` faux) : jamais décalé, même si `correction_done` existe.

**Déplacement des entrées** (cas `CORRECTION` à δ ≠ 0 seulement) :
- **Source de vérité du décalage** : la clé `correction_done = "<from>><to>"` des stats, pas le `DayChange`. Si le processus est tué puis relancé le lendemain, la `CORRECTION` peut revenir avec un autre `to`. Les stats gardent leur première clé (`StatsBook.endProvisional`), et l'XP la suit.
- **Ce qui bouge** : le champ `day` de toutes les entrées du journal, de `to − from`, seulement si `xp_start_provisional` est vrai.
  - Clés, `atMs` et montants restent intacts : `pushups:<atMs>` correspond donc toujours au `challengeLog` des stats (non décalé, §15.4), sans double crédit au rattrapage.
  - Les clés ne sont **jamais** renommées. « Objectif déjà crédité ce jour ? » = `XpLedgerView.hasDayGoal(day)` : existe-t-il une entrée de source `DAY_GOAL` dont le champ **`day`** vaut `day`. La date contenue dans la clé n'est **jamais** lue. Utilisé par `XpEngine.dayGoal`, `XpEngine.catchUp` (`day_complete`) et `XpRebuild` (`missingChallenges`, `fromHistory`). `view.has(dayGoalKey(day))` disparaît.
  - **Clé des nouveaux `day_goal`** : `day_goal:<iso du jour>@<atMs>`, avec `atMs = max(heure de confiance, plus grand atMs du journal + 1)` (règle du §16.1, aussi dans `XpRebuild`). Aucune collision possible avec une clé déjà dans Room, décalée ou non : son `atMs` est strictement plus grand que celui de toute entrée existante, et les anciennes clés `day_goal:<iso>` n'ont pas de `@`. La double attribution est empêchée par `hasDayGoal`, pas par la clé. Aucun code ne relit la date d'une clé `day_goal` (vérifié par `grep` au début de la 4a).
- **Stockage** : nouvelle méthode `XpLedgerStore.shiftDays(delta, marker)`. Dans Room, c'est une `@Transaction` : `UPDATE xp_entries SET day = day + :delta WHERE source != 'correction'`, plus l'insertion du marqueur `correction:<from>><to>` (montant 0). Le schéma ne change pas (version 1). `InMemoryXpLedger` fait la même chose.
- **Idempotence** : si le journal contient déjà **un** marqueur `correction:`, on ne décale plus jamais (une seule correction par installation).
- **En mémoire** (fait en 4a) : à chaque avancement non provisoire où `confirmed_from` existe, `UsageTracker.advanceClock` (sous `UsageTracker.lock`), juste APRÈS `StatsRepository.onMoment` (L2 relâché), appelle `XpRepository.onProvisionalEnd(ProvisionalEnd(confirmed_from, correction_done))`. Elle prend le verrou de l'XP (`synchronized`, sans suspension) et, seulement si le départ est encore provisoire : `view` et `unwritten` décalés, fin notée « à écrire » (`pendingEnd`), avant toute nouvelle décision ; la sauvegarde suivante est forcée. XP pas encore chargée : rien (le chargement s'en charge à l'étape 0, et l'avancement suivant la rattrape sinon).
- **Ordre d'écriture** sur le disque :
  1. stats (lignes décalées, `confirmed_from`, `correction_done`), déjà le cas ;
  2. XP : décalage + marqueur (Room), puis `journey` (`xp_start_day`) ;
  3. minuteur + ancre.
  - `UsageTracker.launchSave` passe de deux à trois étapes : stats → `XpRepository.writeCorrection()` (attendu) → minuteur + ancre.
  - Tant que la correction n'est pas écrite, `commit` n'écrit aucune autre entrée et ne publie rien. Les entrées décidées après la correction ne peuvent donc pas atteindre Room avant le décalage, et ne seront jamais décalées. Une écriture déjà en cours au moment de l'avancement (lot pris avant le décalage en mémoire) passe avant `writeCorrection` (même verrou d'écriture, ci-dessous), et ses lignes sont donc décalées avec les autres.

**Verrous : aucune attente circulaire possible** (correction 2 du 18/11).

| Verrou | Type | Pris par | Pendant qu'il est tenu, on prend… |
|---|---|---|---|
| L1 `UsageTracker.lock` | `synchronized`, jamais tenu à travers une suspension | `mutate`, `ensureLoaded` (bloc final) | L2, L3 ; **lance** les sauvegardes (`launchSave`) et les écritures d'XP (`io`) sans les attendre |
| L2 `StatsRepository.lock` | `synchronized` | `onMoment`, écritures, `flush` (copie), `meta()` | rien |
| L3 `XpRepository.lock` | `synchronized` | `change`, `onProvisionalEnd`, `commit` (copies) | rien |
| S `UsageTracker.saveLock` | `Mutex` | tâche de sauvegarde | W (attend `writeCorrection`) |
| W `XpRepository.writeLock` | `Mutex` | tâches `io` de l'XP (`commit`, `writeCorrection`) | L3 (brièvement) ; **jamais** S, L1, L2, ni `loadLock` |
| `XpRepository.loadLock` | `Mutex` | `load` | L3 ; écrit Room et `journey` directement, sans W ni S |
| Chargements (qui attend qui) | `Mutex` de chargement de chaque dépôt | `UsageTracker.ensureLoaded` attend `StatsRepository.ensureLoaded` (son `loadLock`), puis, **hors de L1**, `XpRepository.ensureLoaded` (`loadLock` de l'XP) | `StatsRepository.ensureLoaded` n'attend que son DataStore ; `XpRepository.ensureLoaded` n'attend que Room, `journey` et la lecture de `StatsRepository.meta` (`synchronized` L2, sans attendre de chargement). Les autres attendent `UsageTracker.awaitLoaded` (`evaluateXp`, défis, jokers), jamais l'inverse |

- Chargements : l'ordre est Usage → Stats → XP, à sens unique. Ni `StatsRepository` ni `XpRepository` n'appellent `UsageTracker.ensureLoaded` ou `awaitLoaded`, et le chargement des stats n'attend pas l'XP. Deux chargements ne peuvent donc pas s'attendre l'un l'autre.
- Ordre unique : L1 → L2 → L3, et S → W → L3. Aucun code ne prend un verrou plus haut dans la liste en tenant un verrou plus bas, et les `synchronized` ne sont jamais tenus pendant une attente de `Mutex`. Il n'y a donc pas de cycle : aucune des deux opérations ne peut attendre l'autre en boucle.
- `writeCorrection` ne fait **pas** `flush()` (qui attend toutes les écritures, y compris les suivantes) et ne prend pas `loadLock` : XP non chargée → retour immédiat (`load` s'en charge).
- `commit` n'attend jamais la correction : il rend la main (entrées gardées dans `unwritten`). Après une correction écrite, `writeCorrection` lance un `commit` pour elles.

**Échec de `writeCorrection` (Room en erreur)** :
- Une seule tentative par appel (`tryWrite`, comme la phase 1) : la sauvegarde n'attend donc jamais plus d'une transaction Room, puis écrit minuteur + ancre.
- Rien n'est perdu : la correction reste « à écrire » en mémoire, et les entrées dans `unwritten`. Si l'ancre confirmée est écrite alors que Room ne l'est pas, la `CORRECTION` ne reviendra pas, mais `ensureLoaded` la refait au chargement suivant (`correction_done` sans marqueur, étape 0).
- Reprise : à chaque `commit` (toute décision), à chaque sauvegarde, et par une relance en arrière-plan à 1 s, 2 s, 4 s… plafonnée à **30 s**. L'attente de la relance n'est pas suivie par `flush()` (seule la tentative l'est) : `flush()` rend toujours la main.
- **Attente maximale de la publication** : pendant que Room échoue, rien n'est publié (règle P9 de la phase 1, inchangée) ; une fois Room revenu, la publication arrive au plus 30 s plus tard (prochaine relance), ou dès la décision suivante.

**Reprise après un arrêt du processus** :
- tué avant (2) : l'ancre relue est encore provisoire, la `CORRECTION` revient ; stats sans effet (clé), XP décalée à ce moment-là ;
- tué entre le décalage Room et `journey` : marqueur présent (pas de second décalage) ; départ effectif juste (calcul pur) ; `journey` refait à l'étape 0 ;
- tué entre (2) et (3) : marqueur présent, XP sans effet.

**`XpRepository.ensureLoaded` : étape 0, au tout début de `load`** (correction 3 du 18/11), juste après la lecture du journal, **avant** le rattrapage (`missingChallenges`, puis `catchUpChallenges` de `UsageTracker`), avant `evaluate` et avant le plancher Q9 :
- si `xp_start_provisional`, `correction_done` présent dans les stats et aucun marqueur `correction:` au journal → `shiftDays` + marqueur (une transaction), puis `entries` décalées en mémoire ;
- si `xp_start_provisional` et `confirmed_from` présent → `journey` figé (`xp_start_day = confirmed_from`) ;
- une écriture en échec : décalage tenu en mémoire, correction notée « à écrire » (même reprise que ci-dessus), rattrapage calculé sur le journal décalé.
- `load` lit `correction_done` et `confirmed_from` au moment où il démarre (`StatsRepository.meta()`, sous `loadLock`), pas dans des stats passées avant. Une fin vue pendant le chargement est appliquée par `onProvisionalEnd` à l'avancement suivant (appelée à chaque avancement tant que le départ est provisoire).
- Fait en 4a : `UsageTracker.ensureLoaded` attend la première sauvegarde (stats sur le disque) AVANT de charger l'XP, pour que l'étape 0 n'écrive jamais dans Room avant les stats.
- Pendant une fin non écrite, les défis rattrapés au chargement sont gardés « à écrire » (jamais écrits avant le décalage) ; le plancher est tenu en mémoire.
- Raison de l'ordre : un défi rattrapé sur `to` doit voir les pompes décalées sur `to` (dégressif et plafond justes). Le plancher se calcule après, sur le total définitif.

- **Publication** : après l'écriture (P9). Le total ne change pas ; `tierDays` et `levelDays` suivent les jours décalés.

### 16.3 État « sauté », série et semaine

**Un seul verdict par jour**, fonction pure `home/DayVerdict.kt` : `VALIDE`, `RATE` (avec ses causes), `SAUTE`, `HORS_SERIE` (avant le départ), `AUJOURDHUI` (en cours ou déjà raté). Elle remplace `HomeLogic.underLimits` (`home/HomeLogic.kt:133`) et les règles recopiées dans `progress/WeekObjective.kt:173-197` et `progress/ProgressSources.kt:121-125`.

**Ce que le verdict lit** : `DayCalendar` (nouveau, pur), qui comprend :
- les plages `crossed` des stats (écrites depuis la 3b) ;
- `confirmed_from`, premier jour confirmé (définition et cas : §16.2) ;
- `gaps_known_from`, premier jour où « pas de ligne » veut dire « pas surveillé » (Q42) : nouvelle clé du DataStore `stats`, = **lendemain** du jour du premier avancement non provisoire du code de la phase 4. Posée **une seule fois** (si absente) dans le même `edit` que les lignes ; jamais reposée ni avancée aux lancements suivants. Raison du lendemain : le jour de la mise à jour a pu commencer sans `touch` ni mesure des coupures ;
- la durée sans surveillance de chaque ligne (Q41, plus bas).

`StatsRepository` publie `StatsData` avec son calendrier attaché (champ non encodé, rempli à chaque publication depuis `StatsMeta`). Aucune signature des écrans ne change : `HomeViewModel`, `ProgressMetrics`, `StreakSource`, `WeekObjectives.build` et `XpContext` reçoivent déjà `StatsData`.

**Règle, dans l'ordre** :
1. `day > today` : à venir. `day == today` : **jamais de verdict figé**, règle du jour en cours (P3 A : un `frozen` sur aujourd'hui est ignoré).
2. `day < départ de série` → `HORS_SERIE`. Départ = max(premier jour de stats, `confirmed_from`). Les jours provisoires (y compris décalés, t0 et t1 du §16.2) ne sont ni ratés ni sautés (§14) ; cette règle passe avant la règle 3.
3. Ligne présente → si sa durée sans surveillance dépasse 15 min : `RATE` (`NotMonitored`, Q41) ; sinon verdict figé (`frozen.validated`), ou règle actuelle si pas encore clos. Une ligne l'emporte sur une plage (un jour « à venir » écrit avant d'être tué, §15.9, a été vécu).
4. Pas de ligne, jour dans une plage `crossed` sautée (`REBOOT` / `REANCHOR`, téléphone éteint ou heure corrigée) → `SAUTE`.
5. Pas de ligne, jour dans une plage non sautée (`MIDNIGHT` : téléphone allumé, rien mesuré) → `RATE`, cause nouvelle `DayFailure.NotMonitored` (Q4 : service coupé = raté).
6. Pas de ligne, hors de toute plage :
   - `day ≥ gaps_known_from` → `RATE` (`NotMonitored`) (Q34) ;
   - avant (historique d'avant la phase 4, sans plage notée) → `SAUTE` (Q35).

**Pour que « pas de ligne » veuille vraiment dire « pas surveillé »** (Q34), `StatsRepository.touch(day)` crée une ligne vide au premier avancement de chaque jour où le service est connecté (et hors jour provisoire). Sinon, un jour entier écran éteint, service actif, serait raté.

**Coupure partielle du service (Q41)** :
- **Stockage** : champ `unmonitoredMs` ajouté **en fin de ligne** des stats (14ᵉ champ, après `frozen`, séparé par `;`). `encode` le met seulement s'il est non nul (`dropLastWhile` garde `frozen` vide comme place). `decode` accepte 5 à 14 champs (aujourd'hui `5..13`, `stats/StatsData.kt:260`) et ne lit le champ que si `p.size >= 14`. Le bloc `frozen` (`split('|', limit = 5)`, `:225`) n'est pas touché : la note du §6 sur `split('|', limit = 6)` concernait un champ « sauté » finalement remplacé par `crossed`. Limite : une version antérieure ignore une ligne à 14 champs (retour en arrière seulement ; la release 1.0.0 est une autre appli).
- **Repère persisté** : `watch = "<numéro de démarrage>:<elapsedMs>:<connecté 0/1>"`, écrit avec l'ancre (même `edit` que le minuteur), à chaque sauvegarde. En mémoire : `lastWatch` (même contenu), mis à jour à chaque avancement.
- **Déconnexion du service** (`onUnbind`, `onDestroy` du service d'accessibilité → `UsageTracker.setServiceConnected(false)` ; corrigé le 19/11 : `onInterrupt` n'est PAS une coupure, Android l'appelle pour interrompre le retour du service (une lecture vocale par exemple) alors que le service reste lié et qu'aucun `onServiceConnected` ne suit, donc le compter laisserait le service « coupé » pour toujours) : déclenche un avancement qui note « coupé » dans le repère `watch` (`<boot>:<elapsed>:0`) et le **sauvegarde** aussitôt (`mutate(save = true)`, déjà le cas pour `!connected`). Sans cela, processus resté en vie, la coupure ne serait jamais comptée. Reconnexion (`onServiceConnected`) : avancement qui compte l'intervalle coupé, puis repère `…:1` sauvegardé.
- **Mesure, à chaque avancement** (dans `mutate`, juste après `advanceClock` et **avant** `freezePastDays`), sur `elapsedRealtime` du même démarrage :
  - intervalle `[lastWatch.elapsed, maintenant]` : compté sans surveillance si le service n'était **pas** connecté au précédent avancement. Service connecté et écran éteint toute la nuit : rien de compté (on ne déduit jamais une coupure d'un simple silence entre deux avancements) ;
  - après un redémarrage du **processus** (même démarrage du téléphone, repère relu) : de `lastWatch.elapsed` à l'instant de mort, selon l'état du repère ; puis de l'instant de mort jusqu'au premier avancement où le service est connecté : toujours sans surveillance. Instant de mort = `ApplicationExitInfo` (minSdk 31, lu par `AndroidClockSource`, seul lecteur Android) converti en `elapsedRealtime` ; à défaut, `lastWatch.elapsed` (prudent : tout l'intervalle compte) ;
  - redémarrage du **téléphone** (`REBOOT`, numéro différent ou `elapsedRealtime` plus bas) : rien de compté entre l'ancien repère et le premier avancement du nouveau démarrage (sauté, pas raté) ;
  - **début et fin de jour** : l'intervalle est coupé aux minuits de confiance (heure de confiance du moment moins le temps écoulé, dans `Moment.zone`), chaque part ajoutée à la ligne de son jour (ligne créée au besoin). Avancement avec un saut (`REANCHOR`, `CORRECTION`, `REBOOT`) : pas de découpe, tout va au jour `from` (les jours enjambés restent sautés) ;
  - le jour en cours reçoit sa part à chaque avancement ; à la clôture (premier avancement du jour suivant), la coupure en cours a déjà été coupée à minuit et écrite **avant** `freezeBefore`. `frozen.validated` est donc écrit en connaissant la coupure, et on n'écrit jamais dans un jour clos (R5, Q10).
- **Seuil** : `DayVerdict.MAX_UNMONITORED_MS = 15 min`. Au-delà : `RATE` (`NotMonitored`), même ligne présente, même pour aujourd'hui (« déjà raté »). La clôture met `validated = false`.
- **Reconnexion après une installation** : Android coupe puis relie le service (quelques secondes, cause `REASON_PACKAGE_UPDATED` de l'`ApplicationExitInfo`). Mesurée de l'instant de mort à la reconnexion, elle reste à quelques secondes, très loin de 15 min.
- **Ce que montre l'Accueil quand la coupure du jour dépasse 15 min** : aujourd'hui devient « déjà raté », comme avec une appli bloquée. Série = 0 : tuile flamme « 0 j », phrase existante « Reste sous tes limites pour lancer ta série. » (`HomeLogic.streakLine(0)`). L'Accueil n'affiche aucune cause d'échec : **aucun nouveau texte sur l'Accueil**, aucune nouvelle capture de l'Accueil. Le seul texte nouveau est celui de l'objectif de la semaine (jour en cours `FAILED`, « PushBlock désactivé »), déjà couvert par les captures Q38 aux quatre échelles à l'ARRÊT de la 4b.

**Série** (`HomeLogic.streak`, `bestStreak`, `StreakSource.streakAt`) : on remonte depuis aujourd'hui. `VALIDE` compte, `SAUTE` est passé sans compter et sans casser (Q1), `RATE` ou `HORS_SERIE` arrête.

**Semaine** (`WeekObjectives.build`) :
- `SAUTE` et `HORS_SERIE` → `NO_DATA` ;
- `RATE` `NotMonitored` (sans ligne, ou coupure > 15 min) → `FAILED` avec la cause `NotMonitored`. Texte (Q38) : « PushBlock désactivé » (liste), « PushBlock était désactivé » (phrase).
- `XpEngine.catchUp` (semaines, `isWeekWithoutJoker`) lit le même verdict.

**Progrès** : un jour `SAUTE` s'affiche « Pas de données » (`StreakSource.value` / `hasData`), un jour `NotMonitored` « Pas validé ».

**Badges de série (Q7 et P15)** : `XpEngine.streakOf` ne compte plus aujourd'hui.
- Série des badges : jours **clos** consécutifs `VALIDE` dont la ligne figée a une appli éligible (`frozen.hasEligibleApp`). `SAUTE` est passé, tout autre jour arrête (Q36).
- La flamme de l'Accueil et `XpState.streak` gardent `HomeLogic.streak` (aujourd'hui compris).

**P16 (appli éligible ajoutée à 23 h 58)** :
- Applis éligibles d'un jour clos (`usage/UsageTracker.kt:278`) = éligibles parmi les applis des **limites de début de journée** de ce jour (`DayLimitsRepository.startFor(d)`, ou `provisionalLimitsFor(d)`) ; s'il n'y en a pas (historique), on garde la règle actuelle.
- `eligibleNow` suit la même règle pour aujourd'hui.

### 16.4 P14 : minuit pendant un défi de blocage

- `block/BlockActivity.kt:92` passe le **jour de début du défi** (`ClockState.today` au lancement) à `UsageTracker.completeChallenge(pkg, grace, reps, startDay)`.
- Si `startDay < today` (jour de confiance changé pendant le défi), que `pkg` soit encore bloquée ou non : ce n'est **pas** un défi de blocage.
  - Les pompes et leur XP sont comptées comme un défi libre **sans gain de temps** (`addFreeChallenge(m, reps, 0)`, XP `free = true`) (Q37).
  - Le jour qui commence n'est donc pas raté, et la difficulté ne monte pas de +5.
- Sinon : inchangé.
- Aucun écran ne change (limite : l'écran de fin dit toujours « débloquée »).

### 16.5 L'XP ne baisse jamais : chaque changement

| Changement | Pourquoi l'XP ne peut pas baisser | Preuve |
|---|---|---|
| `XpClock` supprimé (§16.1) | on enlève seulement des refus ; journal en ajout seul, montants ≥ 0, total = somme | `XpStorageTest` inversé, P6 A et B, `XpSousReculTest` |
| Instant de réparation = dernier + 1 | même plancher (Q9), clé toujours neuve | tests Q9 / P9 existants inchangés (`ReproXpPublieeTest`, plancher) |
| Jour des niveaux = jour de l'entrée | affichage seulement ; niveau = f(total) | `XpStateTest` : même total, même niveau, jours attendus |
| Entrées décalées (§16.2) | `UPDATE` du seul champ `day`, aucune ligne supprimée, montants intacts ; publication après l'écriture | `CorrectionXpTest` : total et `xp_published_max` identiques avant / après, à chaque point d'arrêt |
| `writeCorrection` en échec | rien n'est publié tant que Room échoue ; entrées gardées dans `unwritten`, reprises ensuite | `CorrectionEchecRoomTest` |
| Nouvelle clé `day_goal:<iso>@<atMs>` | clé toujours neuve : le bonus n'est jamais écarté par collision ; `hasDayGoal` empêche le double | `CorrectionXpTest` (day_goal J / J+1) |
| Coupure > 15 min (Q41) | ne change que le verdict des jours non encore clos ; un `day_valid` déjà crédité reste | `CoupurePartielleTest` |
| Jour de départ effectif | ne change que les **bonus futurs** ; rien n'est retiré | `CorrectionXpTest` : total inchangé après la fin du provisoire |
| Sauté / raté, série des badges, P15, P16 | ne changent que les crédits **futurs** ; un badge déjà crédité reste (clé au journal) | `SerieBadgeAcquisTest` : série recalculée plus basse, badge et total gardés |
| P14 | ajoute un crédit (pompes après minuit) | `P14MinuitPendantDefiTest` |
| `XpState.streak` plus bas après la mise à jour (trous d'historique sautés, Q35) | série ≠ XP ; le record sauvegardé ne fait que monter | `SerieBadgeAcquisTest` |

Garde générale gardée : le plancher Q9 (`xp_published_max`) reste actif. Toute baisse résiduelle est réparée au chargement.

### 16.6 Tests

**Réactivés** (scénario et assertion inchangés, seule l'entrée change si l'API disparaît) :
- P3 A, P3 B (`ReproSerieTest`) : verts par les règles 1 et 6 du §16.3.
- P10 pur (`ReproSerieTest`) : trou d'historique → sauté, série 2 ≤ 2.
- P6 A (`ReproStockageTest`) : `XpRepository.clock` n'existe plus. L'avance de 3 jours passe par `FakeClockSource` + `UsageTracker` (téléphone à J+3 le temps d'un avancement, R2), même assertion : « 30 vraies pompes rapportent leur XP ».

**Ajoutés** (Robolectric, processus tué / relancé avec `Processus`, jours fixes) :
- **P3 de bout en bout** :
  - avancer d'un jour, `refresh`, revenir : J n'est ni clos ni `day_valid`, et un défi de blocage sur J casse la série ;
  - répété 30 fois : 0 XP de jour, 0 badge ;
  - J+30 d'un coup, puis 24 h stables (R4, `REANCHOR`) : 30 jours sautés, série et badges inchangés.
- **P10, deux tests (Q4)** :
  - service coupé (même démarrage, processus mort, plage `MIDNIGHT`) : J−2 validé, J−1 sans ligne, J sous les limites → **série 1** ;
  - téléphone éteint (`BOOT_COUNT` changé, heure réseau, plage `REBOOT`) → **série 2**.
- P10 (Q34) : service connecté, aucun usage de la journée → ligne vide notée, jour validé.
- **P14** : bloqué à 23 h 58, dernière pompe à 00 h 01 → pompes et XP sur J+1, `challenges` de J+1 = 0, J+1 non raté, défi libre sans gain compté. Même résultat si `pkg` est encore bloquée après minuit (condition `startDay < today` seule). Témoin : même défi sans minuit = défi de blocage.
- **P15** : 29 jours clos validés sans appli éligible, Instagram ajouté le 30ᵉ → aucun badge de série. Témoin : 30 jours éligibles → badge.
- **P16** : appli éligible ajoutée à 23 h 58 → le jour clos n'est pas éligible, pas de `day_valid`.
- **P16 pendant un jour provisoire, puis confirmation** : appli éligible ajoutée à 23 h 58 du jour provisoire P, confirmation (`CORRECTION` P → R) à 23 h 59 : les limites de début de journée viennent de `provisional_limits` décalées sur R ; à minuit, R est clos non éligible, pas de `day_valid`. Témoin : appli déjà là en début de journée → `day_valid` sur R.
- **Q41, `CoupurePartielleTest`** (Robolectric, `FakeClockSource` avec `ApplicationExitInfo` simulé, jours fixes) :
  - service actif à 00 h 00 min 01 s, puis coupé (`setServiceConnected(false)`) toute la journée, rouvert le lendemain → ligne présente, coupure ≈ 24 h, jour **raté** (`NotMonitored`), pas de `day_valid` ;
  - reconnexion de **10 s** (processus tué par une installation, cause `PACKAGE_UPDATED`, relancé 10 s après) → coupure 10 s, jour **validé** ; témoin sans `ApplicationExitInfo` : coupure comptée depuis le dernier repère (prudent) ;
  - **processus vivant**, service coupé (`onUnbind`) **16 min** puis relié → repère « coupé » sauvegardé à la déconnexion, jour **raté** ; même scénario sur **10 s** → **validé** ; témoin 14 min → validé ;
  - coupure de 23 h 50 à 00 h 20 : 10 min sur J, 20 min sur J+1 → J validé, J+1 raté ;
  - service connecté, écran éteint 8 h sans aucun avancement → 0 compté, validé ;
  - téléphone redémarré (`BOOT_COUNT` changé) pendant la coupure → rien compté sur l'ancien démarrage ;
  - `StatsDataTest` : relit une ligne à 13 champs (sans coupure) et une à 14, `frozen` vide ou non, applis éligibles intactes.
- **Q42** : `gaps_known_from` = lendemain du premier avancement ; relancé le lendemain puis 10 jours plus tard → valeur inchangée (jamais reposée).
- **P19** : après le minuit de confiance, téléphone reculé à la veille 23 h (puis fuseau vers l'ouest) → défis sur aujourd'hui ; `day_goal` et `day_complete` de la veille jamais crédités.
- **Décision 2** : temps d'écran total au-delà de sa limite, applis surveillées sous leurs limites → jour validé (série, `day_valid`, semaine `VALID`).
- **§14, « horloge reculée sous la veille »** (`ReculSousLaVeilleXpTest`) :
  - veille sans pompes, aujourd'hui (d) à 100 pompes ; téléphone réglé sur la veille 22 h, défi de 20 pompes ;
  - attendu : entrée sur d, **au dégressif de d** (pas à plein tarif sur la veille), créditée tout de suite (plus de refus) ;
  - tué, relancé : rattrapage sans double crédit, même montant, jamais une entrée sur la veille.
- **`CorrectionXpTest`** (§16.2) :
  - décalage en avant et en arrière ;
  - plafond du jour `to` qui voit les entrées décalées ;
  - `day_goal` jamais deux fois ;
  - rejoué (marqueur) ; tué avant / entre / après les trois écritures ;
  - `CORRECTION` revenue avec un autre `to` → décalage des stats suivi ;
  - total et plancher identiques ; jour de départ effectif ;
  - **provisoire de 3 jours** (P0, P1, P2) puis `CORRECTION` vers R : `confirmed_from = R`, t0 et t1 `HORS_SERIE`, leurs lignes closes mais ignorées par le verdict, aucun bonus de jour sur t0 / t1, pompes et XP sur t0 / t1, série 1 à la fin de R ;
  - **correction de 0 jour** (`correctionMs` = 10 min, même jour) : aucun décalage, aucun marqueur, `confirmed_from` posé, `journey` figé ;
  - **`REBOOT` en avant** sur un jour provisoire : `confirmed_from` posé, pas de `correction_done`, entrées restées sur leur jour, bonus des jours provisoires refusés ;
  - **tué entre le décalage Room et `journey`** : départ effectif juste avant toute relance (calcul pur), `journey` refait au chargement, aucun second décalage ;
  - **`day_goal` sans collision** : `day_goal` gagné sur le jour provisoire J+1, `CORRECTION` qui le ramène sur J, puis le vrai J+1 arrive avec l'objectif atteint → bonus crédité **une fois** sur J+1 (clé `@<atMs>` neuve), J garde un seul `day_goal`, aucun conflit de clé ;
  - **dégressif après une `CORRECTION`** : 60 pompes pendant le jour provisoire (au-delà du palier de 50), `CORRECTION`, puis défi de 20 pompes sur R → montant au palier de 60 + 20 (pas à plein tarif).
- **`CorrectionRepriseChargementTest`** (correction 3) : tué après l'écriture des stats (`correction_done`) et avant Room, un défi des stats absent du journal ; relancé → décalage fait d'abord, défi rattrapé sur R au dégressif qui voit les pompes décalées, aucun double crédit, plancher calculé après ; même montant que sans arrêt.
- **`VerrousCorrectionTest`** (correction 2) : journal factice dont `shiftDays` attend une porte ; en parallèle (fils réels) : 200 `mutate`, `evaluate`, `recordChallenge`, `flush`, `launchSave` ; porte ouverte → tout finit sous `withTimeout(10 s)`, ordre des écritures stats → décalage → ancre, aucune entrée écrite avant le marqueur.
- **`CorrectionEchecRoomTest`** (correction 2) : `shiftDays` échoue deux fois puis réussit. Ancre écrite dès la première tentative (sauvegarde non bloquée) ; rien publié pendant l'échec ; publication après la 3ᵉ tentative (relance à délai injecté) ; total, plancher et entrées décidées pendant l'échec intacts, ces entrées jamais décalées ; `flush()` rend la main pendant l'échec. Variante : processus tué pendant l'échec, relancé → décalage fait à l'étape 0.
- **`DayVerdictTest`** (pur) : les 6 règles ; ligne contre plage ; série à travers des jours sautés ; `bestStreak` ; semaine `NO_DATA` / `FAILED` `NotMonitored` ; `HORS_SERIE` avant `confirmed_from`.
- **`SerieBadgeAcquisTest`** : série des badges sur les jours clos seulement ; badge acquis gardé quand la série recalculée baisse.
- `XpStateTest` : jour des niveaux = jour de l'entrée.
- `SourceHorlogeTest` : exceptions `xp/` et `journey/` retirées, motif `XpClock` ajouté.

**Inversés** (attendu avant → après) :
- `XpFigeeSousReculTest` (`horloge/Phase3bChargementTest.kt:231`), renommé `XpSousReculTest` :
  - avant : défi daté en heure de confiance sous un recul de 3 h, `assertFalse` (XP refusée par `XpClock`) ;
  - après : `assertTrue`, entrée `pushups:<second>` créditée sur d, total en hausse. Le reste du test est inchangé.
- `XpRepositoryMigrationTest` (`xp/XpStorageTest.kt:178-205`, bloc « garde d'horloge »). Avant :
  - recul d'1 h : défi, évaluation et `debugAddXp` refusés ;
  - recul de 5 min toléré ;
  - défi daté +1 h refusé ;
  - repère relu après redémarrage, recul toujours refusé.
  - Après : il n'y a plus d'horloge. Les mêmes appels créditent tous, sur `inputs.today` : défi d'instant ancien, défi d'instant « futur », évaluation, `debugAddXp`. Après redémarrage, crédit normal et clé `xp_high_water_ms` absente. Le reste du test (migration, badges en attente) est inchangé.

**Supprimés** :
- `XpClockTest` (`xp/XpAntiCheatTest.kt:88-122`), avec `XpClock`.
- `rebuildIgnoresFutureChallengesAndFutureDays` (`:124`) garde la seule partie « jour futur ignoré », renommé `rebuildIgnoresFutureDays`.

**Tests existants qui changent de sens** (à confirmer par `grep` au début de la 4b, puis listés au rapport) : ceux qui supposent « jour sans ligne = validé » (`HomeLogicTest`, `StreakDayTest`, `ProgressSources*`, `WeekObjectiveTest`), et ceux qui comptent aujourd'hui dans les badges de série (`XpEngineTest`, Q7).

**Chiffres affichés qui changent, et captures** (correction 8 : le §16.8 ne contredit plus ce paragraphe) :
- **Lignes vides de `touch`** : un jour surveillé sans usage a désormais une ligne. Dans Progrès, il devient un jour « avec données » à 0 au lieu de « Pas de données pour ce jour. » Changent donc, pour chaque métrique, dans les vues S et M : la moyenne « Moy. par jour » (`ProgressModel.aggregate` : somme / nombre de jours avec données), le grand chiffre de la période et les sceaux d'agrégat (`reachedAvg`) ; dans la vue J : la phrase du jour (« 0 min » au lieu de « Pas de données »). Ce sont des changements **sur l'appareil**, avec de vraies données.
- **Captures touchées : aucune.** Les lignes vides ne naissent que dans `UsageTracker` en direct ; aucun test de capture n'y passe. Leurs données : `ProgressDebug.fake` (une ligne pour chacun des 421 jours, sans trou : `Phase4bCaptureTest`, `Phase4bPixelIdentityTest`), une ligne explicite (variante `DAYP`), `StatsData()` vide (`StreakNoteTest`), ou des nombres passés directement aux tuiles (`Phase3CaptureTest`, `Phase3PixelIdentityTest`, `Phase4aCaptureTest`). Aucune n'a de trou d'historique (règle 6) ni de coupure : verdicts, série et moyennes identiques.
- Toutes les captures existantes restent donc identiques au pixel (comparaison par `compare_captures.py` à l'ARRÊT de la 4b). Si l'une change, ARRÊT avec la capture et la raison.
- **Nouvelle capture (Q38)** : objectif de la semaine avec un jour « PushBlock désactivé », aux quatre échelles (×1,0 / 1,3 / 1,5 / 2,0), sorties dans `app/build/…`, copiées dans `docs/ref/horloge/phase4b/` à l'ARRÊT ; vérification que rien n'est coupé ni chevauchant (test de débordement de texte, comme les autres états de la carte).

### 16.7 Découpage : 4a puis 4b, un ARRÊT chacune (≈ 25 fichiers en tout)

- **4a — XP sur l'horloge de confiance** (≈ 11 fichiers principaux : `XpClock` supprimé, `XpRepository` (`onProvisionalEnd`, `writeCorrection`, étape 0, relance), `XpRebuild`, `XpEngine` (`hasDayGoal`, clé `day_goal:<iso>@<atMs>`), `XpState`, `XpLedgerStore` / `XpDao`, `ParcoursSemantics`, `UsageTracker` (`launchSave` en trois étapes), `UsageDebugPanel`, `StatsBook` / `StatsRepository` (`confirmed_from`)).
  - §16.1, §16.2 (dont verrous et échec de Room).
  - P6 A et B, P19, `XpSousReculTest`, `XpStorageTest` inversé, test du §14, `CorrectionXpTest` (3 jours provisoires, 0 jour, `REBOOT`, tué avant `journey`, `day_goal` J / J+1, dégressif), `CorrectionRepriseChargementTest`, `VerrousCorrectionTest`, `CorrectionEchecRoomTest`, test de source.
  - ARRÊT : tableau scénario / attendu / obtenu, lot `horloge/` + `xp/`, compilation des tests.
- **4b — Série, semaine et coupures** (≈ 15 fichiers : `DayVerdict` et `DayCalendar` nouveaux, `HomeLogic`, `WeekObjective` (+ texte Q38), `ProgressSources`, `XpEngine` (série des badges, semaine), `StatsData` (champ `unmonitoredMs`) / `StatsBook` / `StatsRepository` (`gaps_known_from`, `touch`, coupures), `UsageStore` (repère `watch`), `ClockSource` / `AndroidClockSource` (`ApplicationExitInfo`), `UsageTracker` (P16, P14, `touch`, mesure des coupures), `BlockActivity`, `DESIGN.md`).
  - §16.3 (dont Q41, Q42), §16.4.
  - P3, P10, P14, P15, P16 (dont pendant un jour provisoire), décision 2, `CoupurePartielleTest`, Q42, tests qui changent de sens.
  - `DESIGN.md` : « un seul jour, celui de l'horloge de confiance », « jour sauté », « PushBlock désactivé ».
  - ARRÊT avec **suite complète** (`/suite-tests`), comparaison des captures au pixel, et captures Q38 aux quatre échelles.

### 16.8 Risques

- **Déplacement de l'XP** : c'est la seule écriture du chantier qui modifie des lignes existantes du journal. Trois stockages sont concernés (stats, Room, `journey`). Ils sont tenus par l'ordre stats → XP → ancre et par une source unique du décalage (`correction_done`). Le cas réel est rare : installation hors ligne avec une date fausse.
- **Trois écritures dans `launchSave`** au lieu de deux : la sauvegarde attend l'XP seulement quand une correction est en attente, et au plus une transaction Room.
- **Série affichée qui baisse à la mise à jour** : les trous de l'historique deviennent « sautés » (Q35). Un jour sauté ne casse pas la série : elle baisse seulement du nombre de trous qu'elle comptait. Le record et l'XP ne baissent pas.
- **Lignes vides de `touch`** : elles comptent dans les moyennes par jour de Progrès, comme un vrai jour à 0. Chiffres concernés et captures (aucune) : §16.6.
- **`gaps_known_from`** = lendemain de la mise à jour (Q42) : un service coupé avant, sans plage notée, est jugé sauté (règle 6), pas raté.
- **Coupures (Q41)** : le processus tué sans `ApplicationExitInfo` lisible compte toute la durée depuis le dernier repère (prudent : peut rater un jour à tort ; cas non vu à ce jour, à mesurer en phase 6). Un processus tué par Android pendant la nuit puis relancé tout de suite ne compte que les secondes de la relance (instant de mort connu).
- **Série des badges sans aujourd'hui** (Q7) : un badge de série tombe un jour plus tard qu'aujourd'hui (à la clôture). C'est voulu (P25).
- **Point 5 de Gemini** (soirée éteinte puis hors ligne = jour vécu) : toujours non traité (§13).

### 16.9 Questions (tranchées par Damien le 18/11, §12 : recommandations retenues, sauf Q38 ; Q41 et Q42 ajoutées)

- **Q34. Jour sans ligne, hors plage enjambée, après la mise à jour** : raté (`NotMonitored`) avec une ligne vide notée chaque jour où le service est connecté (**recommandé** : Q4 sans trou ; seul le service coupé casse), ou validé comme aujourd'hui (P10 reste ouvert : couper le service et ouvrir PushBlock chaque jour = joker de série gratuit) ?
- **Q35. Trous de l'historique d'avant la phase 4** (aucune plage notée) : sautés (**recommandé** : ni comptés ni cassants ; la série affichée peut baisser, jamais le record ni l'XP), ou validés comme aujourd'hui ?
- **Q36. Série des badges, jour clos validé sans appli éligible** : il arrête la série (**recommandé**, anti-triche P15), ou il est passé comme un jour sauté ?
- **Q37. P14, pompes après minuit sur une appli déjà débloquée** : défi libre sans gain de temps (**recommandé** : compté dans les pompes, l'XP et le badge « défis libres »), ou pompes seules, hors de tout compteur de défi ?
- **Q38. Texte de la cause « service coupé »** dans l'objectif de la semaine : « Surveillance coupée » (liste) et « la surveillance était coupée » (phrase) (**recommandé**) ? Pas de nouvelle capture prévue (même mise en page que « 1 joker »). **Tranchée autrement (§12)** : « PushBlock désactivé » / « PushBlock était désactivé », captures aux quatre échelles à l'ARRÊT de la 4b.
- **Q39. Entrées d'XP du jour provisoire** : champ `day` mis à jour en place, montants et clés intacts, seule exception documentée au « journal en ajout seul » (**recommandé**), ou entrées laissées sur leur jour, avec deux plafonds et un `day_goal` possible en double ?
- **Q40. Découpage 4a puis 4b** (**recommandé**), ou une seule phase ?

## 17. Phase 5 : plan détaillé (19/11, VALIDÉ par Damien le 19/11 : Q43 (a), Q44 à Q47 recommandés ; corrigé après relecture Gemini, §12)

Défi libre, option A (§7, Q8, P12 au §12) ; P8 (scénarios A à D) et P12 ; mesure du délai avant l'écran de fin (§14). Le dessin des écrans attend la maquette de Damien : ce plan ne dit que ce qui doit afficher la limite du jour (§17.6).

### 17.1 Code d'aujourd'hui (lu le 19/11)

- `UsageTimer.earnFreeCredit` consomme le plafond (`freeCreditMs`) ; `applyFreeCredit` RETIRE le gain de `used[pkg]` (jamais sous 0, 0 si bloquée) ; aucune garde. Le gain non retiré est perdu mais compté dans le plafond (P8 A et B).
- `UsageTracker.completeFreeChallenge` : une mutation (plafond + ligne de stats `freeMinutes` = gain ANNONCÉ + XP) ; `applyFreeCredit` : une seconde mutation, lancée par l'écran. Entre les deux, rien n'est sauvegardé sur l'attribution (P8 C). `ChallengeFlowScreen.credit()` ignore la valeur renvoyée, deux appuis = deux crédits (P8 D). `ON_STOP` sur le choix : l'appli la plus utilisée reçoit le temps (processus vivant seulement).
- Validation (`HomeLogic.failures`) : `perApp[pkg] ≥ limite` sur l'usage brut des stats, alors que le blocage utilise le cumul diminué (P12).

### 17.2 Mécanique

- **Supplément du jour** `bonus[pkg]` (ms). Limite du jour d'une appli = limite + `bonus[pkg]`. Blocage : `used ≥ limite + bonus`. Restant : `limite + bonus − used`. Validation : `perApp ≥ limite retenue (DayLimits) + bonus` (même comparateur, §12 P12). L'usage brut n'est JAMAIS modifié (`used` et `perApp`).
- **Remise à zéro** : `bonus` vidé dans `resetForNewDay` (minuit de confiance, `REBOOT` confirmé sur un nouveau jour, réancrage), comme le plafond. Gardé sur `CORRECTION` (ce n'est pas un minuit) et sur un redémarrage sous borne basse sans changement de jour.
- **Plafond** : 30 min = somme de ce qui est accordé (`bonus` du jour + crédit en attente). Avec A, tout le gain plafonné est accordé : plus d'écart entre « annoncé » et « accordé », sauf crédit en attente expiré (Q45).
- **Appli éligible (dans tout le §17)** = surveillée ET non bloquée (état durable `blocked` du minuteur, joker actif compris). Ce n'est PAS l'éligibilité d'XP de P15 / P16 (`AppEligibility`).
- **Crédit en attente (scénario C)** : à la fin du défi, le gain plafonné s'ajoute à `pending = (jour, ms)` (gain du jour non encore attribué). L'attribution (choix de l'appli) fait passer `pending` dans `bonus[pkg]`. Une seule appli éligible : réservation et attribution dans la MÊME mutation (plus de fenêtre). Au retour (processus tué, appli quittée) : « Où mettre ton temps ? » réaffichée à la prochaine ouverture (Q44) ; `ON_STOP` n'attribue plus rien.
- **Défis successifs** : un second défi libre fini alors que `pending` n'est pas vide ADDITIONNE son gain à `pending.ms` (même plafond de 30 min, compté sur `Σ bonus + pending`) ; un seul choix ensuite, pour le total.
- **Toutes les applis bloquées** (ou aucune éligible) avec `pending` non vide : la feuille n'est PAS affichée ; elle l'est dès qu'une appli redevient éligible (défi de blocage, ou appli ajoutée en cours de journée ; une limite relevée est un assouplissement, en attente pour demain : elle ne rend rien éligible aujourd'hui) ; sinon `pending` expire au minuit de confiance (Q45).
- **Garde « déjà crédité » (scénario D)** : `applyFreeCredit(pkg, ms)` attribue `min(ms, pending.ms)` puis vide `pending` ; un second appui trouve `pending` vide → 0. Côté écran, `credit()` ignoré dès que l'étape n'est plus `STAGE_PICK`.
- **`freeMinutes` des stats = gain réel** : écrit à l'ATTRIBUTION (plus à la réservation). La ligne du défi (défis libres +1, pompes, `challengeLog`) reste écrite à la fin du défi : pompes et XP ne dépendent jamais du choix. Crédit expiré : `freeMinutes` reste à 0 pour ce défi.
- **Appli bloquée (Q43 (a), décidé le 19/11)** : elle ne reçoit pas de supplément. Garde dans `UsageTimer.applyFreeCredit` sur l'état durable `pkg in blocked` (vrai aussi pendant un joker ou une grâce : le joker ne rend pas l'appli éligible) : renvoie 0 et garde `pending`. Grisée dans « Où mettre ton temps ? ». Le défi de blocage reste la seule façon de débloquer. Une appli qui reçoit un supplément AVANT d'être bloquée est bloquée plus tard, normalement.
- **Appli retirée puis remise en cours de journée** : son `bonus` reste dans la ligne de stats, le minuteur le relit (§17.3) ; rien de perdu, rien de doublé.

### 17.3 Stockage et ordre des écritures

- **Source unique : la ligne de stats du jour.** Nouveau 15ᵉ champ de `DayStats` : `freeBonus: Map<String, Long>` (`pkg=ms,…`), écrit seulement s'il est non vide (`frozen` et `unmonitoredMs` vides gardent leur place) ; ancienne ligne à 13 ou 14 champs → vide. Sommé par `plus` / `mergedWith` (correction sur un jour existant). Le crédit en attente : clé `free_pending` (`jour|ms`, gains additionnés) du DataStore `stats`, dans `StatsMeta`.
- **Minuteur = copie en mémoire** : `UsageTimer` porte `bonus` et `pending` (logique pure, testée) ; ils ne sont PAS dans `UsageSnapshot`. Le plafond `freeCreditMs` reste dans la sauvegarde du minuteur.
- **Relecture au chargement** : APRÈS `advanceClock` et `StatsRepository.onMoment` (stats chargées et déjà décalées par une éventuelle `CORRECTION`), puis `restore` : `bonus` = `freeBonus` de la ligne du jour de confiance, `pending` = `free_pending` s'il porte ce jour ; plafond = `max(sauvegardé si même jour, Σ bonus + pending)` (jamais plus bas que ce qui est accordé). Cas verrouillé : processus tué après l'écriture des stats décalées par `CORRECTION`, avant l'ancre ; à la relance la sauvegarde du minuteur porte encore le jour provisoire, la relecture se fait sur le vrai jour.
- **Relecture à chaque changement de jour en direct** (`MIDNIGHT`, `REBOOT`, réancrage) : `resetForNewDay` reçoit, par un rappel comme `onRealMidnight` (`freeStateOf(jour)`), le `freeBonus` et le `free_pending` de la ligne CIBLE si elle existe (ligne « à venir » écrite avant un retour d'horloge, tué juste après minuit…) ; sinon tout à 0. Plafond = même `max`.
- **Même `edit`** : réservation = ligne du défi (défis libres, pompes, `challengeLog`) + `free_pending` ; attribution = `freeBonus[pkg]`, `freeMinutes` et suppression de `free_pending`. Chacune en une écriture du DataStore `stats` (`StatsRepository.flush` écrit déjà lignes et méta ensemble).
- **Ordre** : inchangé, stats → XP (`writeCorrection`) → minuteur + ancre (`launchSave`) ; `recordXp` après la mutation, comme aujourd'hui. Tué entre les stats et le minuteur : les stats font foi (relecture ci-dessus), le plafond par le `max`.
- **Jour provisoire** : défi libre permis ; ligne, `freeBonus` et `free_pending` écrits sous le jour provisoire (pas de clôture). À la `CORRECTION` : la ligne est décalée avec son `freeBonus` (déjà par `StatsBook`) ; `free_pending` décalé du même nombre de jours, dans le même `edit`, sous la même clé `correction_done`. En mémoire : `bonus` et `pending` gardés (pas de remise à zéro), `pending.jour` suit le jour.
- **REBOOT** : borne basse sur le même jour → tout gardé (relu des stats). Nouveau jour confirmé → `bonus` relu de la ligne cible (0 en général), la ligne de la veille garde son `freeBonus` (verdict de la veille juste) ; `pending` d'un jour passé expire (Q45) : `free_pending` effacé à la sauvegarde suivante.
- **Clôture** : `freezeBefore` calcule `validated` avec `failures(d, limites)`, qui lit `d.freeBonus` : rien à ajouter au `FrozenDay` (`appLimits` reste la limite sans supplément). **Progrès** (vue d'une appli, jour clos) : limite affichée = `frozen.appLimits[pkg] + d.freeBonus[pkg]`, comme la Série (même jour, même chiffre).
- **Migration** (jour de la mise à jour) : les crédits déjà pris sous l'ancienne règle ont diminué `used` sans `freeBonus` ; le plafond sauvegardé est gardé (`max`). Ce jour-là seulement, P12 peut encore rater le jour (accepté, noté aux risques).

### 17.4 L'XP ne baisse jamais

| Changement | Pourquoi l'XP ne peut pas baisser | Preuve |
|---|---|---|
| Supplément dans la validation (P12) | des jours ratés deviennent validés : seulement des crédits FUTURS en plus ; un jour clos garde son verdict figé | `DefiLibreValidationTest` (P12), `SerieBadgeAcquisTest` inchangé |
| `freeMinutes` à l'attribution | aucune XP ne lit `freeMinutes` (`XpRebuild` lit `freeChallenges` et `challengeLog`, écrits à la fin du défi comme avant) | `DefiLibreXpTest` : total identique avant / après l'attribution, et après rebuild |
| Crédit en attente expiré ou jamais attribué | pompes, défi libre et XP déjà écrits à la réservation | `DefiLibreRepriseTest` (tué sur le choix, minuit) |
| Garde « déjà crédité » | ne touche que le supplément | P8 D |
| Relecture `bonus` / `pending` / plafond au chargement | minuteur seulement, aucune écriture d'XP | `DefiLibreChargementTest` |
| Migration | rien de recalculé sur les jours clos | `DefiLibreMigrationTest` |

### 17.5 Tests

- **Réactivés** : P8 ×3 (`ReproDefiLibreTest`, écrits avant cette phase pour l'option A : passent sans changer de signature).
- **Changent de sens** (vus rouges sur le code actuel d'abord, comme les autres) : `FreeCreditTest.credit_reduces_the_apps_total_but_never_below_zero` → « le supplément monte la limite, `used` intact » ; `credit_does_not_unblock…` → selon Q43.
- **Nouveaux, chacun vu rouge sur le code actuel avant la correction** :
  - `DefiLibreValidationTest` : P12 (15 min, 10 min d'usage, +12, 10 min → validé), jour clos validé avec `freeBonus`, `AppOverLimit` avec la limite du jour.
  - `StatsDataTest` : 15ᵉ champ (ligne à 13, 14, 15 champs relue), somme par `plus` / `mergedWith`, `freeMinutes` = gain réel (plafond partiel 18 min).
  - `DefiLibreRepriseTest` (Robolectric, processus tué / relancé) : tué sur « Où mettre ton temps ? » → crédit relu, attribué une fois ; tué entre stats et minuteur → `bonus` et plafond relus ; minuit avec crédit en attente (Q45) ; appli bloquée (Q43).
  - `DefiLibreHorlogeTest` : minuit remet `bonus` à 0 ; `REBOOT` sous borne basse garde ; `REBOOT` nouveau jour remet ; jour provisoire puis `CORRECTION` : ligne, `freeBonus` et `free_pending` sur le vrai jour, tué après l'écriture des stats.
  - `DefiLibreXpTest`, `DefiLibreMigrationTest` (§17.4).
  - Ajoutés après la relecture Gemini (19/11) :
    - défi libre à cheval sur minuit : gain au NOUVEAU jour, sur le plafond du nouveau jour, rien écrit dans le jour clos (ni ligne, ni `freeBonus`, ni `frozen` changé) ;
    - Q43 (a) sous joker : appli bloquée en grâce → 0, `pending` gardé, grisée ;
    - second défi avec `free_pending` non vide : gains additionnés, plafond respecté (20 + 20 → 30), un seul choix, un seul crédit ;
    - toutes bloquées : pas de feuille ; déblocage par défi de blocage → feuille affichée, attribution ; sans déblocage → expiré à minuit ;
    - Progrès (vue appli) et Série sur un jour clos avec `freeBonus` : même limite affichée, même verdict ;
    - côté minuteur, relecture après `onMoment` : tué après les stats décalées par `CORRECTION`, avant l'ancre → `bonus`, `pending` et plafond sur le vrai jour ;
    - relecture à chaque changement de jour en direct (`MIDNIGHT`, `REBOOT`, réancrage) avec une ligne cible déjà porteuse de `freeBonus` / `free_pending` : repris, plafond = `max`.
  - Écran (après la maquette) : double appui sur deux lignes = un crédit ; texte de fin = gain réel ; captures ×1,0 / 1,3 / 1,5 / 2,0 ; TalkBack ; « Supprimer les animations ».
- Contrôle : chaque test nouveau échoue en cassant volontairement la correction (garde retirée, relecture des stats retirée).

### 17.6 Affichage : ce qui doit montrer la limite du jour

**Maquette validée par Damien le 19/11** (elle prime sur la liste qui suit) :
- **Accueil, carte « Temps restant »** : « 35 min / 40 min » (restant / limite du jour) et, après le nom de l'appli, une pastille teal `#43DCD0` « +20 min » (supplément du jour). **Tuile de l'appli dans le carrousel** : valeur + pastille « +20 ».
- **Barre, au retour sur l'Accueil après le défi libre** : elle s'allonge, la partie gagnée s'allume en teal, puis fondu vers le gris. Joue UNE seule fois (même règle qu'une valeur changée qui glisse seule), retenue sous « LEVEL UP ! », durées et courbes dans `PbMotion`, fonction pure du temps ; « Supprimer les animations » → directement l'état final gris. Ensuite barre uniforme : seule la pastille reste.
- **Couleurs** : jamais de bleu (réservé aux réglages en attente) ni de rouge pour le supplément.

Liste de ce qui lit la limite du jour (le dessin hors Accueil suit la maquette quand elle le précise) :

`AppUsage` gagne `bonusMs` et `dayLimitMs` ; `thresholdMs` reste la limite réglée (utilisée par `effectiveThresholds`). Tout ce qui compare l'usage à une limite passe à `dayLimitMs`.

- **Accueil** : carte de chaque appli (« / 15 min » → limite du jour, et le supplément visible : forme selon la maquette) ; barre et couleur (`HomeLogic` : part consommée) ; tuile « la plus proche de sa limite » (`closestApp`) et sa valeur en minutes.
- **Notification** : compte à rebours « temps restant avant blocage » et liste « Instagram 34:12 » : le restant inclut déjà le supplément via `remainingMs` ; la limite elle-même n'y est pas affichée (à confirmer par la maquette).
- **Feuille « Défi libre »** : le gain dit où il va (« ajouté à ta limite d'aujourd'hui ») ; « Encore N min à gagner aujourd'hui » inchangé. `GoalDetailScreen` (gain rapide / séries) : même calcul.
- **« Où mettre ton temps ? »** : « N min restantes » = restant avec le supplément ; aperçu de la limite du jour après le gain (selon la maquette) ; applis bloquées selon Q43.
- **Écran de fin** : « +20 min sur Instagram » devient toujours vrai ; ajout éventuel de la limite du jour (maquette).
- **Hors maquette, même calcul** : Série / Progrès (phrase `AppOverLimit` : « 32 min sur 35 » ; vue d'une appli sur un jour clos = `frozen.appLimits + freeBonus`, §17.3), panneau développeur (supplément et crédit en attente par appli).

### 17.7 Mesure du délai avant l'écran de fin (§14)

- Instant de la dernière pompe (succès, `elapsedRealtime`) → première image de `FreeChallengeResult` (après `XpRepository.flush`). Deux repères `Log.i` dans la version DEV seulement, lus par `adb logcat` ; écran vide entre les deux (fond seul).
- Sur le Pixel à ×1,3, 5 défis libres faits par Damien (10 pompes), dont 1 avec montée de niveau si possible. Tableau : essai / délai / écritures en cours.
- Seuil (Q46) : médiane ≤ 300 ms et maximum ≤ 1 s sur 5 essais ; au-delà, chercher l'écriture qui retient `flush` avant de toucher à l'écran. Faite en 5a, avant tout changement d'écran (référence), refaite en 5b.

### 17.8 Découpage : 5a puis 5b, un ARRÊT chacune

- **5a — Mécanique, sans nouvel écran** (≈ 9 fichiers : `UsageTimer`, `UsageTracker`, `StatsData`, `StatsBook` / `StatsRepository` (`free_pending`, correction), `HomeLogic.failures`, `FreeChallengeFlow` (garde, une mutation pour une appli, `ON_STOP` n'attribue plus, feuille existante réaffichée au retour si une appli est éligible, Q44), `UsageDebugPanel`, `AppUsage`, Progrès (limite d'un jour clos + `freeBonus`)). Les écrans existants lisent `dayLimitMs` sans changer de mise en page (« / 35 min »). P8 ×3, P12, §17.5 sauf écran, mesure §17.7. **ARRÊT** : tableau scénario / attendu / obtenu, suite complète (`/suite-tests`), captures comparées au pixel (différences attendues : aucune sans défi libre dans le décor).
- **5b — Affichage selon la maquette de Damien** (Accueil : pastille, « restant / limite du jour », barre animée une fois ; tuile du carrousel ; feuille, choix, écran de fin) ; tests d'écran de §17.5, dont l'animation de la barre à horloge figée (début, teal, fin grise, retenue sous LEVEL UP, rejouée nulle part) ; mesures ±5 % contre la maquette aux quatre échelles ; `/valider-telephone` à ×1,3 ; mesure du délai refaite. `DESIGN.md` : « limite du jour = limite + supplément du défi libre ». **ARRÊT.**

### 17.9 Risques

- Deux copies (`bonus` / `pending` en mémoire, stats sur disque) : tenues par une seule écriture (stats) et la relecture au chargement ; le test « tué entre stats et minuteur » le verrouille.
- Jour de la mise à jour : P12 encore possible ce jour-là (§17.3, migration).
- Crédit en attente laissé longtemps (toutes bloquées) : il expire à minuit (Q45) ; aucune XP ni pompe perdue.
- 15ᵉ champ : lecture par index (`p.size >= 15`), comme le 14ᵉ ; une ligne plus courte reste lisible.

### 17.10 Questions (tranchées par Damien le 19/11, §12 : Q43 (a), recommandations retenues pour Q44 à Q47)

- **Q43. Défi libre et appli bloquée** : (a) une appli bloquée ne reçoit pas de supplément, grisée dans le choix, le crédit attend (**recommandé** : le défi de blocage reste la seule sortie d'un blocage ; pas de déblocage sans casser la série), ou (b) le supplément débloque si `limite + bonus > used`, jour validé ?
- **Q44. Crédit en attente au retour** (processus tué ou appli quittée sur le choix) : « Où mettre ton temps ? » réaffiché à la prochaine ouverture de PushBlock, `ON_STOP` n'attribue plus rien (**recommandé** : le choix de l'utilisateur est respecté, le crédit est sur le disque), ou attribution automatique à l'appli la plus utilisée (comme `ON_STOP` aujourd'hui, étendu au processus tué) ?
- **Q45. Crédit en attente au minuit de confiance** : il expire, pompes et XP gardées, `freeMinutes` à 0 (**recommandé** : le supplément est « pour la journée » ; un nouveau jour a son propre plafond), ou il passe au nouveau jour en consommant son plafond ?
- **Q46. Seuil du délai avant l'écran de fin** : médiane ≤ 300 ms et maximum ≤ 1 s sur 5 essais (**recommandé** ; au-delà, on cherche l'écriture qui retient `flush` avant de toucher à l'écran), ou mesure seule, sans seuil ?
- **Q47. Découpage 5a puis 5b** (**recommandé** : la mécanique se valide avant la maquette), ou une seule phase après la maquette ?

## 18. Phase 6 : plan détaillé (09/12, Claude Code, EN ATTENTE DE VALIDATION ; corrigé le 09/12 après relecture)

### 18.1 Code (petit, avant tout essai)
- **`ClockStatus`** (`time/ClockState.kt:9`) : ajout de `nowMs` (heure de confiance), `networkMs` (heure réseau lue, ou null), `rebooted` et `networkConfirmed` du dernier avancement, et du dernier `DayChange` (cause, `crossed`, `crossedSkipped`). Le panneau les lit ici et nulle part ailleurs (`SourceHorlogeTest`).
- **Panneau développeur** : bloc « Horloge » lu dans `ClockState.status` / `today` (§15.6) : cohérente / incohérente, `unconfirmed`, `provisional`, ancre (heure murale, numéro de démarrage, fuseau, jour), heure de confiance, heure réseau lue (ou « aucune »), dernier changement de jour (cause, jours enjambés, sautés ou non), `unmonitoredMs` du jour. La lecture directe d'`AUTO_TIME` du panneau (`UsageDebugPanel.kt:64`) disparaît.
- **Repères DEV** (`Log.i`, étiquette `PushBlockHorloge`, `BuildConfig.DEBUG` seulement, comme `FreeChallengeTiming`) : chaque `DayChange` (cause, jours enjambés, sautés) ; chaque avancement où `rebooted` est vrai (avec `unconfirmed`, `networkMs`) ; passage `unconfirmed` vrai → faux (confirmation : par quoi, réseau ou ±2 min) ; passage cohérente ↔ incohérente ; premier `networkMs` non nul de chaque démarrage. Sans ces repères, S6 (même jour, aucun `DayChange`) ne laisserait aucune trace.
- **Mesure Q31** (DEV seulement) : durée de chaque `AndroidClockSource.read()`, avec le thread (principal ou non) ; durée totale des lectures d'un tick (`refreshSystemState()` puis `tick()` = deux `mutate`, donc deux `read()`, `PushBlockAccessibilityService.kt:78-84`) et d'un événement d'accessibilité (`refreshSystemState()` est appelé AVANT le filtre `TYPE_WINDOW_STATE_CHANGED`, ligne 113 : un `read()` par événement reçu, quel que soit son type) ; nombre de `read()` par seconde pendant le comptage. Résumé écrit dans le log toutes les 300 lectures (médiane, 99ᵉ centile, maximum). Aucun changement de comportement dans cette phase.
- Tests : rendu du panneau (statut factice), test de source mis à jour (§15.6 : il ne reste que l'adaptateur et les diagnostics). Suite complète par `/suite-tests` avant le téléphone.

### 18.2 Scénarios (Pixel, ×1,3 ; Damien désactive d'abord le service de la release 1.0.0, §12)
Chaque scénario : état relevé AVANT et APRÈS (panneau en capture, `logcat -s PushBlockHorloge`, DataStore et `xp.db` lus par `run-as` en lecture seule). Tableau scénario / attendu / obtenu. Jour J = jour des essais.

**Prérequis avant S2** : un cumul non nul sur au moins 2 applis surveillées, et au moins un défi libre fait (plafond entamé, supplément attribué) ; sinon « rien remis à zéro » ne prouve rien. Au moins 2 applis surveillées non bloquées pour S9 (« Où mettre ton temps ? » n'apparaît qu'à partir de 2, `UsageTracker.kt:504-507`).

**Jour J (non destructif pour la série DEV)**

| # | Scénario | Fait par | Attendu |
|---|---|---|---|
| S1 | Installation par-dessus (`/valider-telephone`) | Claude | Ancre gardée, rien de sauté, service relié après 10 s |
| S2 | Heure avancée de +1 j à la main (heure auto coupée) | Damien | Incohérente ; ni cumul, ni joker, ni plafond remis ; aucun jour validé ni XP de jour |
| S3 | Heure reculée de −1 j ; PENDANT le recul : 2 min d'Instagram et 1 défi libre (compte dans les 5 de S9) ; puis heure auto remise | Damien | Incohérente pendant le recul ; l'usage s'ajoute au cumul de J (P5 A), le défi et son XP sont sur J, l'XP monte (P6 B) ; rien ne recule (cumuls, série, XP) ; cohérente au retour de l'heure |
| S4 | Heure réglée sur 23 h 59, attendre 2 min | Damien | Pas de nouveau jour (P1) |
| S5 | Fuseau changé à la main vers l'OUEST, sur une date J−1 (ex. Honolulu, avant 11 h à Paris), puis retour à Paris | Damien | R6 : date J−1 ignorée, jour de confiance reste J, rien remis ni clos, un seul « aujourd'hui ». Le franchissement vers l'EST est S13 (il fixerait le jour à J+1 et S8 ne verrait plus de minuit) |
| S6 | Redémarrage simple, en ligne | Damien | Repère `rebooted` ; confirmation par l'heure réseau (ou par ±2 min si `networkMs` est là dès le 1ᵉʳ avancement : `unconfirmed` ne passe alors jamais à vrai en sortie) ; aucun `DayChange` (même jour) ; `unmonitoredMs` inchangé |
| S7 | Mode avion, date réglée sur J+1 (heure auto coupée), redémarrage, puis mode avion coupé (heure auto toujours coupée) | Damien | Hors ligne : `unconfirmed`, borne basse, jour de confiance J, aucune remise à zéro. Au retour du réseau : confirmation par `networkMs` (heure vraie de J), aucun `DayChange`, aucun jour sauté (c'est le versant triche de P11) ; reste incohérente tant que l'heure du téléphone est à J+1 ; heure réseau lue avec heure auto coupée (AOSP §13, à vérifier sur Android 17). Si `networkMs` est non nul dès le 1ᵉʳ avancement hors ligne : confirmation immédiate, noté tel quel |
| S9 | 5 défis libres réels (10 pompes), dont celui de S3 et 1 avec montée de niveau si possible. Un défi : quitter sur « Où mettre ton temps ? », rouvrir PushBlock (choix réaffiché, Q44), attribuer. Puis utiliser Instagram AU-DELÀ de sa limite de base mais sous sa limite du jour (P12). Dernier défi de la journée : quitter sur le choix, rouvrir pour voir le choix, quitter SANS choisir, ne plus rouvrir PushBlock avant minuit (crédit en attente pour S10) | Damien | Supplément sur l'appli choisie ; crédit en attente réaffiché (Q44) ; Instagram non bloquée entre limite de base et limite du jour ; délais §18.3 |
| S8 | Vrai minuit (après S9), téléphone allumé, Instagram ouvert à 23 h 58 sans atteindre sa limite du jour avant minuit | Damien (Claude lit après) | Coupe au vrai minuit : cumul d'Instagram partagé (part avant minuit sur J, part après sur J+1) ; cumuls, jokers, plafond remis ; jour J clos avec ses limites et son `freeBonus` ; `unmonitoredMs` de J = 0 ; J validé malgré l'usage au-delà de la limite de base (P12) ; série +1 et +30 XP `day_valid` si une appli était éligible au début de J |
| S10 | Matin de J+1 | Claude (lecture) | Supplément remis à 0 ; `free_pending` vide et `freeMinutes` à 0, pompes et XP du dernier défi gardées (Q45) ; jour J figé avec `freeBonus` |

**Jour J+1 (journée sacrifiée, seulement si Damien l'accepte, Q48 : la série DEV repart de 0)**

| # | Scénario | Fait par | Attendu |
|---|---|---|---|
| S11 | Appli surveillée bloquée (limite atteinte pour de vrai) ; joker de 5 min ; pendant le joker, heure reculée de −3 h (heure auto coupée), puis remise | Damien | Le joker se termine 5 min après son début en temps réel, pas plus tard (P7) ; dans « Où mettre ton temps ? » (défi libre fait pendant le blocage), l'appli bloquée et l'appli sous joker sont grisées, le crédit attend (Q43 a) |
| S12 | Service d'accessibilité DEV coupé par Damien > 15 min, téléphone allumé, puis réactivé | Damien | `unmonitoredMs` de J+1 > 15 min ; le lendemain (lecture de Claude), J+1 = raté « PushBlock désactivé », série DEV à 0 (P10, Q4, Q34, Q38, Q41) |
| S13 | En fin d'après-midi, fuseau changé vers l'EST sur la date J+2 (ex. Kiritimati), puis retour à Paris | Damien | Jour de confiance J+2 adopté tout de suite (`DayChange` `MIDNIGHT`, J+1 clos en avance avec ses limites, cumuls remis) ; au retour sur Paris, le jour reste J+2 (R5 / R6) : le reste de la soirée compte sur J+2, et le vrai minuit suivant ne change pas de jour |

Ordre : S1 à S7 de jour, l'un après l'autre, en revenant à l'heure et au fuseau automatiques entre deux ; S9 dans la journée ; S8 le soir ; S10 le matin suivant ; S11, S12 puis S13 (toujours en dernier) le même jour J+1 ; lecture finale par Claude le matin de J+2. Le téléphone reste allumé les deux nuits.

### 18.3 Mesures
- **Délai avant l'écran de fin (§17.7)** : 5 essais de S9, `adb logcat -s PushBlockDelai` (repères existants, dernière pompe → première image de l'écran de fin). Tableau : essai / crédité / attente de l'XP / XP écrite / écran de fin / écritures en cours. Seuil Q46 : médiane ≤ 300 ms, maximum ≤ 1 s (5a : 121 à 145 ms ; 5b : 150 / 151 ms).
- **Coût de l'horloge sur le thread principal (Q31)** : `read()` tourne sous `synchronized(lock)` sur le thread de l'appelant, qui est le thread principal dans tous les chemins en direct (boucle d'une seconde et `onAccessibilityEvent` du service, `heartbeat()` de `MonitorForegroundService`, `onResume()` de `MainActivity`, actions de l'interface). Le Pixel 8 Pro affiche à 120 Hz : 8,33 ms par image. Mesures sur ≥ 300 ticks de comptage : durée d'un `read()` (médiane, 99ᵉ centile, maximum), durée totale par tick (deux `read()`), nombre de `read()` par seconde. **Seuil : 99ᵉ centile d'un `read()` ≤ 1 ms (donc ≤ 2 ms par tick).** Au-delà, proposition à Damien (rien n'est changé dans cette phase) : heure réseau lue hors du thread principal et mise en cache, et / ou un seul `read()` par tick (l'état écran / verrouillage relu sans avancer l'horloge, ou `refreshSystemState()` après le filtre des événements).
- **Coupures (Q41)** : `unmonitoredMs` relevé après S6, S7, S8 et S12. Attendu exact : 0 ms après S6 et S7 (redémarrage : `ServiceWatch.parts` ne compte rien, `ServiceWatch.kt:50-52`) et après S8 (nuit téléphone allumé, service connecté) ; au plus quelques secondes de reconnexion, toujours ≤ 15 min. Après S12 : > 15 min sur J+1.

### 18.4 Ce que Damien fait lui-même
Désactiver puis réactiver le service de la release 1.0.0 ; couper puis réactiver le service DEV (S12) ; tous les changements d'heure, de date, de fuseau, l'heure automatique, le mode avion, les redémarrages ; les pompes (S3, S9, S11) ; laisser le téléphone allumé les nuits de J et J+1. Claude n'envoie aucune commande sur l'heure, la police, la densité, l'accessibilité, et ne tape rien pendant ces réglages.

### 18.5 Non testable sur le téléphone (reste couvert par les tests JVM)
- R4 en avant (écart stable 24 h) : possible seulement si Damien accepte une journée entière en heure fausse ; sinon JVM seule.
- P4 (course au chargement) et P9 (processus tué avant l'écriture Room) : demandent de tuer le processus au bon instant (force-stop interdit).
- P11 versant honnête (nuit téléphone éteint, rallumage hors ligne) et vrai jour sauté par redémarrage sur plusieurs jours (Q1, Q4) : demandent d'éteindre le téléphone une ou plusieurs nuits ; testables seulement si Damien le propose.
- P14 (défi de blocage à cheval sur minuit) et Q32 (joker à travers un redémarrage) : possibles en option le jour J+1 (S11) si Damien le veut ; sinon JVM seule.
- Processus tué sans `ApplicationExitInfo` (force-stop interdit) ; chemin avant l'API 33 (`AUTO_TIME`) ; installation neuve (jour provisoire, `CORRECTION`) sans effacer les données de la DEV ; changements d'heure d'été (prochain en mars) ; sauts de 30 ou 400 jours ; restauration sur un autre téléphone.

### 18.6 Décision à prendre
- **Q48. Journée sacrifiée J+1 (S11 à S13)** : la série DEV repart de 0 et J+1 est faussé (raté, clos en avance). Oui, on teste P7, Q43 (a), P10 et le franchissement vers l'est sur l'appareil (**recommandé** : ce sont des problèmes élevés, et le service coupé n'a jamais été vu sur un vrai téléphone), ou non, ces quatre points passent au §18.5 ?

### 18.7 ARRÊT
Tableau des scénarios, deux tableaux de mesures, captures du panneau (avant / après de chaque scénario) dans `docs/ref/horloge/phase6/`, suite complète ; `DESIGN.md` inchangé (aucun écran utilisateur touché).
