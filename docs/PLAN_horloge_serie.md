# Plan — Horloge de confiance et série (11/11/2026)

Plan seulement, aucun code. À valider par Damien avant la phase 0. Constats de départ : `docs/AUDIT_xp_serie.md` (F1 à F14).

## 1. Décisions déjà prises

1. **Horloge qui avance** : on compare l'écart de l'heure du téléphone au temps réellement écoulé (`elapsedRealtime`). Un saut en avant ne donne ni XP ni série pour les jours sautés, tant que l'heure n'est pas redevenue cohérente. L'XP déjà acquise ne baisse jamais.
2. **L'écran total ne compte pas pour la série.**
3. **Pas de joker de série.** La Réparation de série (chantier séparé) couvrira ce besoin.

## 2. Ce que l'audit change au périmètre

- Le garde actuel compare au **dernier point vu** et adopte le faux jour : il se contourne dans les deux sens (F1). La décision 1 doit donc reposer sur une **ancre** qui ne bouge pas tant que l'horloge est incohérente, pas sur une retouche de `isRealDayChange`.
- Un changement de **fuseau** ne modifie pas l'heure epoch : la comparaison à `elapsedRealtime` ne le voit pas (F2). Il faut une règle à part.
- Il existe deux sources du jour (`UsageTimer.dayEpoch` et `LocalDate.now()`). Tant qu'elles coexistent, corriger l'une laisse l'autre ouverte (F2, F3, F11).

Le chantier corrige F1, F2, F3, F11, F13. Les autres failles sont listées au §9 (hors périmètre, à planifier).

## 3. Principe

Un module pur, `time/TrustedClock` (aucun Android, horloges passées en paramètre), **seule source de l'heure et du jour** pour le minuteur, le temps d'écran, les statistiques, la clôture des jours, les limites du jour, l'XP et les écrans.

**Ancre** (sauvegardée) : heure murale, `elapsedRealtime`, numéro de démarrage du téléphone (`Settings.Global.BOOT_COUNT`), fuseau, jour de confiance.

**Règles**

- R1. Même démarrage : `heure attendue = ancre murale + (elapsed − ancre elapsed)`. Si l'heure du téléphone s'en écarte de moins que la tolérance, l'horloge est **cohérente** et l'ancre avance à ce point.
- R2. Sinon l'horloge est **incohérente** : l'ancre ne bouge pas, et l'heure de confiance est l'heure attendue. Le téléphone peut afficher n'importe quoi, le jour de confiance continue de changer au vrai minuit (cumuls, jokers, plafond du défi libre, assouplissements, clôture). Rien n'est sauté, rien n'est gagné.
- R3. L'heure du téléphone revient dans la tolérance : cohérente à nouveau, sans trace.
- R4. Écart **stable** pendant une durée H de temps réel (l'utilisateur a vraiment corrigé son heure) : on réancre sur l'heure du téléphone. En avant : les jours enjambés sont des **jours sautés** (ni XP, ni série, ni semaine). En arrière : le jour de confiance ne recule pas, il attend que la date le rattrape.
- R5. **Le jour de confiance ne recule jamais** et un jour n'est clos qu'une fois. Toute écriture de statistiques se fait sous le jour de confiance : plus aucune écriture dans un jour passé.
- R6. Fuseau : lu à chaque avancement (jamais figé). La date locale du nouveau fuseau est adoptée si elle est en avant, ignorée si elle est en arrière (R5). Le gain total d'un aller-retour de fuseau est borné à un décalage du début de journée.
- R7. L'XP est créditée avec l'heure et le jour de confiance. `XpClock` (repère du plus récent instant vu) est remplacé par l'ancre ; à la migration, le repère existant devient la première ancre.

## 4. État d'un jour

Aujourd'hui une ligne de stats est « validée » ou non. Il faut un troisième état : **sauté**. Un jour sauté ne rapporte pas `day_valid`, ne compte pas dans la série, et vaut « pas de données » pour l'objectif de la semaine. Ce qu'il fait à la série (la casse ou la laisse en l'état) est la question Q1.

