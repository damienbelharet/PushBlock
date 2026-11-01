# PushBlock — Design de l'interface (référence pour les agents)

Source : maquette validée par Damien le 29/10/2026 (canevas « PushBlock — maquette UI » : Accueil, Progrès, Parcours).
Captures : `docs/maquettes/accueil.png`, `progres.png`, `parcours.png` — à regarder avant de coder un écran.

Inspiration : la nouvelle appli Google Health / Fitbit (Material 3 Expressive). Le rendu doit en reprendre l'esprit : sombre, cartes très arrondies, boutons pilule, badges verts, teinte de fond qui change selon l'onglet.

## Principes (non négociables)

- **Toujours sombre.** Pas de thème clair.
- **Minimaliste** : peu d'informations par écran, beaucoup d'espace. Ne rien ajouter « pour remplir ». Une phrase-résumé en haut de chaque onglet, puis l'essentiel.
- **Tout en français.** « Urgence » s'appelle désormais **« Joker »** partout (UI, notifications, stats).
- Police : **Google Sans Flex partout** (SIL OFL 1.1, police variable EMBARQUÉE `res/font/google_sans_flex.ttf`, hors ligne, aucune police téléchargeable). Famille d'appli `PbFontBody` (opsz 14) / `PbFontDisplay` (opsz 24) dans `ui/theme/Type.kt` : une `Font` par graisse 100-900 (axe wght = graisse + 40), ROND 100, wdth 100 ; utilisée par les 12 styles Material et les 4 de `PbText`. Plus aucun `FontFamily.Default` (Roboto) : un test de source l'impose. Exceptions : `Monospace` de l'écran de test du détecteur, surcouche du plan B (vues classiques, `Typeface` Google Sans Flex via `ResourcesCompat`). Les familles `Health*` (axes ajustés sur les captures Health) et `LevelUp*` (maquette) restent des objets de niveau supérieur : une `FontFamily` ne se crée JAMAIS dans un composable (3,9 Mo de mémoire native par fonte chargée).
- **Chiffres qui changent : `tnum`** (`fontFeatureSettings = "tnum"`, constante `TNUM`, `tnumStyle()`) sur tous les nombres animés (XP, minutes, pompes, compteurs, pourcentages, minuteur du joker) : tous les chiffres ont la même largeur, rien ne bouge autour. Vérifié sur les pixels (écart 0 px entre « 0 » et « 9 », aux 4 échelles).
- Un bouton n'est jamais coupé : `PbPillButton` et les puces de contour grandissent en hauteur et passent sur 2 lignes centrées. Libellés de la barre du bas : échelle de police plafonnée à 1,85 (`NAV_LABEL_MAX_FONT_SCALE`). Noms d'applis : points de suspension acceptés, nom complet conservé pour TalkBack.
- Compose + Material 3. Bord à bord (edge-to-edge), transitions animées entre onglets, retours haptiques légers sur les actions importantes.

## Couleurs (tokens)

| Rôle | Couleur |
|---|---|
| Fond | `#131314` |
| Carte (surface) | `#1E1F20` |
| Surface haute (pastilles, éléments verrouillés) | `#282A2C` |
| Piste des barres | `#333537` |
| Contour (bouton contour) | `#8E918F` |
| Texte principal | `#E3E3E3` |
| Texte secondaire | `#C4C7C5` |
| Bouton principal plein | fond `#004A77`, texte/icône `#C2E7FF` |
| Bouton flottant (FAB) | fond `#C2E7FF`, texte/icône `#001D35` |
| Accent bleu (onglet actif, liens) | `#A8C7FA` |
| Badge succès | fond `#0F5223`, texte `#C4EED0` |
| Badge attention | fond `#3A3200`, texte `#FDE68A` |
| Badge bloqué / erreur | fond `#5C1A16`, texte `#FFDAD6` |

**Couleurs d'usage** (barres de temps, par rapport à la limite) : vert `#6DD58C` < 70 % · jaune `#FDD663` 70–90 % · orange `#FFB870` 90–100 % · rouge `#F28B82` dépassé.

