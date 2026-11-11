# Audit des invariants de l'XP et de la série (11/11/2026)

Audit **statique** (lecture du code de la branche `ui-5c`, arbre de travail du 11/11/2026). Aucun test, aucun Gradle, aucun téléphone : chaque scénario ci-dessous est déduit du code et reste **à reproduire par un test JVM** (phase 0 de `PLAN_horloge_serie.md`). Aucun correctif n'est appliqué.

Chemins relatifs à `app/src/main/kotlin/com/pushblock/app/`. J = jour réel, J−1 la veille, J+1 le lendemain.

Hors périmètre, par consigne : l'horloge qui **avance** (limite connue, `PLAN_parcours.md` §1bis-B). Elle n'est pas comptée comme découverte ; quand une faille a aussi une variante « en avant », c'est dit en une ligne.

## 1. Résumé

| # | Faille | Invariant touché | Gravité |
|---|---|---|---|
| F1 | Le garde « vrai minuit » ne regarde que le saut qui franchit minuit : reculer l'horloge puis laisser passer minuit remet tout à zéro | plafond 30 min, limite retenue, blocage, jokers | **Critique** |
| F2 | Deux définitions d'« aujourd'hui » (fuseau figé au démarrage dans le minuteur, fuseau vivant ailleurs) : un changement de fuseau clôt le jour en avance et le fige « validé » | série, jour validé, fuseau horaire | **Critique** |
| F3 | Pendant un recul d'horloge, l'usage, les défis de blocage et les jokers sont rangés dans un jour déjà clos, dont le verdict ne change plus | série, jour validé, horloge qui recule | **Élevée** |
| F4 | Un jour sans mesure (service d'accessibilité coupé, appli pas lancée) compte comme validé pour la série et ses badges | ce qui valide un jour | **Élevée** |
| F5 | Au chargement, les statistiques du disque sont jetées si la mémoire contient déjà une donnée : historique perdu, série remise à 1 | série (perte irréversible) | **Élevée** (rare) |
| F6 | Badge de série : l'éligibilité n'est vérifiée qu'aujourd'hui, pas sur les jours de la série | applis éligibles, bonus | Moyenne |
| F7 | Appli éligible ajoutée à 23 h 58 : le jour entier devient « éligible » ; son retrait s'applique à minuit | applis éligibles | Moyenne |
| F8 | Minuit pendant un défi de blocage : le défi est compté sur le nouveau jour, qui est raté dès 00 h 01 | minuit pendant un défi | Moyenne |
| F9 | Le temps gagné au défi libre n'entre pas dans la validation du jour : jour raté sans jamais avoir été bloqué | ce qui valide un jour | Moyenne |
| F10 | L'XP est publiée avant d'être écrite dans Room ; stats et journal ne sont pas réconciliés | l'XP ne baisse jamais | Moyenne |
| F11 | Le jour de l'XP suit le fuseau du téléphone : objectif du jour et « journée complète » crédités après coup pour la veille | bonus, plafond par jour | Faible |
| F12 | Reconstruction (`XpRebuild`, non branchée) : dégressif recalculé sur un journal vide | dégressif (dormant) | Faible |
| F13 | `onClockEvent` n'avance pas le minuteur, contrairement à son commentaire | horloge | Faible |
| F14 | Choix de l'appli après un défi libre : rien n'empêche deux crédits (double appui) | plafond 30 min | Faible (à confirmer) |

## 2. Ce qui tient

- **L'XP ne baisse pas par les règles.** Journal en ajout seul (`xp/XpLedgerStore.kt:33`, insertion `IGNORE`), montants jamais négatifs (`xp/XpEngine.kt:111`, `coerceAtLeast(0)`), total = somme du journal (`xp/XpState.kt:51`). Un changement de barème ne recalcule pas le passé : le montant est stocké dans l'entrée. Une famille de badges retirée garde son XP dans le total (seule la lecture du palier renvoie `null`).
- **Reconstruction.** `XpRepository.rebuildFromHistory` (`xp/XpRepository.kt:197`) n'ajoute que des clés absentes : elle ne peut pas faire baisser l'XP. Elle n'est appelée nulle part aujourd'hui. Voir F12 pour le sur-crédit possible.
- **Dégressif et plafond de 250.** Calculés sur le cumul du jour lu dans le journal (`xp/XpEngine.kt:103-118`) : rejouer, tuer l'appli ou changer de défi ne contourne rien. Le plafond tient **par date de journal** ; ce qui bouge, c'est la date (F2, F11).
- **Chaque bonus une fois.** Clé primaire par bonus (`day_goal:<date>`, `day_valid:<date>`, `day_complete:<date>`, `week_under_limits:<lundi>`, `week_no_joker:<lundi>`, `badge:<famille>:<n>`, `pushups:<instant>`), filtrée en mémoire (`xp/XpRepository.kt:257`) puis par Room. Aucun double crédit trouvé. Les défauts sont en amont : qui a droit au bonus (F4, F6, F7) et pour quel jour (F2, F3, F11).
- **Plafond de 30 min du défi libre**, hors manipulation d'horloge : `usage/UsageTimer.kt:358-363`, sauvegardé et borné au rechargement (`:462`).
- **Limite retenue**, en usage normal : un assouplissement n'est actif qu'au minuit du minuteur (`settings/AppSettings.kt:105-128`) et `DayLimits.effective` prend la plus basse (`usage/DayLimits.kt:27-31`). Elle cède avec F1.
- **Heure d'été.** Aucun effet : les jours viennent de `LocalDate`, le début de jour de `atStartOfDay(zone)`, et l'heure epoch ne saute pas.
- **L'écran total ne compte pas pour la série.** Déjà vrai : `HomeLogic.failures` (`home/HomeLogic.kt:146-158`) ne lit que les applis surveillées, les jokers et les défis de blocage ; `FrozenDay.screenLimitMs` n'entre pas dans `validated`. Aucun test ne le verrouille.

## 3. Failles

### F1 — Le garde « vrai minuit » se contourne en reculant l'horloge avant minuit (Critique)

- **Où** : `usage/UsageTimer.kt:200-204` (`isRealDayChange` compare au **dernier point**), `:254` (le faux jour est adopté), `:257-258` (le point de comparaison est remplacé même quand l'horloge vient d'être jugée modifiée). Même logique dans `usage/ScreenTimeTracker.kt:58-62`.
- **Scénario** : J à 14 h. Instagram bloqué, 2 jokers utilisés, 30 min de défi libre déjà gagnées, limite 15 → 120 min demandée (en attente). Régler l'heure sur J−1 à 23 h 50. Le minuteur voit un saut incohérent, n'efface rien, mais **adopte J−1** et mémorise ce point. Attendre 10 minutes : l'horloge passe de J−1 à J, les deux écarts (heure murale, `elapsedRealtime`) sont égaux, donc « vrai minuit ». Remettre l'heure automatique.
- **Résultat** : cumuls à zéro et applis débloquées sans pompes (`:242-243`), jokers rechargés (`:245`), plafond du défi libre remis à 0 (`:247`) donc 30 min de plus le même jour, assouplissements appliqués tout de suite (`:244`). En prime, `DayLimitsRepository.ensureDay` (`usage/DayLimits.kt:69-80`) réenregistre les limites « de début de journée » à chaque changement de date : après l'aller-retour, la limite retenue de J est la limite **relevée**, et un jour déjà raté redevient validé à la clôture.
- **Variante en avant** (famille connue, mécanisme nouveau) : régler l'heure sur 23 h 59 **du même jour**. Aucun changement de date au moment du saut, donc aucun contrôle ; une minute plus tard, « vrai minuit ».
- **Tests existants** : `ClockEmergencyTest.clock_moved_backward_does_not_reset_either` et `FreeCreditTest.cap_is_not_reset_when_the_clock_is_changed` ne vérifient que l'instant du saut, pas le minuit suivant.
- **Correctif proposé** : comparer à une **ancre de confiance** (heure murale, `elapsedRealtime`, numéro de démarrage) qui n'avance que tant que l'horloge est cohérente ; tant qu'elle ne l'est pas, le temps de confiance = ancre + temps écoulé, et le jour ne change qu'à ce minuit-là. C'est le cœur de `PLAN_horloge_serie.md`.

### F2 — Deux définitions d'« aujourd'hui » : le fuseau (Critique)

- **Où** : le minuteur et le temps d'écran figent le fuseau à leur création, c'est-à-dire au démarrage du processus (`usage/UsageTimer.kt:145`, `usage/ScreenTimeTracker.kt:24`, instances créées à `usage/UsageTracker.kt:37` et `:52`). Tout le reste lit le fuseau vivant : `stats/StatsRepository.kt:27` (`LocalDate.now()`), utilisé par la clôture (`usage/UsageTracker.kt:134`), l'XP (`:150`), les défis et jokers (`stats/StatsRepository.kt:52`, `:60`, `:77`), les limites du jour (`usage/UsageTracker.kt:315`) et les écrans.
- **Scénario (triche)** : J vers midi, heure de Paris, sous les limites. Passer le fuseau sur UTC+14 : la date locale devient J+1 sans que l'heure epoch bouge (`XpClock` ne voit rien, et une comparaison à `elapsedRealtime` non plus). Au prochain événement, `freezePastDays` clôt J et le fige **validé** ; `day_valid:<J>` rapporte +30 tout de suite. Revenir à Paris. Dépasser la limite, faire des défis de blocage : ils s'ajoutent à la ligne de J, mais un jour figé ne se rejuge jamais (`home/HomeLogic.kt:135`, `stats/StatsData.kt:129`). Série intacte, +30 gardés, semaine comptée.
- **Scénario (voyageur honnête)** : Paris → Tokyo sans redémarrage. Pendant 8 heures, le minuteur range l'usage dans J (son fuseau), alors que les stats ont déjà clos J et jugent J+1 sur une ligne vide. Dans l'autre sens (Paris → New York), l'usage de 18 h à minuit part dans la ligne de J+1, pas encore « aujourd'hui ».
- **Avec un redémarrage du processus** : le nouveau minuteur prend le nouveau fuseau, voit un jour différent avec des écarts cohérents, et fait un « vrai minuit » complet (`usage/UsageTimer.kt:467`). Fuseau + redémarrage = remise à zéro des cumuls, jokers et plafond du défi libre, autant de fois qu'on veut.
- **Hypothèse à vérifier sur le Pixel** : Android remet à jour le fuseau par défaut du processus à `ACTION_TIMEZONE_CHANGED`, donc `LocalDate.now()` change sans redémarrage. C'est le comportement documenté ; le scénario repose dessus.
- **Correctif proposé** : une seule source du jour (le « jour de confiance » du plan), lue par le minuteur, les stats, la clôture, l'XP et les écrans. Le fuseau est lu à chaque avancement, jamais figé. Le jour de confiance ne recule jamais et un jour ne se clôt qu'une fois.

### F3 — Recul d'horloge : les faits du jour sont rangés dans un jour déjà clos (Élevée)

- **Où** : `usage/UsageTimer.kt:254` puis `:266` (l'usage est écrit sous le jour adopté), `stats/StatsRepository.kt:52`, `:60`, `:77` (défis et jokers sous `todayEpoch()`), `home/HomeLogic.kt:135` (verdict figé).
- **Scénario A** : le matin de J, régler la date sur J−1 (jour déjà clos et validé). Utiliser Instagram au-delà de la limite, se débloquer par des défis ou des jokers. Tout est écrit dans la ligne de J−1, dont le verdict ne bouge pas. Le soir, remettre l'heure : la ligne de J est vide. J est validé à minuit (+30), la série continue, la semaine aussi. `XpClock` a bien refusé l'XP **pendant** le recul, mais il ne protège que l'instant du crédit, pas le rangement des données.
- **Scénario B** : reculer sur un jour passé **sans ligne** (après le jour de départ), ouvrir une appli une seconde, remettre l'heure. La ligne créée est close et validée au retour ; `catchUp` (`xp/XpEngine.kt:141-153`) crédite +30 pour ce jour, et un « pas de données » d'une ancienne semaine peut devenir le 5ᵉ jour validé qui déclenche +75 (les semaines passées sont réévaluées à chaque passage, `:157-171`).
- **Scénario C** : la ligne créée 300 jours en arrière devient le premier jour de stats (`home/HomeLogic.kt:73`). Avec F4, la série **affichée** remonte jusqu'au dernier jour raté, et le record, qui ne fait que monter, est sauvegardé (`ui/screen/HomeScreen.kt:196`). Les badges sont épargnés par le filtre du jour de départ (`xp/XpEngine.kt:188`).
- **Correctif proposé** : tant que l'horloge est incohérente, tout s'écrit sous le jour de confiance. Aucune écriture dans un jour antérieur au jour de confiance. En complément, un verdict figé ne peut évoluer que vers « raté ».

### F4 — Un jour sans mesure valide la série (Élevée)

- **Où** : `home/HomeLogic.kt:134` (`?: return true`), même règle dans `progress/ProgressSources.kt:118`. L'objectif de la semaine, lui, traite ces jours comme « pas de données » (`progress/WeekObjective.kt:197`) : deux règles différentes pour le même jour.
- **Scénario A** : couper le service d'accessibilité avant minuit, le rallumer deux jours plus tard. Aucune ligne pour ces jours : la série prend +2, les badges de série aussi (`xp/XpEngine.kt:186-190`), jusqu'à 1 750 XP pour les quatre paliers. La semaine garde ses +75 si 5 autres jours sont validés.
- **Scénario B** : couper le service chaque jour le temps d'utiliser Instagram, puis le rallumer. La ligne existe, avec peu d'usage : jour validé, +30, série, semaine. `ProtectionMonitor` compte les coupures (`service/ProtectionMonitor.kt:57`) mais rien ne les relie au verdict du jour.
- **Correctif proposé** : une seule règle pour la série et la semaine. Noter dans la ligne du jour que la protection a été coupée (durée ou simple drapeau). Reste à décider ce qu'un tel jour vaut pour la série (question ouverte du plan).

### F5 — Chargement des statistiques : le disque est jeté au lieu d'être fusionné (Élevée, rare)

- **Où** : `stats/StatsRepository.kt:35`. Le commentaire annonce une fusion ; le code garde la mémoire dès qu'elle n'est pas vide et abandonne le disque. La sauvegarde suivante écrase le fichier.
- **Scénario** : le processus redémarre pendant que le téléphone sert (tué par le système, mise à jour). Le service est rebranché et `UsageTracker.mutate` traite les événements avant la fin du chargement (`usage/UsageTracker.kt:311`, seuls la clôture et la sauvegarde attendent `loaded`). Deux événements suffisent pour qu'un temps d'écran soit ajouté en mémoire (`:316` puis `stats/StatsRepository.kt:44`) avant la lecture du disque, qui passe après trois autres lectures (`usage/UsageTracker.kt:95-97`).
- **Résultat** : 400 jours d'historique perdus. Série à 1, record calculé perdu (le record sauvegardé reste), objectif de la semaine sans données, graphiques vides. L'XP n'est pas touchée (journal séparé).
- **Correctif proposé** : fusionner jour par jour (disque + ce qui a été compté pendant le chargement), ou ne rien compter tant que le disque n'est pas lu. Test : ajout avant chargement, puis chargement.

### F6 — Badge de série : éligibilité vérifiée seulement aujourd'hui (Moyenne)

- **Où** : `xp/XpEngine.kt:186-190` (`eligibleNow` seul), alors que le jour validé exige `frozen.hasEligibleApp` (`:148`).
- **Scénario** : surveiller une seule appli non éligible pendant 29 jours (série 29, aucune XP de jour). Le 30ᵉ jour, ajouter Instagram : l'ajout est immédiat, `eligibleNow` devient vrai, Série I et II tombent ensemble (+250 XP).
- **Correctif proposé** : la série des badges ne compte que les jours clos dont une appli éligible était surveillée ; aujourd'hui exige `eligibleNow`.

### F7 — Appli éligible ajoutée en fin de journée (Moyenne)

- **Où** : `usage/UsageTracker.kt:141` (les applis éligibles du jour sont celles surveillées **à la clôture**), `settings/AppSettings.kt:109-113` (ajout immédiat, retrait à minuit).
- **Scénario** : Instagram non surveillé toute la journée. À 23 h 58, l'ajouter. À minuit, J est figé avec une appli éligible et validé : +30. Demander son retrait : il s'applique au minuit suivant, mais on peut le rajouter à 23 h 58 chaque soir. La limite la plus haute possible (120 min) contraint moins que cette boucle.
- **Correctif proposé** : n'est éligible pour le jour qu'une appli présente dans les limites de début de journée (`DayLimitsRepository.startFor`).

### F8 — Minuit pendant un défi de blocage (Moyenne)

- **Où** : `block/BlockActivity.kt:77-87`, `usage/UsageTracker.kt:217-226` (`addChallenge` à `:220` date le défi au moment de la réussite).
- **Scénario** : bloqué à 23 h 58, défi lancé, dernière pompe à 00 h 01. Minuit a déjà levé le blocage ; le défi est pourtant compté sur J+1 (`DayFailure.BlockChallenges`), qui est raté dès sa première minute, et la difficulté progressive de J+1 part à +5 pompes. Si J+1 est un lundi, la semaine est manquée d'entrée.
- **Défi libre** : le gain est bien plafonné sur J+1, mais le cumul de J+1 est à 0, donc `applyFreeCredit` retire 0 (`usage/UsageTimer.kt:369-376`) alors que les minutes sont décomptées du plafond.
- **Correctif proposé** : mémoriser le jour de début du défi. Si le jour a changé à la réussite et que l'appli n'est plus bloquée : pompes et XP comptées, mais pas de « défi de blocage » sur le nouveau jour. Défi libre : ne décompter du plafond que le temps réellement retiré.

### F9 — Le temps gagné au défi libre n'entre pas dans la validation du jour (Moyenne)

- **Où** : `home/HomeLogic.kt:152` compare le temps **brut** de la ligne (`perApp`) à la limite ; le blocage, lui, utilise le cumul diminué du temps gagné (`usage/UsageTimer.kt:369-376`).
- **Scénario** : limite 15 min. 30 pompes en défi libre, +20 min. 25 min d'Instagram dans la journée : jamais bloqué, aucun défi de blocage, aucun joker. La ligne dit 25 ≥ 15 : jour raté, série cassée. `DESIGN.md:113` dit pourtant qu'un défi libre ne casse pas la série.
- **Correctif proposé** : enregistrer le temps gagné appliqué par appli et par jour, et juger `usage − temps gagné` contre la limite. À confirmer par Damien avant tout code (question ouverte du plan).

### F10 — XP publiée avant d'être écrite (Moyenne)

- **Où** : `xp/XpRepository.kt:261` (état publié) puis `:270-273` (écriture Room lancée en arrière-plan). La règle du projet (« écrit avant publié ») est tenue pour `level_seen` et la dernière XP vue, pas pour le journal lui-même.
- **Scénario** : défi réussi, écran de fin et montée de niveau affichés, processus tué avant l'insertion. Au redémarrage, l'XP est plus basse que celle déjà montrée (et déjà marquée « vue »). Le défi est dans les stats, mais rien ne le recrédite : la reconstruction n'est jamais appelée.
- **À noter** : une erreur d'écriture Room dans cette coroutine n'est pas rattrapée (portée sans gestionnaire) : l'appli plante et l'entrée est perdue.
- **Correctif proposé** : écrire puis publier pour les crédits de défi (fonction suspendue attendue), et au chargement rejouer les défis du jour présents dans les stats et absents du journal (mêmes clés).

### F11 — Le jour de l'XP suit le fuseau (Faible)

- **Où** : `usage/UsageTracker.kt:150`, `xp/XpEngine.kt:124-131` et `:150`.
- **Scénario** : passer sur un fuseau où la date est encore J−1 (possible à certaines heures), faire 10 pompes : `day_goal:<J−1>` +20, puis `day_complete:<J−1>` +20 au retour si J−1 était validé. Même effet dans les 10 minutes après minuit avec un recul toléré par `XpClock` (`xp/XpClock.kt:14`). Le plafond de 250 tient par date, mais le quota non utilisé de la veille (ou celui du lendemain) devient accessible.
- **Correctif proposé** : traité par la source unique du jour (F2) ; le jour de confiance ne recule jamais.

### F12 — Reconstruction : dégressif sur un journal vide (Faible, dormant)

- **Où** : `xp/XpRebuild.kt:18` et `:27`. La vue de départ est vide : le montant d'un défi manquant est calculé sans les défis du même jour déjà crédités dans le journal vivant.
- **Scénario** : deux défis de 50 pompes le même jour ; le premier a été perdu (F10), le second crédité à plein tarif (100). La reconstruction recrée le premier à plein tarif (100) : 200 XP au lieu de 150.
- **Correctif proposé** : partir du journal vivant et borner chaque ajout par `netCumulativeXp(jour) − déjà crédité(jour)`. À faire avant de brancher la reconstruction.

### F13 — `onClockEvent` n'avance pas le minuteur (Faible)

- **Où** : `usage/UsageTracker.kt:278-282`. Le commentaire dit « force un avancement » ; l'opération ne fait que journaliser. Seul le temps d'écran avance (par `mutate`).
- **Correctif proposé** : appeler `timer.refresh(it)` ; devient le point d'entrée de l'horloge de confiance.

### F14 — Double crédit au choix de l'appli (Faible, à confirmer sur téléphone)

- **Où** : `ui/screen/FreeChallengeFlow.kt:131-135` et `:178`. `credit` n'a aucun garde ; deux appuis dans la même image (deux doigts, deux lignes) appelleraient deux fois `applyFreeCredit`, alors que le plafond n'a compté le gain qu'une fois.
- **Correctif proposé** : garde « déjà crédité » dans `credit`, ou un crédit réservé puis consommé une seule fois côté minuteur.

## 4. Remarques sans gravité

- La série compte aujourd'hui avant sa clôture (`home/HomeLogic.kt:71-81`) : Série I tombe à 00 h 00 du 7ᵉ jour et reste acquise si ce jour est raté ensuite. Choix assumé dans `PLAN_parcours.md` (« la série courante atteint le seuil ») ; à revoir avec le plan si les jours sautés ne doivent rien donner.
- Le repère de `XpClock` est réécrit dans le DataStore à chaque évaluation (`xp/XpRepository.kt:251-255`) : sans risque, mais une écriture par appel.
- La clôture juge le jour avant que le minuteur n'y ajoute le temps compris entre le dernier point et minuit (`usage/UsageTracker.kt:310-311`) : au plus une seconde pendant le comptage.
- Sauvegarde Android active avec des règles vides (`AndroidManifest.xml:29-31`) : une restauration sur un autre téléphone ramène un journal plus ancien et des repères d'horloge d'un autre appareil. Cas repris dans le plan.