Stockage : un champ ajouté **en fin de ligne** des stats (le champ `frozen` est découpé avec une limite de 5, on ne peut pas l'allonger sans casser les anciennes lignes). Décodage compatible avec les lignes existantes, test d'aller-retour.

## 5. Cas limites

| Cas | Ce qui se passe aujourd'hui | Comportement visé |
|---|---|---|
| Saut en avant d'un jour ou plus, sans redémarrage | jour clos en avance, +30 (limite connue) | R2 : rien ne change avant le vrai minuit |
| Heure réglée sur 23 h 59 du même jour | remise à zéro une minute plus tard (F1) | R2 : aucune remise à zéro |
| Recul puis minuit « naturel » | remise à zéro complète (F1) | R2 : aucune remise à zéro |
| Recul d'un jour, usage, retour | usage rangé dans la veille (F3) | R5 : usage rangé dans le jour de confiance |
| Petite correction réseau (quelques secondes) | tolérée | tolérée (R1) |
| Dérive lente par petits sauts répétés sous la tolérance | non traitée | budget d'écart cumulé par 24 h réelles (valeur : Q3) |
| **Redémarrage du téléphone** | tout changement de jour est accepté | `elapsedRealtime` repart de zéro : la comparaison est impossible. Heure avant l'ancre : incohérente. Heure après l'ancre : voir Q2 |
| Téléphone éteint plusieurs jours | jours sans ligne, validés pour la série (F4) | jours sans mesure : dépend de Q4 |
| **Appli tuée**, même démarrage | repère relu, comparaison au dernier point | ancre relue, R1 s'applique sur toute la durée d'absence (plus solide qu'aujourd'hui) |
| Appli tuée pendant un saut | le faux jour a pu être sauvegardé | l'ancre sauvegardée est toujours la dernière cohérente |
| **Changement de fuseau** vers l'est (date en avance) | jour clos en avance et figé validé (F2) | R6 : adopté une fois, jamais rejoué |
| Changement de fuseau vers l'ouest (date en arrière) | deux « aujourd'hui » pendant des heures | R5 : le jour de confiance dure plus longtemps, les cumuls ne repartent pas |
| Fuseau + redémarrage du processus | remise à zéro complète (F2) | même règle que sans redémarrage (le fuseau est dans l'ancre) |
| **Heure d'été** | aucun effet | aucun effet (l'heure epoch ne saute pas) ; test de non-régression sur les deux bascules |
| Minuit pendant un saut incohérent | minuit accepté ou non selon le dernier point | minuit de confiance seulement |
| Horloge du téléphone fausse au démarrage (1970, pile vide) | usage rangé en 1970, XP bloquée | incohérente (avant l'ancre) : jour de confiance conservé |
| Saut de plus de 400 jours en avant | l'historique est purgé (`StatsData.purge`) | la purge utilise le jour de confiance |
| Restauration d'une sauvegarde sur un autre téléphone | ancre d'un autre appareil | numéro de démarrage inconnu : traité comme un redémarrage |
| Première installation | pas d'ancre | ancre = premier point vu |

## 6. Tests prévus

Tous en JVM, purs, avec une horloge murale, un `elapsedRealtime`, un numéro de démarrage et un fuseau factices. Aucune capture (pas d'écran modifié avant la phase 4).

- `TrustedClockTest` : R1 à R6, un test par ligne du tableau du §5 ; tolérance aux bornes ; ancre sauvegardée puis relue ; dérive lente.
- `UsageTimerTest`, `ClockEmergencyTest`, `FreeCreditTest`, `ScreenTimeTrackerTest` : les scénarios F1 (recul puis minuit, 23 h 59 le même jour) ajoutés aux tests existants, qui ne vérifient aujourd'hui que l'instant du saut.
- `StatsDataTest` : nouveau champ (aller-retour, anciennes lignes), aucune écriture sous un jour passé, purge au jour de confiance.
- `XpAntiCheatTest`, `XpEngineTest` : jour sauté sans `day_valid`, sans série, « pas de données » pour la semaine ; XP acquise intacte après un saut puis un retour ; migration du repère `XpClock`.
- `HomeLogicTest`, `WeekObjectiveTest`, `StreakDayTest` : série et semaine avec jours sautés ; **test qui verrouille la décision 2** (un temps d'écran total au-delà de la limite indicative ne change ni `dayValid` ni la série).
- Test de non-régression : aucun appel à `LocalDate.now()` ni à `System.currentTimeMillis()` dans la logique de jour hors du module (test de source, comme les tests de règles existants).
- Suite complète par `/suite-tests` à chaque arrêt.

Sur le téléphone (phase 4, Damien fait les réglages d'heure à la main dans les Réglages Android ; aucune commande adb sur l'heure) : saut en avant, recul puis minuit, changement de fuseau, redémarrage.

## 7. Phases

Chaque phase finit par un **ARRÊT** avec un tableau « scénario / attendu / obtenu » (ce chantier n'a pas de mesures visuelles avant la phase 4).

- **Phase 0 — Reproduire.** Tests rouges pour F1, F2, F3 sur le code actuel (ils échouent : c'est la preuve). Vérifier dans la documentation Android : `BOOT_COUNT`, mise à jour du fuseau par défaut dans un processus vivant, `SystemClock.currentNetworkTimeClock()` (API 33, pour Q2). **ARRÊT** : tests rouges, réponses aux questions ouvertes.
- **Phase 1 — Module pur.** `TrustedClock` et ses tests, branché nulle part. **ARRÊT.**
- **Phase 2 — Minuteur, temps d'écran, statistiques.** Le minuteur et le temps d'écran prennent le jour du module (suppression des deux `isRealDayChange`), l'ancre remplace `lastWallMs` / `lastElapsedMs` dans la sauvegarde, `StatsRepository` et `DayLimitsRepository` n'appellent plus `todayEpoch()`, `onClockEvent` déclenche un avancement (F13). **ARRÊT** : tests de F1, F2, F3 verts.
- **Phase 3 — XP et série.** État « sauté » dans les stats, `catchUp`, série et semaine le respectent, `XpClock` remplacé (R7), test de la décision 2. **ARRÊT.**
- **Phase 4 — Écrans et téléphone.** État de l'horloge dans le panneau développeur (cohérente, incohérente depuis…, ancre) ; indication à l'utilisateur selon Q6 ; `/valider-telephone`. **ARRÊT** : captures ×1,3 si un écran a changé, scénarios rejoués sur le Pixel.

Mise à jour de `DESIGN.md` (règle « un seul jour, celui de l'horloge de confiance ») en phase 3.

## 8. Risques

- Le jour est lu à beaucoup d'endroits (une vingtaine d'appels à `todayEpoch()`, dont les écrans et le panneau développeur). La phase 2 est la plus large ; le test de source évite d'en oublier.
- Un utilisateur dont l'heure est réellement fausse reste « incohérent » pendant H : pendant ce temps, l'appli affiche des jours qui ne sont pas ceux du téléphone. D'où Q6.
- Migration : l'ancre naît au premier lancement de la nouvelle version, avec l'heure du moment. Si elle est fausse à cet instant, R4 la corrige après H.

## 9. Hors périmètre, à planifier

Par ordre de priorité proposé : **F5** (perte de l'historique au chargement, correctif court, à faire avant ce chantier), **F4** (jours sans mesure), **F10** (XP écrite avant d'être publiée), **F8** (minuit pendant un défi), **F9** (temps gagné et validation du jour), **F6** et **F7** (éligibilité), **F12** (avant de brancher la reconstruction), **F14**.

## 10. Questions ouvertes

- **Q1. Un jour sauté casse-t-il la série ?** Proposition : non, il ne compte pas et ne casse pas (comme « pas de données » dans la semaine). Avec R2, un saut sans redémarrage ne saute plus aucun jour ; il ne reste que les réancrages (R4) et les redémarrages non confirmés (Q2).
- **Q2. Après un redémarrage, à quoi se fier ?** Sans `elapsedRealtime`, un saut en avant suivi d'un redémarrage est indiscernable d'un téléphone resté éteint. Options : (a) accepter l'heure du téléphone, comme aujourd'hui (la faille reste) ; (b) attendre l'heure réseau (`currentNetworkTimeClock`, API 33 et plus) et garder les jours « à confirmer » d'ici là : ni XP ni série tant que non confirmés, crédités ensuite ; (c) se fier à « Heure automatique » activée. Proposition : (b), avec (c) en repli sous API 33. Les remises à zéro du blocage restent accordées tout de suite dans les trois cas, pour ne jamais enfermer quelqu'un.
- **Q3. Tolérance et durée H.** Aujourd'hui 2 min côté minuteur et 10 min côté XP. Proposition : une seule tolérance de 2 min, un budget d'écart cumulé de 5 min par 24 h, H = 24 h.
- **Q4. Jours sans mesure (F4).** Hors périmètre, mais la règle touche le même champ des stats : veux-tu la décider ici (un jour sans mesure vaut « sauté ») ou dans un chantier à part ?
- **Q5. Recul durable de l'heure (R4 en arrière).** Le jour de confiance attend que la date le rattrape : les cumuls ne repartent pas pendant ce temps. Acceptable, ou faut-il une sortie (par exemple l'heure réseau) ?
- **Q6. Que voit l'utilisateur quand l'horloge est incohérente ?** Rien (le plus simple), ou une ligne discrète sur l'Accueil du type « Heure du téléphone modifiée : la journée suit l'heure réelle » ? Proposition : rien sur l'Accueil, l'état dans le panneau développeur, et on réévalue après la validation sur téléphone.
- **Q7. Série du jour en cours.** La série compte aujourd'hui avant sa clôture ; un badge de série peut donc tomber à 00 h 00. On garde, ou les badges de série n'utilisent que des jours clos ?