**Teinte par onglet** (dégradé vertical en haut de l'écran, qui rejoint le fond `#131314` vers 520 dp) :
- Accueil : aucune teinte.
- Progrès : violet `#2B2540` → `#131314`. Sélecteur segmenté : fond `#2B2930`, segment actif `#4A4458` / texte `#E8DEF8`.
- Parcours : sarcelle `#0E3B3A` → `#131314`. Accent `#80D5D0`, conteneur `#00504E` / texte `#B4F1EC`, niveau réussi `#2E7D78` (épaisseur `#1D5552`), verrouillé `#2A3433` (épaisseur `#1A2120`, texte `#A3A9A8`).
- Réglages : aucune teinte.

## Formes et dimensions

- Cartes : rayon **28 dp**, padding 18 dp.
- Boutons pilule : hauteur 48 dp, rayon 24 dp (plein bleu ou contour 1 dp `#8E918F`).
- Badges / chips : rayon 10 dp, padding 5×10, texte 13 sp medium.
- FAB étendu : hauteur 56 dp, rayon 18 dp, en bas à droite au-dessus de la barre.
- Barres de progression : hauteur 8 dp, rayon 4 dp.
- Marges écran 16 dp, espace entre blocs **20 dp**.
- Typo : titre d'onglet 20 sp medium centré ; phrase-résumé 28/34 sp medium ; sous-titre 16/23 sp secondaire ; grands chiffres 28–34 sp ; libellés 13–15 sp.

## Barre de navigation (bas)

4 onglets, hauteur ~80 dp, fond `#1E1F20` : **Accueil** (maison), **Progrès** (barres), **Parcours** (drapeau), **Réglages** (engrenage).
Onglet actif : icône **Filled** dans une pilule 60×32 dp `#004A77` (icône `#C2E7FF`) + libellé `#A8C7FA` semi-gras. Inactif : icône **Outlined** (contour) et libellé `#C4C7C5`.

## Écrans

### Accueil
1. Ligne du haut : pastille « Série N j » (icône flamme orange, verte) à gauche — **grise** (fond `#282A2C`, texte/icône `#C4C7C5`) quand la série vaut 0 ; « PushBlock » au centre, pastille verte « Actif » (bouclier) à droite — rouge « Protection coupée » + action si un élément manque.
2. Phrase-résumé (ex. « Plus que 6 min sur Instagram aujourd'hui ») + une ligne courte (« 4 jours d'affilée sous tes limites »).
3. Deux boutons pilule : « + Défi libre » (plein bleu) et « Joker (N) » : **plein bleu** (`#004A77` / `#C2E7FF`) quand une appli est bloquée et qu'il reste des jokers, sinon contour grisé.
4. Carte « Temps restant » : une ligne par appli surveillée (nom, « X min / seuil », barre colorée selon les couleurs d'usage) ; appli bloquée → badge rouge « Bloquée — défi requis ». **Joker actif** : la ligne affiche « Joker · m:ss » (bleu `#A8C7FA`, décompte à la seconde) et une barre bleue qui se vide au fil du joker ; la phrase-résumé devient « Joker actif sur X · m:ss ». À la fin du joker, retour à « Bloquée ».
5. **Modules** (maquette `accueil.png` mise à jour, UI-1c) — carrousel horizontal à 2 pages (HorizontalPager, hauteur 204 dp = 3 tuiles de 64 dp + 2 espaces de 6 dp), indicateur de pages façon Google (point actif allongé 20×8 dp, inactifs 8 dp) ; il remplace les anciennes cartes « Pompes » et « Défis du jour ».
   - **Page 1** : à gauche, grand anneau (carré, ~55 % de la largeur, trait 26 dp, piste `#2C2D2F`, progression `#4FD6C9` à extrémités arrondies, départ en bas, sens horaire). Au centre, les pompes du jour (42 sp ; 36 sp à 3 chiffres). « Pompes » suit la courbe en haut, « sur <objectif quotidien> » (`#4FD6C9`) suit la courbe en bas, à l'intérieur de l'anneau avec 8 dp de marge. À droite, 3 tuiles empilées de 64 dp, cliquables avec ripple (anneau et Écran du jour -> onglet Progrès ; tuile appli et Jokers -> feuille du bas provisoire), rayon 18 dp : **a.** Écran du jour (fond `#8B5AC8`, pastille « cookie » 12 crans `#E5CCFF`, icône téléphone `#3E1C6E`, valeur `#F6ECFF` au-dessus du libellé `#F0E2FF`) ; **b.** appli surveillée la plus proche de sa limite (fond `#0A4C57`, partie claire `#0E7C8B` à gauche = part de temps restant, capsule verticale 30×58 dp `#062E35` avec sablier `#7FE3F2`, nom `#A3EEF8`, valeur `#E3FBFF` ; « Bloquée » si bloquée, « Joker m:ss » sous joker, jauge = part de joker restante) ; **c.** Jokers (fond `#36373A`, capsule `#232426`, « Jokers » + « N restants »).
   - **Page 2** : grille 2 colonnes × 3 lignes de tuiles du même style (voisines de couleurs différentes) : Série (ambre `#5C4300` / clair `#8A6700`), Niveau du Parcours (sarcelle, jauge vers le niveau suivant : « X / Y » pompes), Défis du jour (gris), Pompes de la semaine (bleu `#0B3AA0` / clair `#3367D6`, jauge = objectif quotidien × 7), Écran de la semaine (sarcelle, moyenne par jour), Meilleure série (ambre). Le niveau se calcule sur le total de pompes À VIE (compteur persistant, défis + défis libres).
   - Écran du jour = temps d'écran TOTAL du jour (toutes les applis lançables au premier plan, hors lanceur et PushBlock, écran allumé et déverrouillé : ScreenTimeTracker, UI-2). « Écran moy./jour » (page 2) est aussi le temps d'écran TOTAL : moyenne sur les jours écoulés de la semaine qui ont des données de temps d'écran (les jours d'avant ce suivi sont ignorés).
6. Ligne de boutons : « Défi libre » (devient « Défi » quand une appli est bloquée : défi normal de cette appli), « Joker (N) » et, à droite, un bouton rond « crayon » (48 dp, `#282A2C`) qui affiche « Bientôt : personnalise tes modules ».
7. Carte « Temps restant » (comme avant, sous la ligne de boutons).
8. **Objectifs** (titre 22 sp) : 3 cartes (fond `#1E1F20`, rayon 28 dp, padding 22 dp), texte à gauche, visuel à droite. Semaine = lundi → dimanche, remise à zéro **le lundi au vrai minuit** (le minuteur mémorise le lundi de départ et ne l'avance que dans la branche « vrai minuit » : horloge modifiée à la main = rien ne change, et la semaine ne recule jamais).
   - « 3 défis libres cette semaine » : cercles 3 · 2 · 1 (`#333537`, chiffres `#8E918F`) qui se remplissent en `#A8C7FA` ; = défis libres réussis cette semaine (DayStats.freeChallenges, plafond atteint compris).
   - « 7 jours sous tes limites » : 7 barres arrondies 12×38 dp, `#A8C7FA` pour les jours réussis, « Encore N jours ». Jour réussi = même règle que la série (aucun défi ni joker, aucune appli à sa limite) ; aujourd'hui compte tant qu'il n'a pas échoué ; les jours d'avant la première statistique ne comptent pas.
   - « 3 jours sans joker » : cercles 3 · 2 · 1, « N jours restants ». Jours d'affilée sans joker jusqu'à aujourd'hui, sans remonter avant le lundi.
   - Objectif atteint : le visuel devient le sceau vert de Google (cookie 12 crans `#34A853`, coche `#0D1F12`) et le sous-texte disparaît.
9. Pas de FAB sur l'Accueil : « Défi libre » n'existe que comme bouton pilule (feuille de choix : voir « Défi libre » plus bas).

### Progrès (teinte violette) — UI-2
Maquette : `docs/maquettes/progres.png`. Tout est calculé par de la logique pure (`progress/ProgressLogic.kt`).
1. Titre « Progrès » (20 sp, centré), phrase-résumé 28/34 sp + une ligne courte. Règles : si le temps d'écran total a une période précédente à comparer (semaine ou mois) → « Ton temps d'écran baisse / augmente de N % cette semaine (ce mois-ci) » (« est stable » sous 5 %) + « N jours sur M sous ta limite. » ; sinon, jours sous la limite (« N jours sur M sous ta limite » + « L'évolution apparaîtra avec la période précédente. ») ; vue Jour : « Tu es sous ta limite aujourd'hui » / « Tu as dépassé ta limite aujourd'hui » + « Écran total : X. ». L'évolution compare des moyennes par jour et laisse de côté le jour en cours s'il y a des jours complets (lundi matin n'affiche pas -90 %).
2. Sélecteur segmenté Jour / Semaine / Mois (défaut Semaine) : pilule 48 dp fond `#2B2930`, segment actif `#4A4458` / texte `#E8DEF8`.
3. Carte principale : légende « Applis surveillées · moyenne » (« · aujourd'hui » en vue Jour), grand chiffre, badge « Limite tenue » (vert) / « Limite dépassée » (rouge) = valeur affichée sous / au-dessus de la somme des seuils. Graphique en barres arrondies (150 dp) : couleurs d'usage selon la somme des seuils, ligne pointillée de la limite (derrière les barres), jour courant = libellé dans un rond clair `#E3E3E3` (point seul en vue Mois). Pas de légende. **Appui long** (puis glissement) = bulle claire avec la valeur exacte (« lun. 28 oct. · 1 h 12 min 30 s »), qui reste 1,5 s après le relâchement.
   - Jour : une barre par appli surveillée (la plus utilisée d'abord), colorée selon SON seuil, avec un repère pointillé par barre ; libellés = noms d'applis.
   - Semaine : 7 barres L M M J V S D (la semaine des objectifs, lundi → dimanche) ; jours à venir sans barre. Moyenne = jours écoulés depuis la première statistique.
   - Mois : 30 barres fines, aujourd'hui à droite, un repère (n° du jour) toutes les semaines en remontant ; jours d'avant la première statistique sans barre.
4. Deux cartes côte à côte, même hauteur : **Écran total** (temps total de toutes les applis ; en Semaine/Mois c'est la moyenne par jour, suffixe « /j ») — chiffre coloré selon la **limite d'écran indicative** (vert / jaune / orange / rouge) et badge court « Sous 3 h » (vert) / « Proche de 3 h » (jaune) / « Au-dessus de 3 h » (rouge) ; **Pompes** (total de la période, jours écoulés) + badge « +40 vs sem. passée » (vert si > 0, gris si égal, jaune si < 0 ; « vs hier » / « vs mois préc. » selon la vue ; pour la semaine, mêmes jours que la semaine d'avant). Pas de badge s'il n'y a pas de période précédente.
5. En dessous (défilement) : une carte par appli surveillée (nom, « moyenne par jour » ou « aujourd'hui », temps / seuil) avec un mini-graphique de la période (7 ou 30 barres colorées selon le seuil de l'appli, sans libellés) ; en vue Jour, une barre de progression comme à l'Accueil.
6. Données : temps d'écran total stocké par jour et par package dans les stats (90 jours) ; avant ce suivi les jours n'ont pas de temps d'écran (ils ne comptent pas dans la moyenne). Les seuils appliqués à tout l'historique sont les seuils actuels.

### Parcours (fond neutre) — voie à rail (phase 2a‴, docs/PLAN_parcours.md §3quater)
Maquette : `docs/ref/parcours/maquette/maquette_D3_bleu.png` / `.html` (412 dp). Code : `ui/screen/JourneyScreen.kt`, `ui/components/RankShapes.kt`, `Motion.kt`, logique pure `xp/Ranks.kt`, `journey/ParcoursRows.kt`, `ParcoursSemantics.kt`, dimensions `ui/theme/ParcoursDims.kt`.
1. Fond `#131314`, sans dégradé ni bordure, surfaces tonales. **En-tête fixe** : forme du rang avec le niveau (64 dp, accent `#A8C7FA`, chiffre `#062E6F`), nom du rang 26 sp, « Niveau N », barre d'XP 10 dp, « X / Y XP », puce « Récompense · niveau N » (fait défiler jusqu'à la récompense) ; la puce « Badges · N / 23 » arrive en 2b. Fondu de 28 dp.
2. **Rail** vertical (x = 40, 8 dp, piste `#262728`, rempli en accent du bas au repère), points (à venir 10 dp `#3A3B3C`, atteint 14 dp accent avec anneau de fond) ; **repère** : forme du rang 52 dp avec le niveau, arrive avec un rebond puis respire (coupé sans animations).
3. **Cartes** (x = 80) : niveau atteint `#1E1F20` (coche `#82DA8A` + date), niveau à venir `#1A1B1C`, **carte de progression** `#284777` (« Vers le niveau 8 », « 37 % », barre, « Encore 110 XP » ; pas de carte pour le niveau actuel), récompense (vignette cadeau 56 dp, « Récompense mystère » / « Récompense du niveau 5 »), **arène** (voir 6) qui tient lieu de ligne pour le premier niveau d'un rang. Récompense : « Récompense · niv. 5 » (obtenue), « Niveau 20 » ; « dans N niveaux » seulement sur la prochaine. La récompense vient juste après son niveau.
4. **Rangs** : Doomscroller (1–2, cercle), PNJ (3–5, carré arrondi), Civil (6–9, trèfle 4 lobes), Athlète (10–19, fleur 6 pétales), Machine (20–29, cookie 9 lobes), Master (30–39, soleil 8 pointes), Légende (40–49, étoile éclatée), Gigachad (50, couronne ; numéro centré dans sa bande). XP en bleu Google partout.
5. Géométrie à l'échelle `largeur / 412` ; hauteurs = minimums ; textes en sp ; formes bornées à ×1,4 (repère ×1,3).
6. **Arènes** (phase 2a⁗, §3quinquies ; maquettes E1 / E2 / E3) : bloc **sans fond** centré (le rail passe derrière), halo radial couleur du rang (260 dp, 20 → 0 %), forme **104 dp** (verrouillée à 38 % + cadenas, ou rang actuel pleine) / **88 dp** (rang dépassé), pilule de rareté (12 sp, majuscules espacées 1,5, fond 14 %), nom 30 sp, info 14 sp (« Débloqué au niveau 10 · niveaux 10 à 19 » / « Atteint le 31 oct. · niveaux 6 à 9 »), phrase 15 sp (couleur du rang + 25 % de blanc). Couleurs : Doomscroller `#C4C7C5` commun · PNJ `#8FD8A0` peu commun · Civil `#A8C7FA` rare · Athlète `#6FD8E8` super rare · Machine `#CDB4FF` épique · Master `#FFB2BC` mythique · Légende `#F6C944` légendaire · Gigachad prisme `#A8C7FA → #CDB4FF → #FFB2BC → #F6C944` ultime. La couleur du rang vaut pour la forme, le halo, l'étiquette, la forme de l'en-tête et le repère (chiffre en teinte très sombre, ≥ 4,5:1) ; rail, barres d'XP, carte de progression et récompenses restent en bleu XP. Mouvement : zoom 0,9 → 1 + halo en fondu à l'entrée ; arène atteinte jamais vue pleine : atténuée → pleine une fois + haptique (coupé sans animations ; l'haptique suit le réglage système).
7. **Finale Gigachad** (tout en haut) : halo multicolore 360 dp, couronne prismatique 156 dp (verrouillée 50 % + cadenas ; atteinte pleine avec « 50 »), pilule « ULTIME · NIVEAU MAX » en dégradé, « Gigachad » 34 sp / 700, « Niveau 50 · le sommet du Parcours » (atteinte : « Niveau max atteint »), phrase ; **récompense finale** intégrée dessous (carte de même largeur que les autres, « Récompense finale » / « Niveau 50 ») ; le rail s'arrête sous elle (anneau 20 dp), le repère s'y pose au niveau 50 et au-delà.

### Badges (phase 2b, docs/PLAN_parcours.md §4)
Puce « Badges · N / 23 » dans l'en-tête du Parcours ; écran plein : barre (retour + « Badges »), « N paliers sur 23 » (18 sp), « +625 XP gagnés avec les badges » (14 sp `#A9B1B0`), grille 3 colonnes (2 à partir de ×1,5), tuiles sans fond : hexagone arrondi 72 dp (teal `#43DCD0` pour Pompes et Défis libres, orange `#FFAD5C` pour le reste, icône sombre ; famille vide `#262728` / icône `#8A9190`), points (un par palier), nom 15 sp sur 2 lignes réservées, « 340 / 500 » 13 sp ou « Complet ». Feuille : poignée, forme 64 dp + nom, 16 dp, un palier par ligne (romain, seuil, « +XP », date + coche, ou « 750 / 1 000 » à droite et barre pleine largeur dessous, ou grisé), 24 dp, « Fermer ». Toutes les feuilles (badges, Parcours) : poignée, contenu, 24 dp, « Fermer ». Nombres : espace insécable U+00A0 (`FrNumber`).

### Réglages
Même langage, **sans curseur** : sections en cartes groupées (rayon 28 dp, fond `#1E1F20`, titre de section `#A8C7FA`), une ligne par réglage : libellé à gauche, valeur à droite (`#C4C7C5`), et pour les valeurs numériques deux boutons ronds tonaux « − » / « + » (40 dp, fond `#282A2C`, icône `#E3E3E3`). Mêmes bornes qu'avant (seuil 5–120 min **par pas de 5**, pompes 5–50, jokers 0–5, durée 1–15 min, objectif quotidien 10–300 par pas de 10). Un bouton « − » / « + » **maintenu appuyé** répète le pas automatiquement (après ~0,5 s, de plus en plus vite) pour tous les réglages numériques.
- Sections : **Applis et limites** (une ligne par appli avec son seuil + « Choisir les applis » + « Limite d'écran indicative »), **Défi** (pompes par défi, objectif quotidien, difficulté progressive, mode caméra en bouton segmenté M3 FACE / PROFIL), **Jokers** (nombre par jour, durée), **Son** (bip). Permissions et À propos suivront.
- Interrupteurs M3 aux couleurs du thème : piste `#004A77` et pouce `#C2E7FF` quand activé.
- **Brouillon** (UI-2) : plus de ligne d'explication sous le titre. Une icône info ⓘ (Outlined.Info, 40 dp, `#C4C7C5`) à droite du titre ouvre une boîte de dialogue du thème : « Tes changements ne s'appliquent qu'après « Valider ». Ce qui te rend plus strict s'applique tout de suite ; ce qui assouplit attend minuit. » Un bandeau discret « Modifications non validées » + boutons « Annuler » (contour) et « Valider » (pilules 40 dp) est épinglé en bas de l'écran, visible seulement quand le brouillon diffère des réglages ; il remplace les anciens boutons Valider / Annuler les modifications du bas de page, supprimés ; les mentions « → demain » sur les lignes restent. Logique de brouillon / récapitulatif inchangée.
- **Limite d'écran indicative** (section Applis et limites, défaut 3 h, 30 min à 8 h par pas de 30 min) : sert UNIQUEMENT à colorer la carte « Écran total » de Progrès, ne bloque jamais. Hors règle durcir/assouplir : appliquée tout de suite dans les deux sens (jamais de « → demain »).
- **Objectif quotidien de pompes** (défaut 50) : règle durcir/assouplir (monter = immédiat, baisser = demain). Compte toutes les pompes du jour (défis ; défis libres plus tard).

## Défi libre — UI-3

- Bouton « Défi libre » de l'Accueil (pilule bleue) : ouvre une feuille du bas (« Défi libre », « Encore 25 min à gagner aujourd'hui ») avec 3 cartes (fond `#282A2C`, rayon 20 dp) : 10 pompes = +5 min, 20 = +12 min, 30 = +20 min. **Plafond : 30 min gagnées par jour**, remis au vrai minuit (UsageTimer.freeCreditMs, même règle anti-horloge que les cumuls). Un choix qui dépasserait le plafond affiche le gain réellement obtenu ; plafond atteint : « 0 min (plafond atteint) », les choix restent possibles et les pompes comptent quand même pour le Parcours.
- Le défi réutilise l'écran de défi existant (ChallengeScreen : caméra, détecteur, bip, libération de la caméra), hébergé par MainActivity (`Screen.CHALLENGE`, `ChallengeFlowScreen`). Abandon (retour, ou sortie de l'appli) : rien n'est crédité ni compté.
- Réussite : le gain (plafonné) et les pompes sont enregistrés tout de suite (stats, total à vie, niveaux, badges). Plusieurs applis surveillées : feuille « Où mettre ton temps ? » (choix obligatoire, temps restant de chaque appli) ; si l'appli est quittée avant le choix, l'appli la plus utilisée reçoit le temps. Une seule appli : automatique. Le crédit réduit le cumul du jour de l'appli (jamais sous 0, sans effet sur une appli bloquée). Écran de fin sobre : « +12 min sur Instagram », « N pompes ajoutées à ton niveau », « Niveau N · X / Y pompes » + barre, bouton « Terminer ».
- Appli bloquée : le bouton devient **« Défi »** et lance le défi normal de l'appli bloquée (même nombre de pompes, même effet qu'à l'écran de blocage : cumul à 0, grâce, défi compté), sans crédit de temps ; retour à l'Accueil avec un toast.
- Stats : DayStats.freeChallenges / freePushUps / freeMinutes. Les pompes du défi libre sont comprises dans le total du jour (anneau, objectif quotidien, Progrès), mais un défi libre n'est PAS un défi de blocage (il ne casse pas la série et n'entre pas dans « Défis du jour »).

## Niveaux et badges

> **Remplacé par le système d'XP (docs/PLAN_parcours.md, phase 1 faite le 31/10/2026)** : niveaux selon l'XP (journal Room, `xp/`), 12,5 × n × (n − 1) XP pour être niveau n, 8 badges qui rapportent de l'XP, plus de « Débloque le squat ». Les lignes ci-dessous décrivent l'ancien système (pompes à vie) et seront réécrites avec la refonte de l'onglet.

- Exercices : `journey/Exercise.kt` (POMPE implémenté ; SQUAT débloqué au niveau 4 et GAINAGE prévus, non implémentés). Les stats, les défis et les niveaux parlent d'exercice ; les données existantes sont des pompes.
- Niveaux selon le **total de pompes à vie** (défis + défis libres), compteur persistant (`journey/JourneyRepository.kt`, DataStore « journey ») initialisé avec la somme des stats existantes : 1 = 50, 2 = 100, 3 = 250, 4 = 500, 5 = 1 000, puis +750 par niveau.
- Badges (peu, pas de gadget) : Série de 3 / 7 / 30 jours sous les limites (série de l'Accueil) ; 100 / 500 / 1 000 pompes ; Premier défi libre ; Semaine sans joker (7 jours d'affilée sans joker). Date de déblocage persistée, déblocage unique (la date ne change jamais). Le premier calcul sur un historique existant est silencieux (date inconnue, aucune célébration).
- Célébration : petite feuille du bas sobre (forme en grand, nom, une ligne, bouton « Continuer ») + retour haptique, affichée sur l'Accueil ; plusieurs déblocages = l'un après l'autre.

## Mouvement — jetons (`ui/theme/PbMotion.kt`, 01/11/2026)

Source unique des courbes et durées de mouvement, prévue pour être réutilisée par le futur chantier Mouvement (l'existant de `ui/components/Motion.kt` n'est pas migré). Valeurs du code de `docs/ref/levelup/maquette_levelup.dc.html`.

| Courbe | cubic-bezier | Usage |
|---|---|---|
| `Pop` | 0,3 / 1,6 / 0,5 / 1 (dépasse) | rebonds, apparitions |
| `PopSoft` | 0,3 / 1,5 / 0,5 / 1 (dépasse moins) | titre, entrée d'une nouvelle forme |
| `Glide` | 0,2 / 0,8 / 0,2 / 1 | déplacements |
| `In` | 0,42 / 0 / 1 / 1 (ease-in) | sorties |
| `Out` | 0 / 0 / 0,58 / 1 (ease-out) | anneaux, disparitions |
| `Linear` | — | défilement continu |
| `Ease` | 0,25 / 0,1 / 0,25 / 1 | fondus sans courbe nommée |
| `InOut` | 0,42 / 0 / 0,58 / 1 | va-et-vient (tremblement) |

Durées (ms) : `Scrim` 220 · `Fade` 200 · `PopTitle` 420 · `PopBadge` 480 · `PopUnlock` 520 · `Bounce` 380 · `Exit` 360 · `RingEntry` 900 · `RingFlash` 700 · `Color` 300 · `Halo` 400 · `ShapeFade` 450 · `Shake` 420 · `LockGone` 420 · `RankText` 420 · `Cta` 300 · `ChevronCycle` 1 400. « Supprimer les animations » (`LocalMotionEnabled` faux) : aucune animation, état final posé directement.

### Chantier Mouvement — barres d'XP (docs/PLAN_mouvement.md, 01/11/2026)
Toute barre d'XP prend la couleur du rang actuel : Doomscroller **blanc `#FFFFFF`** (la forme reste grise), PNJ `#8FD8A0`, Civil `#A8C7FA`, Athlète `#6FD8E8`, Machine `#CDB4FF`, Master `#FFB2BC`, Légende `#F6C944`, Gigachad prisme étalé sur la piste. Rail du Parcours : chaque tronçon dans la couleur de son rang. Jetons ajoutés : `Decelerate`, `XpFill` 900, `XpFillMin` 300, `XpWrap` 450, `XpLevelTurn` 620 / `XpLevelTurnFast` 70, `GaugeFill` 800, `CountXp` 900, `CountUp` 700, `BarRise` 500, `Stagger` 30 (max 300), `RailFillPerRow` 40 (600–1 400), `RingStep` 250, `Dot` 200. Barres et chiffres d'XP partent de la dernière valeur vue (persistée par surface) ; tout le reste part de 0 à chaque apparition.

### Montée de niveau (docs/PLAN_levelup.md, docs/ref/levelup/SPEC_mouvement_levelup.md)
Chronologie pure `levelup/LevelUpTimeline.kt` (instants), cadre pur `levelup/LevelUpFrame.kt` (tout ce qui est dessiné à l'instant t) : l'écran ne garde aucun état d'animation, les tests figent l'horloge. Écarts assumés avec la maquette : chevrons sans coupure à chaque cycle, fondu de couleur de 300 ms sur tous les éléments d'accent (le halo 400 ms).

## Onboarding, blocage et défi — UI-4

- **Onboarding** : pages plein écran, icône dans un rond `#004A77` (devient vert `#0F5223` + coche une fois la permission accordée), titre 28 sp, texte secondaire, badge « Accordé » / « Pas encore autorisé », bouton large Filled 56 dp (`#C2E7FF` / `#001D35`) ; ordre : concept, accessibilité (avec aide « paramètres restreints »), caméra, notifications, récapitulatif (batterie facultative). Pas de permission « superposition ».
- **Blocage** : dégradé `#3B1714` → fond, badge rouge « Temps écoulé », cookie 120 dp `#5C1A16`, carte « N pompes pour continuer », « Faire le défi » plein, « Utiliser un joker (N) » contour.
- **Défi** : anneau 240–280 dp (trait 20 dp, `#4FD6C9`, vert à la fin) sur disque translucide, compteur 128 sp, « sur N », sélecteur FACE/PROFIL en pilule.

