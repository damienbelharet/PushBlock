# Plan — Phase 4 : écran de montée de niveau

Branche ui-5c. Pas de commit. **Aucun code avant ta validation de ce plan.** Ce plan remplace le §6 de `PLAN_parcours.md` (le cadeau animé et la ligne récompense disparaissent : aucune récompense affichée pour l'instant).
Mêmes interdits que les plans précédents : pas de `font_scale` / `wm density` / `wm size`, pas d'écriture des réglages d'accessibilité par adb, pas d'appops, pas de `force-stop` / kill de PushBlock, pas de `uiautomator dump`, jamais BACK ni HOME, pas de commit. Avant chaque tap adb : `dumpsys window | grep mCurrentFocus` doit montrer `com.pushblock.app.debug`, sinon je m'arrête. Si l'accessibilité se coupe : « réactive l'accessibilité ». Aucune mesure à l'œil : scripts dans `docs/ref/tools/`.

## État

- [x] Lecture : `PROJECT_STATE.md`, `PLAN_parcours.md`, `SPEC_mouvement_levelup.md`, code de `maquette_levelup.dc.html` (qui fait foi), code existant (`Motion.kt`, `Ranks.kt`, `RankShapes.kt`, `MainActivity.kt`, `MainShell.kt`, `XpRepository.kt`, `XpRebuild.kt`, `ArenaSeenRepository.kt`, `UsageDebugPanel.kt`, `BlockActivity.kt`, `LevelBadgeTest.kt`)
- [x] Ce plan — **validé le 01/11/2026**, Q1 à Q7 = oui ; le code de la maquette fait foi sur la spec (`SPEC_mouvement_levelup.md` corrigée) ; précisions ×2,0 : titre sur UNE ligne qui rétrécit (largeur − 24 dp de chaque côté), chiffre = règle du badge de l'Accueil (plafond relatif, encre réelle, marge ≥ 6 %, couronne du niveau 50 comprise), texte de rang sur plusieurs lignes, le bouton ne le recouvre jamais (le bloc du badge remonte)
- [x] Phase A — jetons `PbMotion`, DESIGN.md, chronologie pure + tests (aucun écran) — **faite** (bilan §10)
- [x] Phase B — écran `LevelUpScreen`, captures ×1,0 / 1,3 / 1,5 / 2,0, script de mesure, tableau Spec / PushBlock / écart — **faite, 695 tests au vert, en attente de validation** (bilan §11)
- [ ] Phase C — déclenchement (dernier niveau vu, moment d'affichage), haptique, TalkBack, panneau développeur, installation, validation téléphone ×1,3, **vidéos** (voir ci-dessous)
  - Vidéos (ajouté le 01/11/2026) : enregistrement d'écran `adb shell screenrecord` des scénarios **9 → 10** et **1 → 50** sur le téléphone à ×1,3, déposés dans `docs/ref/levelup/captures/` (`video_9to10_x1_3.mp4`, `video_1to50_x1_3.mp4`, rapatriés par `adb pull`, puis fichier supprimé du téléphone). `screenrecord` est limité à 180 s par défaut : 1 → 50 dure environ 7 s. Mêmes interdits que le reste de la phase (`mCurrentFocus` vérifié avant chaque tap, pas de force-stop, pas de BACK / HOME, pas de réglage d'accessibilité) ; l'enregistrement est lancé avant le tap sur le bouton du panneau développeur et arrêté après « Continuer ».
  - Garantie « dernier niveau vu » (ajouté le 01/11/2026) : toute écriture de `LevelSeenRepository` est suspend et attendue (écrite, puis seulement alors publiée) ; `rebuildFromHistory` et `debugReset` l'attendent avant de publier l'XP ; l'hôte écrit l'état final et « Continuer » dans une coroutine `NonCancellable` et ne ferme l'écran qu'une fois « vu » écrit.

`adb devices` est **vide** à l'instant : je te demanderai de brancher le téléphone au début de la phase C.

## 1. Ce que j'ai trouvé (et qui change le plan)

1. **La maquette ne s'ouvre pas** (`support.js` absent) : pas de capture de référence de l'animation. Les références mesurables sont donc **les valeurs de la spec/du code de la maquette**, pas des pixels. Les captures Liftoff 03–05 ne servent que de comparaison visuelle (je les rouvre en phase B).
2. **`Motion.kt` existe déjà** (`LocalMotionEnabled`, `MotionSettings`, `EmphasizedDecelerate`, durées d'arènes, tremblement…). `PbMotion` sera un **nouvel objet** `ui/theme/PbMotion.kt` ; je ne migre pas l'existant (c'est le chantier Mouvement), mais `LocalMotionEnabled` est réutilisé tel quel pour « Supprimer les animations ».
3. **Le code de la maquette diffère de la spec écrite sur 3 points** (le code fait foi, sauf avis contraire) :
   - `Pop` : la spec dit `(0.3, 1.6, 0.5, 1)`, mais le titre et l'entrée de la nouvelle forme utilisent `(0.3, 1.5, 0.5, 1)`. Je crée `Pop` (1,6) et `PopSoft` (1,5) et j'utilise `PopSoft` là où la maquette l'utilise.
   - Chevrons : la piste fait 200 % de l'écran (896 dp) et se décale de 50 % (448 dp) par cycle de 1,4 s, mais 448 n'est pas un multiple du pas de 40 dp (30 + 10) : **le motif saute à chaque cycle** dans la maquette. Je garde la vitesse (448 dp / 1,4 s = 320 dp/s), la taille (30 × 26 dp) et l'écart (10 dp) mais le défilement est **sans coupure** (décalage modulo le pas de 40 dp, ou 160 dp pour le prisme à 4 couleurs). Écart assumé.
   - Les durées de la table « jetons » de la spec (Fondu 200–220, Pop 420–520…) sont des plages ; je prends **la valeur exacte du code** à chaque usage (200 pour le titre, 220 pour le voile, 420 le titre, 480 le badge, 520 le pop de déverrouillage, etc.).
4. **Pixel 8 Pro = 448 × 997 dp** (1344 × 2992 px à 3 px/dp) : la maquette (frame 448 × 997) tombe pile sur le téléphone, donc **les positions de la spec se mesurent telles quelles** sur nos captures de 448 × 997 dp.
5. **Rien ne rend le déclenchement sûr aujourd'hui** : `ArenaSeenRepository` / `BadgeSeenRepository` (même schéma : ensemble persisté + réconciliation au premier lancement) donnent le modèle à suivre pour « dernier niveau vu ». `XpRebuild` n'est appelé nulle part : il faut un point d'entrée qui prévienne l'écran (§4).
6. **Risques de mise en page à grande police** (calculés, à confirmer par mesure) : « LEVEL UP ! » à 46 sp × 2,0 ≈ 700 dp de large pour 448 dp d'écran ; le chiffre à 66 sp × 2,0 déborde de la forme de 200 dp. Règles prévues au §3.4.

## 2. Jetons de mouvement — `PbMotion` (`ui/theme/PbMotion.kt`)

Objet unique, pur Compose-animation (pas de Android), pensé pour le futur chantier Mouvement.

| Jeton | Définition | Usage |
|---|---|---|
| `Pop` | `CubicBezierEasing(0.3, 1.6, 0.5, 1)` | apparitions, rebonds (chiffre, pop de déverrouillage) |
| `PopSoft` | `CubicBezierEasing(0.3, 1.5, 0.5, 1)` | titre, entrée de la nouvelle forme (valeur du code de la maquette) |
| `Glide` | `CubicBezierEasing(0.2, 0.8, 0.2, 1)` | déplacements (titre qui monte) |
| `In` | `CubicBezierEasing(0.42, 0, 1, 1)` (ease-in CSS) | sorties (ancienne forme) |
| `Out` | `CubicBezierEasing(0, 0, 0.58, 1)` (ease-out CSS) | anneaux, cadenas qui s'envole |
| `Linear` | `LinearEasing` | défilement continu |

Durées nommées (ms), une constante par valeur **du code** : `Fade` 200 (titre, bouton opacité 300 séparé) / `Scrim` 220 / `PopTitle` 420 / `PopBadge` 480 / `PopUnlock` 520 / `Bounce` 380 / `Exit` 360 / `Ring` 900 (entrée) et 700 (éclair) / `Color` 300 (le halo : 400 dans le code) / `RankText` 420 / `Cta` 300 / `Shake` 420 / `LockGone` 420 / `ShapeFade` 450. Documentées dans `docs/DESIGN.md` (nouvelle section « Mouvement — jetons »). Test : chaque courbe vaut 0 en 0, 1 en 1 ; `Pop` et `PopSoft` dépassent 1 (rebond) ; `Linear` est linéaire.

## 3. Écran

### 3.1 Architecture : tout est une fonction du temps (clé de la testabilité)

- **`levelup/LevelUpTimeline.kt` (pur, sans Compose)** : à partir de `(from, to)` produit la liste des **pas** (niveau, rang affiché, couleur, pas de rang ou non, instant de début) et l'instant de fin / du bouton, en reprenant **littéralement** l'algorithme `play()` de la maquette : démarrage à 1 450 ms ; pas normal = 620 ms ; « rapide » si `to − from > 3` (70 ms entre deux niveaux sauf avant le dernier) ; changement de rang animé **seulement si c'est le rang final** (2 000 ms inséré), les rangs intermédiaires changent d'un coup ; bouton à `fin + 150`.
- **`levelup/LevelUpFrame.kt` (pur)** : `frameAt(timeline, tMs) → LevelUpFrame` (opacités, échelles, rotations, positions en dp, couleurs, niveau et rang affichés, cadenas, rang-texte, bouton, décalage des chevrons…). Chaque animation CSS devient un segment `tween` évalué avec les jetons `PbMotion` ; les boucles (chevrons 1,4 s, tremblement du cadenas 420 ms) sont des fonctions de `t`.
- **`ui/screen/LevelUpScreen.kt`** : un composable sans état propre qui dessine `LevelUpFrame` ; une horloge unique (`withFrameNanos`) fait avancer `t`. Un appui, ou « Supprimer les animations », met `t` à la fin. **Conséquence : « horloge de test en pause à t = 60, 800, 1 450, +380, +1 150, +1 650 » = appeler `frameAt(t)` ; déterministe, sans `Thread.sleep`.** Un test d'intégration avec `mainClock.autoAdvance = false` vérifie que l'horloge réelle donne le même cadre que `frameAt`.

### 3.2 Contenu (valeurs du code de la maquette ; vraies formes du Parcours)

- Voile `rgba(8,8,9,0.82)` par-dessus l'écran en cours (pas de page séparée), consomme les appuis.
- « LEVEL UP ! » : 46 sp, graisse 850, interlettrage 0,16 em, blanc, « UP » couleur du rang (prisme pour Gigachad). t = 60 : centré à 44 % de la hauteur, échelle 0,5 → 1 (`PopSoft` 420 ms) + opacité (200 ms) ; t = 800 : monte à 150 dp du haut, échelle 0,92 (`Glide` 420 ms).
- Chevrons : deux bandes de 26 dp (y = 98 et 226 dp), opacité 0 → 0,55 (300 ms) à t = 800, couleur du rang (alternance des 4 couleurs pour Gigachad), haut → droite, bas → gauche ; polygones `0,0 15,0 28,13 15,26 0,26 13,13` (et leur miroir) dessinés en Canvas.
- Badge : **`RankBadge` / `RankShapes.of(rank)` existants** (pas les chemins redessinés de la maquette), 200 dp, haut à 300 dp, échelle 0 → 1 (`Pop`, 480 ms), anneau d'entrée 0,8 → 1,7 / 0,9 → 0 (`Out`, 900 ms, trait 3 dp), halo radial Ø ≈ 340 dp (alpha 0,28 au centre → 0 à 62 %). Chiffre 66 sp (54 sp à 3 chiffres ou dans la couronne, plus bas dans la couronne : `RankShapes.numberCenter`), couleur #141617.
- Niveaux : à t = 1 450 puis tous les 620 ms (70 ms en mode rapide) : le chiffre change + rebond 1 → 1,28 → 1 (`Pop`, 380 ms) + haptique.
- Changement de rang (2 000 ms) : exactement la table de la spec (ancienne forme −30° / échelle 0,3 / opacité 0 en 360 ms `In` ; à +380 nouvelle forme verrouillée, atténuée 0,35, halo 0,08, chiffre masqué, **cadenas 54 dp** qui tremble ±12° ; à +1 150 cadenas qui s'envole (−30 dp, ×1,6, 20°, opacité → 0, 420 ms), forme → 1 (450 ms) + pop 1 → 1,16 → 1 (520 ms), anneau éclair 700 ms, bascule des couleurs 300 ms, chiffre qui revient ; à +1 650 puce de rareté + nom + phrase, opacité 0 → 1, translation 14 → 0 dp, 420 ms).
- Texte de rang (changement de rang seulement) : haut à 560 dp, écart 12 dp ; puce 15 sp gras, 0,14 em, marges 16 × 8, coins 12, fond couleur du rang à 14 % ; nom 40 sp #E2E2E2 ; phrase 19 sp couleur du rang entre « ». Niveau simple : rien sous le badge. Les textes viennent de `Rank` (`title`, `rarity`, `phrase`) ; la rareté de Gigachad dans la spec est « ULTIME · NIVEAU MAX », alors que `Rank.GIGACHAD.rarity` vaut « ULTIME » : **question Q3**.
- Bouton « Continuer » : 56 dp, pilule, marges 24 dp, 40 dp du bas, 18 sp / 600, texte #131314, couleur du rang (prisme pour Gigachad) ; à `fin + 150`, opacité 0 → 1 + translation 20 → 0 dp (300 ms).
- Appui n'importe où pendant l'animation → état final. Le **geste retour = « Continuer »**. Plusieurs niveaux : l'intro (voile, titre, badge) ne joue qu'une fois, puis le chiffre passe niveau par niveau.

### 3.3 « Supprimer les animations »

`LocalMotionEnabled = false` → `t = fin` dès la première composition : état final, aucun voile qui se fond, chevrons figés à 0,55, bouton visible, aucune boucle (pas de `rememberInfiniteTransition`). Testé : la première composition donne déjà l'état final.

### 3.4 Grandes polices (×1,5 / ×2,0) : règles, et ce que je mesure

- **Titre** : taille = `min(46 sp × échelle, largeur disponible / largeur naturelle)` (mesure par `TextMeasurer`) : le titre ne dépasse jamais l'écran (marge 24 dp de chaque côté), sur une seule ligne.
- **Chiffre dans la forme** : même méthode que le badge de l'Accueil : plafond en fraction de la forme (réutilise l'idée de `LevelBadge`, marge d'encre ≥ 6 % mesurée sur les pixels par test).
- **Texte de rang** : peut passer sur plusieurs lignes (rien n'est coupé, `softWrap`, pas de `maxLines`). Sa pile (haut à 560 dp) et le bouton (haut à 997 − 40 − 56 = 901 dp) ne doivent pas se chevaucher ; badge (300 → 500 dp) et texte de rang (≥ 560) non plus ; titre (haut 150 dp, hauteur ≈ 55 sp × échelle) et badge/halo non plus.
- **Test de non-chevauchement** aux 4 échelles : boîtes réelles lues dans l'arbre sémantique (titre, badge, texte de rang, bouton) → aucune intersection, aucune boîte hors écran ni tronquée (`hasVisualOverflow` faux). Cas les plus durs : Gigachad (phrase la plus longue) et un niveau à 3 chiffres, à ×2,0.
- **Écran plus court que 997 dp** : les positions de la spec sont des décalages depuis le haut (et le bouton est ancré en bas). Si la pile ne tient pas (écran court + grande police), une fonction pure `LevelUpLayout` remonte le texte de rang et réduit les décalages haut **sans chevauchement** ; testée sur 448 × 997 (cas de référence, rien ne bouge) et sur 360 × 740 à ×2,0.

## 4. Déclenchement

### 4.1 Dernier niveau « vu »

- `xp/LevelSeen.kt` (pur) + `xp/LevelSeenRepository.kt` (DataStore « journey », clé `level_seen`, même schéma qu'`ArenaSeenRepository`).
- **Règle** : écran à jouer si `niveau actuel > dernier niveau vu` ; il joue `from = dernier vu → to = niveau actuel`. Si le niveau est **inférieur** au dernier vu (remise à zéro de l'XP en debug), le dernier vu est ramené au niveau actuel (pas d'écran, pas de blocage futur).
- **Premier lancement de cette version** (rien d'enregistré) : dernier vu = niveau actuel, sans écran (comme `ArenaSeen.reconciled`).
- **Mémorisé dès que l'état final est atteint** (fin de l'animation, appui, ou « Continuer » / retour) : fermer l'appli pendant l'animation ne la rejoue pas si on l'a vue jusqu'au bout, et « Continuer » n'a pas à être la seule écriture. **Q4**.
- **XpRebuild** : aucun appelant aujourd'hui. J'ajoute `XpRepository.rebuildFromHistory(...)` (appelle `XpRebuild.fromHistory`, calcule le niveau résultant, **écrit le dernier vu avant de publier l'état**, puis crédite) : aucun écran après une reconstruction, même si elle fait monter le niveau. Test dédié.
- Les montées simulées du panneau développeur n'écrivent jamais rien.

### 4.2 Quand l'afficher (hôte `LevelUpHost` posé à la racine de `MainActivity`, jamais dans `BlockActivity`)

L'écran n'est évalué qu'à des **instants d'entrée sur l'Accueil**, pas à chaque changement d'XP (un crédit de minuit pendant que l'appli est ouverte ne déclenche rien tout seul) :
1. `Screen.HOME` redevient l'écran courant (après `CHALLENGE`, l'écran de fin compris, `BADGES`, `GOAL_DETAIL`…) : **défi libre ou défi de blocage lancé depuis PushBlock → retour sur l'Accueil après l'écran de fin** ;
2. `MainActivity` revient au premier plan (`onResume`) avec `Screen.HOME` : **défi de blocage fait depuis une appli bloquée, ou XP créditée à minuit → prochaine ouverture** ; `BlockActivity` ne contient aucun hôte, donc jamais entre le défi et le retour à l'appli bloquée ;
3. premier affichage après le démarrage du processus, une fois `XpState.ready`.

Jamais pendant `Screen.CHALLENGE`, `PERMISSIONS` (onboarding) ni les écrans développeur. L'écran s'affiche par-dessus l'onglet en cours de la coque (l'Accueil le plus souvent). L'arrière-plan est masqué à TalkBack tant que l'écran est visible.

## 5. Haptique, TalkBack, panneau développeur

- **Haptique** : interface injectable `LevelUpHaptics` (vraie implémentation sur `LocalHapticFeedback` : léger = `ContextClick` à chaque niveau, fort = `LongPress` au déverrouillage du rang ; test = enregistreur). En mode rapide (> 3 niveaux, 70 ms entre pas) : pas de vibration par pas intermédiaire (ce serait un bourdonnement), seulement le dernier niveau et le déverrouillage. « Supprimer les animations » : **une seule** vibration légère à l'affichage (forte si changement de rang). **Q5**.
- **TalkBack** : à l'apparition, un nœud d'annonce (région vivante assertive) : « Niveau 10 atteint. Nouveau rang : Athlète, super rare. » ou « Niveau 8 atteint. » (plusieurs niveaux : le niveau final ; « nouveau rang » si le rang final diffère du rang de départ ; la rareté vient de `Rank.spokenRarity`). Le bouton « Continuer » (rôle bouton) reçoit le focus **à la fin** de l'animation (immédiatement si on saute ou sans animations). Formes/chevrons/halo non annoncés. Test de sémantique JVM (texte exact, rôle, focus à la fin, arrière-plan masqué). **La vraie annonce TalkBack se vérifie à la main par toi** (je n'ai pas le droit de toucher aux réglages d'accessibilité).
- **Panneau développeur** (`UsageDebugPanel`, section « Montée de niveau (debug) ») : 6 boutons = scénarios de la maquette — `7 → 8`, `6 → 9`, `9 → 10`, `8 → 11`, `1 → 50`, `49 → 50` — plus un contrôle qui n'est pas dans la maquette mais utile : aucun. Ils appellent `LevelUpController.play(from, to)` (état global lu par l'hôte), **par-dessus l'écran développeur**, sans toucher à l'XP ni au dernier niveau vu.

## 6. Fichiers

Nouveaux : `ui/theme/PbMotion.kt`, `levelup/LevelUpTimeline.kt`, `levelup/LevelUpFrame.kt`, `levelup/LevelUpLayout.kt`, `levelup/LevelUpController.kt`, `levelup/LevelUpSpeech.kt` (annonce TalkBack, pure), `xp/LevelSeen.kt`, `xp/LevelSeenRepository.kt`, `ui/screen/LevelUpScreen.kt`, `ui/screen/LevelUpHost.kt`, `docs/ref/tools/measure_levelup.py`.
Modifiés : `MainActivity.kt` (hôte, déclencheurs), `XpRepository.kt` (`rebuildFromHistory`, ramener le dernier vu après `debugReset`), `UsageDebugPanel.kt`, `docs/DESIGN.md`, `docs/PROJECT_STATE.md`, `docs/PLAN_parcours.md` (renvoi du §6 vers ce plan).
Aucune nouvelle dépendance.

## 7. Vérifications

**Tests JVM** (`./gradlew testDebugUnitTest --max-workers=2`, un seul build à la fois) :
- `PbMotionTest` (courbes, valeurs aux bornes).
- `LevelUpTimelineTest` : 6 scénarios de la maquette → instants exacts (pas à 1 450, 2 070…, rang à t + 380 / 1 150 / 1 650, bouton à fin + 150) ; > 3 niveaux = 70 ms sauf avant le dernier ; rangs intermédiaires instantanés ; seul le rang final animé ; `1 → 50` finit sur Gigachad.
- `LevelUpFrameTest` : valeurs clés aux instants de la spec (t = 60, 800, 1 450 ; rang +380, +1 150, +1 650) ; état final identique quel que soit le scénario de départ ; chevrons sans saut (continuité à la jonction du cycle).
- `LevelSeenTest` : règle `niveau > vu`, remise à zéro, premier lancement, plusieurs montées d'affilée, mémorisation à l'état final, rejeu impossible ; `rebuildFromHistory` sans écran.
- Déclenchement (`LevelUpHostTest`, Compose JVM) : pas d'écran pendant `CHALLENGE`, écran au retour sur HOME, écran à `onResume`, rien sur un changement d'XP sans entrée sur l'Accueil, retour = Continuer.
- `LevelUpHapticsTest` (enregistreur) : léger par niveau, fort au déverrouillage, mode rapide, sans animations.
- `LevelUpA11yTest` : sémantique, annonce, focus.
- `LevelUpReduceMotionTest` : état final dès la première composition ; aucune animation lancée.
- `LevelUpCaptureTest` (Roborazzi, SDK 35, 448 × 997 dp, `Density(…, fontScale)` comme `LevelBadgeTest`) : états finals (7 → 8, 9 → 10, 49 → 50, 119 → 120) ; images clés (t = 60, 800, 1 450) et, pendant 9 → 10, à +380, +1 150, +1 650 (= t 1 830, 2 600, 3 100) ; chacune à ×1,0 / 1,3 / 1,5 / 2,0 dans `docs/ref/levelup/captures/`. Plus le test de non-chevauchement du §3.4 aux 4 échelles.

**Script `docs/ref/tools/measure_levelup.py`** : lit les captures et un JSON de boîtes écrit par le test (positions de mise en page) et produit le tableau **Spec / PushBlock / écart (±5 %)** : position et taille du titre (44 % / 150 dp / échelle 0,92, taille 46 sp mesurée par la hauteur d'encre), bandes de chevrons (y 98 / 226, hauteur 26, chevron 30 × 26), badge (200 dp, haut 300), anneau (trait 3 dp, échelle finale 1,7), halo (Ø ≈ 340, alpha 0,28 au centre, 0 à 62 %), chiffre (66 / 54 sp), cadenas (54 dp), texte de rang (haut 560, écart 12, marges de la puce 16 × 8, coins 12, nom 40 sp, phrase 19 sp), bouton (56 dp, marges 24, bas 40, texte 18 sp). Mesuré à ×1,0 (échelle de la spec) pour le tableau ; les autres échelles ne sont vérifiées que par le test de non-chevauchement. Un écart > 5 % est affiché tel quel avec sa cause.

**Téléphone (phase C, ×1,3 seulement)** : installation, puis boutons du panneau développeur (6 scénarios) ; captures `screencap` ; vérification de `mCurrentFocus` avant chaque tap ; test réel d'un défi (au besoin XP « niveau suivant − 5 » du panneau puis un défi libre de 10 pompes) pour le moment d'affichage.

## 8. Phases (un arrêt avec captures et tableau à chacune)

- **A** : `PbMotion` + DESIGN.md + chronologie et cadre purs + leurs tests. Arrêt avec le compte rendu et les valeurs des 6 scénarios (instants).
- **B** : `LevelUpScreen`, mise en page, règles de grande police, captures aux 4 échelles, script et tableau Spec / PushBlock / écart, test de non-chevauchement. Arrêt (je te montre les images clés).
- **C** : dernier niveau vu, hôte et moments d'affichage, haptique, TalkBack, panneau développeur, `rebuildFromHistory`, installation, validation ×1,3 sur le téléphone, mise à jour de `PROJECT_STATE.md`. Arrêt.

## 10. Bilan de la phase A (01/11/2026)

- Fichiers : `ui/theme/PbMotion.kt`, `levelup/LevelUpTimeline.kt`, `levelup/LevelUpFrame.kt` ; tests `levelup/PbMotionTest`, `LevelUpTimelineTest`, `LevelUpFrameTest` ; `docs/DESIGN.md` (« Mouvement — jetons »), `SPEC_mouvement_levelup.md` corrigée.
- Précisions de lecture du code de la maquette, reportées dans la spec : (1) le titre est positionné par son **bord haut** à 44 % (pas son centre) ; (2) le chiffre et le cadenas sont **dans** le bloc de la forme : l'ancienne forme part avec son chiffre, la nouvelle arrive avec le cadenas ; (3) le chiffre réapparaît au déverrouillage avec un rebond (l'élément est recréé) ; (4) les couleurs d'accent ne basculent qu'à +1 150 ; (5) le dernier pas garde ses 620 ms même en mode rapide ; (6) dans le navigateur seul « UP » se fond vraiment (le CSS ne sait pas animer les dégradés ni les attributs SVG) : PushBlock fond tout sur 300 ms (halo 400 ms) comme la spec l'écrit.
- Instants calculés (test) : 7→8 bouton à 2 220 (fin 2 520) · 6→9 pas 1 450 / 2 070 / 2 690, bouton 3 460 · 9→10 rang de 1 450 à 3 450, bouton 3 600 · 8→11 pas 1 450, rang 2 070–4 070, pas 4 070, bouton 4 840 · 1→50 48 pas à 70 ms puis rang à 4 810, bouton 6 960 · 49→50 rang à 1 450, bouton 3 600.
- **Audit du retour prédictif (demandé pour Q6)** : à refaire en phase C sur le code final, mais la situation de départ est la suivante. `enableOnBackInvokedCallback="true"` est dans le manifeste, `targetSdk` 37. Les retours de l'appli passent tous par `BackHandler` (audit de la 2b : `MainActivity.kt:137` parent, `:172` détail Progrès, `MainShell.kt:110` onglets → Accueil, `SettingsScreen.kt:100`, feuilles ; blocage et défi : `BlockActivity.kt:43, :59`, `FreeChallengeFlow.kt:142, 164, 168, 173`). L'écran de montée de niveau n'est **ni un blocage ni un défi** : il vit dans `MainActivity` (jamais dans `BlockActivity`, aucune de ses `BackHandler` n'est touchée) et n'est affiché que quand `Screen.HOME` est l'écran courant. Son `BackHandler` n'est actif que pendant qu'il est affiché ; enregistré après ceux de la coque, il est le plus prioritaire (dernier enregistré = premier appelé) et il appelle « Continuer ». Vérifications prévues en phase C : test Compose (retour pendant l'animation = « Continuer », retour une fois fermé = comportement d'avant : onglet → Accueil), et relecture du `grep` des `BackHandler` / `onBackPressed` / `OnBackInvokedCallback` pour confirmer qu'aucun n'a été ajouté ailleurs.
- Tests : **682 au vert, 0 échec** (29 nouveaux : 6 `PbMotionTest`, 9 `LevelUpTimelineTest`, 14 `LevelUpFrameTest`).

## 11. Bilan de la phase B (01/11/2026)

- **Fichiers** : `ui/screen/LevelUpScreen.kt` (`LevelUpScreen` = horloge + retour = « Continuer » ; `LevelUpContent` = dessin pur d'un instant ; `LevelUpBadge` interne pour les tests), `levelup/LevelUpLayout.kt` (placement), `levelup/LevelUpText.kt` (textes) ; `ui/theme/Type.kt` : `flex()` passe de `private` à `internal` (seule modification d'un fichier existant) ; tests `LevelUpCaptureTest` (7 tests), `LevelUpLayoutTest` (6) ; script `docs/ref/tools/measure_levelup.py`.
- **Captures** (`docs/ref/levelup/captures/`, 52 fichiers, 1344 × 2991 px) : `final_{7to8,9to10,49to50,119to120}_x{1_0,1_3,1_5,2_0}.png` ; images clés à l'horloge figée `kf_7to8_t{60,800,1450}_x*.png` et `kf_9to10_rank+{380,1150,1650}_x*.png` ; **`final_reduit_9to10_x*.png` = « Supprimer les animations »** ; `mesure_*.png` + `mesure_boites.json` (entrées du script) ; `tableau_mesures.txt`, `rapport_encre.txt`. Un fond d'Accueil factice (blocs sombres) est derrière le voile sur les captures « à regarder ».
- **« Supprimer les animations » identique à l'état final normal** : test `reducedMotionFinalIsPixelIdenticalToTheNormalFinal`, **0 pixel de différence** (7→8, 9→10, 49→50, aux 4 échelles) ; les chevrons sont figés à 0 dans l'état final de comparaison (en usage normal ils continuent de défiler, comme dans la maquette).
- **Tableau Spec / PushBlock / écart** (×1,0, 38 lignes) : **0 hors tolérance** ; plus grand écart +4,6 % (trait de l'anneau à l'échelle 1,7 : 5,33 dp contre 5,1, bord anti-crénelé de 1 px sur 5,1 dp). Limites à connaître : les positions et les tailles de police viennent des boîtes de mise en page et des textes (valeurs de code, donc écart nul par construction) ; seuls chevrons, opacité, voile, halo, anneau, puce (taille, marges, rayon) et bouton sont lus sur les PIXELS. Le voile est vérifié à 1 niveau 8 bits près (impossible de faire mieux sur un fond aussi sombre).
- **Grande police** : titre sur une seule ligne qui rétrécit (largeur − 24 dp de chaque côté ; à ×2,0 il passe d'environ 46 sp × 2 à la largeur disponible) ; texte de rang sur plusieurs lignes (à ×2,0 la phrase de Gigachad prend 2 lignes, la puce « ULTIME · NIVEAU MAX » reste sur une) ; test de non-chevauchement aux 4 échelles pour 7→8, 9→10, 49→50, 119→120, 8→11 et 1→50 : titre dans la largeur, titre / bande / badge / texte de rang / bouton disjoints, bouton 56 dp, aucune ligne trop large. Sur l'écran de référence aucun cas n'a besoin que le bloc du badge remonte (la règle existe et est testée dans `LevelUpLayoutTest`, y compris 360 × 740).
- **Chiffre dans la forme** : même règle que l'Accueil (plafond 0,5 × la forme, 0,38 couronne, 0,36 trois chiffres) ; marge d'encre mesurée sur les pixels pour les niveaux 2, 5, 9, 10, 19, 25, 35, 45, 50, 99, 100, 120 aux 4 échelles : **minimum 13,5 %** (exigé : 6 %), couronne du niveau 50 comprise (`rapport_encre.txt`).
- **Constats de fidélité à la maquette (pas des défauts)** : à +1 150 le chiffre réapparaît pendant que le cadenas s'envole, donc les deux se superposent environ 150 ms ; l'anneau « flash » est de l'ancienne couleur à son départ (la couleur ne fond qu'ensuite) ; à +380 la nouvelle forme est à opacité nulle (début de son entrée), d'où une image presque vide.
- **Problèmes rencontrés** : `hasVisualOverflow` est un faux positif dès que le texte est mesuré avec une largeur très grande (titre) ou enveloppante (pile de rang) : les tests vérifient donc une ligne, des bornes dans la largeur disponible, `didOverflowHeight` faux et chaque ligne plus étroite que la pile.
- **Reste pour la phase C** : tout ce qui n'est pas visuel (dernier niveau vu, hôte, moments d'affichage, haptique, annonce et focus TalkBack, masquage de l'arrière-plan, panneau développeur, `rebuildFromHistory`, audit du retour).

## 9. Questions (mon choix par défaut entre parenthèses)

- **Q1.** Chevrons sans coupure à chaque cycle (au lieu du saut de la maquette) : OK ? (oui)
- **Q2.** `PopSoft` (1,5) pour le titre et l'entrée de la nouvelle forme, `Pop` (1,6) ailleurs, comme dans le code de la maquette : OK ? (oui)
- **Q3.** Puce de rareté de Gigachad : « ULTIME · NIVEAU MAX » (spec) alors que le Parcours dit « ULTIME » : j'affiche la version de la spec sur cet écran seulement, TalkBack dit « ultime, niveau max » ? (oui)
- **Q4.** Dernier niveau vu écrit dès l'état final atteint (pas seulement à « Continuer ») ? (oui)
- **Q5.** Haptique : pas de vibration par pas intermédiaire en mode rapide ; une seule vibration à l'affichage sous « Supprimer les animations » ? (oui)
- **Q6.** Le geste retour pendant l'animation = « Continuer » tout de suite (et non « aller d'abord à l'état final ») ? (oui, comme tu l'as écrit)
- **Q7.** Écran évalué à l'entrée sur l'Accueil depuis n'importe quel écran (`BADGES`, `GOAL_DETAIL`…) et sur n'importe quel onglet de la coque ? (oui)
