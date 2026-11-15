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

**Teinte par onglet** : aucune. Les quatre onglets (Accueil, Progrès, Parcours, Réglages) sont sur le fond uni `#131314` (`Tab.tint = null`). Anciennes teintes violette / sarcelle : `HISTORIQUE.md`, « Archives de DESIGN.md ».

**Couleur de rang** (`ui/components/RankBarStyle.kt`, `RankCardStyle.kt`) : Doomscroller `#C4C7C5` (barre d'XP blanche `#FFFFFF`) · PNJ `#8FD8A0` · Civil `#A8C7FA` · Athlète `#6FD8E8` · Machine `#CDB4FF` · Master `#FFB2BC` · Légende `#F6C944` · Gigachad prisme. Elle colore la forme, les barres d'XP, le rail, la carte de progression et l'écran de fin.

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
1. **Rangée du haut** (`HomeTopRow`, sans fond, `ui/screen/HomeScreen.kt`) : à gauche le **badge de niveau** (`ui/components/LevelBadge.kt` : forme du rang 32 dp avec le niveau, barre d'XP de la couleur du rang SOUS la forme, 4 dp ; tap = onglet Parcours + haptique) ; « PushBlock » centré sur l'écran (7 appuis = outils développeur, debug seulement) ; la **flamme de la série** (nombre seul, `#FFAD5C`, grise `#8A9190` à 0 ; tap = détail Série) CENTRÉE entre le bord droit du badge et le bord gauche du titre (espaces égaux, ≥ 16 dp du titre) ; le **côté droit est vide** (futur avatar). Plus de pastille « Série N j », plus de badge « Actif » : une protection coupée ou des notifications refusées s'affichent dans une carte d'alerte sous la rangée (`ProtectionBanner` : rouge + Accueil grisé pour l'accessibilité coupée, ambre pour les notifications).
2. Pas de phrase-résumé sur l'Accueil : sous la rangée du haut viennent directement l'éventuelle carte d'alerte puis les modules.
3. Ordre des blocs : rangée du haut, carte d'alerte, **modules**, ligne de boutons, carte « Temps restant », **Objectifs**.
4. Carte « Temps restant » (sous la ligne de boutons) : une ligne par appli surveillée (nom, « X min / seuil », barre colorée selon les couleurs d'usage) ; appli bloquée → badge rouge « Bloquée — défi requis ». **Joker actif** : la ligne affiche « Joker · m:ss » (bleu `#A8C7FA`, décompte à la seconde) et une barre bleue qui se vide au fil du joker. À la fin du joker, retour à « Bloquée ».
5. **Modules** — carrousel horizontal de pages (HorizontalPager) éditables par « Modifier l'accueil » (`home/HomeLayout.kt` : 1 à N pages, de type « anneau + 3 tuiles » ou « grille de 6 tuiles », chaque tuile une seule fois), indicateur de pages façon Google (point actif allongé 20×8 dp, inactifs 8 dp). Disposition par défaut : page 1 = anneau des pompes du jour + Écran du jour / Appli bloquée / Jokers ; page 2 = anneau des pompes de la semaine + Pompes de la semaine / Écran moy. par jour / Défis du jour. Catalogue : Écran du jour, Appli bloquée, Jokers, Écran moy./jour, Défis du jour, Pompes de la semaine, Série, Meilleure série (il n'y a plus de tuile « Niveau » : le niveau vit dans le badge de la rangée du haut).
   - **Page « anneau + 3 tuiles »** (page 1 par défaut) : à gauche, grand anneau (carré, 46 % de la largeur, trait 13 % du diamètre, piste `#2C2D2F`, progression `#4FD6C9` à extrémités arrondies, départ en bas, sens horaire). Au centre, les pompes du jour (42 sp ; 36 sp à 3 chiffres). « Pompes » suit la courbe en haut, « sur <objectif quotidien> » (`#4FD6C9`) suit la courbe en bas, à l'intérieur de l'anneau avec 8 dp de marge. À droite, 3 tuiles empilées de 64 dp, cliquables avec ripple (anneau et Écran du jour -> onglet Progrès ; tuile appli et Jokers -> feuille du bas provisoire), rayon 18 dp : **a.** Écran du jour (fond `#8B5AC8`, pastille « cookie » 12 crans `#E5CCFF`, icône téléphone `#3E1C6E`, valeur `#F6ECFF` au-dessus du libellé `#F0E2FF`) ; **b.** appli surveillée la plus proche de sa limite (fond `#0A4C57`, partie claire `#0E7C8B` à gauche = part de temps restant, capsule verticale 30×58 dp `#062E35` avec sablier `#7FE3F2`, nom `#A3EEF8`, valeur `#E3FBFF` ; « Bloquée » si bloquée, « Joker m:ss » sous joker, jauge = part de joker restante) ; **c.** Jokers (fond `#36373A`, capsule `#232426`, « Jokers » + « N restants »).
   - **Page « grille de 6 tuiles »** (à ajouter par « Modifier l'accueil », 2 colonnes × 3 lignes, même style, voisines de couleurs différentes) et page 2 par défaut (anneau de la semaine) : Série (ambre `#5C4300` / clair `#8A6700`), Défis du jour (gris), Pompes de la semaine (bleu `#0B3AA0` / clair `#3367D6`, jauge = objectif hebdo : réglage ou « Auto » = quotidien × 7), Écran moy./jour (sarcelle), Meilleure série (ambre). Les tuiles ont un « sceau » vert quand l'objectif est tenu (règles : `home/HomeTiles.kt`).
   - Écran du jour = temps d'écran TOTAL du jour (toutes les applis lançables au premier plan, hors lanceur et PushBlock, écran allumé et déverrouillé : ScreenTimeTracker, UI-2). « Écran moy./jour » (page 2) est aussi le temps d'écran TOTAL : moyenne sur les jours écoulés de la semaine qui ont des données de temps d'écran (les jours d'avant ce suivi sont ignorés).
6. Ligne de boutons : « Défi libre » (devient « Défi » quand une appli est bloquée : défi normal de cette appli), « Joker (N) » (**plein bleu** `#004A77` / `#C2E7FF` quand une appli est bloquée et qu'il reste des jokers, sinon contour grisé) et, à droite, un bouton rond « crayon » (48 dp, `#282A2C`) qui ouvre « Modifier l'accueil ».
7. (Carte « Temps restant » : voir 4.)
8. **Objectifs** (titre 22 sp) : 3 cartes (fond `#1E1F20`, rayon 28 dp, padding 22 dp), texte à gauche, visuel à droite. Semaine = lundi → dimanche, remise à zéro **le lundi au vrai minuit** (le minuteur mémorise le lundi de départ et ne l'avance que dans la branche « vrai minuit » : horloge modifiée à la main = rien ne change, et la semaine ne recule jamais).
   - « 3 défis libres cette semaine » : cercles 3 · 2 · 1 (`#333537`, chiffres `#8E918F`) qui se remplissent en `#A8C7FA` ; = défis libres réussis cette semaine (DayStats.freeChallenges, plafond atteint compris).
   - « 7 jours sous tes limites » : 7 barres arrondies 12×38 dp, `#A8C7FA` pour les jours réussis, « Encore N jours ». Jour réussi = même règle que la série (aucun défi ni joker, aucune appli à sa limite) ; aujourd'hui compte tant qu'il n'a pas échoué ; les jours d'avant la première statistique ne comptent pas.
   - « 3 jours sans joker » : cercles 3 · 2 · 1, « N jours restants ». Jours d'affilée sans joker jusqu'à aujourd'hui, sans remonter avant le lundi.
   - Objectif atteint : le visuel devient le sceau vert de Google (cookie 12 crans `#34A853`, coche `#0D1F12`) et le sous-texte disparaît.
9. Pas de FAB sur l'Accueil : « Défi libre » n'existe que comme bouton pilule (feuille de choix : voir « Défi libre » plus bas).

### Progrès (fond neutre) — façon Google Health, `docs/PLAN_progress.md`
Deux niveaux d'écran. Logique pure : `progress/ProgressModel.kt` (périodes `Span` J / S / M / 3M / A, barres, objectif atteint, phrases), graphique `ui/components/ProgressChart.kt`.
1. **Hub** (`ui/screen/ProgressHubScreen.kt`, onglet Progrès) : rangée du haut « PushBlock » centrée (7 appuis = outils développeur en debug), puis deux groupes — « Temps d'écran » (Écran total + une carte par appli surveillée) et « Activité » (Pompes, Série) — de cartes pleine largeur (`HubCard` : titre, valeur du jour, ligne de contexte, mini-graphique à droite). Un appui ouvre le détail.
2. **Détail** (`ui/screen/ProgressDetailScreen.kt`, plein écran, retour = origine : Accueil ou Progrès) : sélecteur de période Jour / Semaine / Mois / 3 mois / Année, navigation ‹ › (› grisé sur la période courante), graphique en barres arrondies avec ligne pointillée de la limite, appui long = bulle de valeur exacte, sceau vert quand l'objectif est tenu. « Atteint » : écran / appli = jour TERMINÉ sous la limite ; pompes ≥ objectif ; série = jour validé. Clôture de jour figée : les limites et objectifs du passé sont ceux du jour clos. **Règles de contenu** : axe Y à 3 pas ronds égaux (`NiceAxis` : J 0/20/40/60 min) ; libellés d'heures de la vue J 0/6/12/18 ; « Limite atteinte » à la limite exacte, « Limite dépassée de N min » au-delà (hub et détail, dépassement strict) ; « pompe » au singulier pour 0 et 1. **Mouvement du détail** : l'ouverture repart de 0 (retour sur un détail déjà ouvert : posé) ; changement de période = graphique de 0 (chaque appui relance, sans file), arc et grand nombre glissent ; ligne d'objectif, axe, libellés et liste posés ; le détail d'un objectif repart de 0 à chaque ouverture.
3. Entrées depuis l'Accueil : Écran du jour → (écran, Jour), Écran moy. → (écran, Semaine), anneau / tuile Pompes → (pompes, Jour ou Semaine), Série / Meilleure série → (série, Semaine), Appli bloquée → défi si bloquée, sinon détail de l'appli.
4. Données : stats sur 400 jours (`KEEP_DAYS`), compteurs horaires depuis leur introduction (avant : pas de barres par heure, « Pas de détail horaire pour ce jour »). Données factices : debug seulement, jamais écrites. Couleur d'une métrique = celle de sa tuile de l'Accueil (ton clair non atteint, ton foncé + sceau atteint).
5. Détail des mesures (±5 % vs Health), palettes et icônes d'appli : `PLAN_progress.md` §7 à §14. Ancienne description (un seul écran à sélecteur Jour / Semaine / Mois) : `HISTORIQUE.md`.

### Parcours (fond neutre) — voie à rail (phase 2a‴, docs/PLAN_parcours.md §3quater)
Maquette : `docs/ref/parcours/maquette/maquette_D3_bleu.png` / `.html` (412 dp). Code : `ui/screen/JourneyScreen.kt`, `ui/components/RankShapes.kt`, `Motion.kt`, logique pure `xp/Ranks.kt`, `journey/ParcoursRows.kt`, `ParcoursSemantics.kt`, dimensions `ui/theme/ParcoursDims.kt`.
1. Fond `#131314`, sans dégradé ni bordure, surfaces tonales. **En-tête fixe** : forme du rang avec le niveau (64 dp, couleur du rang, chiffre en teinte très sombre), nom du rang 26 sp, « Niveau N », barre d'XP 10 dp en couleur du rang (Doomscroller blanc, Gigachad prisme), « X / Y XP », puis deux puces côte à côte (à la ligne dès ×1,5) : **puce « Niveau N »** (icône cadeau, N = niveau de la prochaine récompense ; fait défiler jusqu'à elle) et **puce « Badges N / 23 »** (icône médaille, chevron ; ouvre la collection). Fondu de 28 dp.
2. **Rail** vertical (x = 40, 8 dp, piste `#262728`), **un tronçon par rang dans la couleur de son rang** avec un dégradé de 40 dp aux frontières de rang, rempli du bas au repère ; points (à venir 10 dp `#3A3B3C`, atteint 14 dp accent avec anneau de fond) ; **repère** : forme du rang 52 dp avec le niveau, arrive avec un rebond puis respire (coupé sans animations).
3. **Cartes** (x = 80) : niveau atteint `#1E1F20` (coche `#82DA8A` + date), niveau à venir `#1A1B1C`, **carte de progression teintée par le rang** (`RankCardStyle` : couleur du rang à 16 % sur le fond, titre et texte secondaire éclaircis, contraste ≥ 4,5:1 testé pour chaque rang ; « Vers le niveau 8 », « 37 % », barre, « Encore 110 XP » ; pas de carte pour le niveau actuel), récompense (vignette cadeau 56 dp, « Récompense mystère » / « Récompense du niveau 5 »), **arène** (voir 6) qui tient lieu de ligne pour le premier niveau d'un rang. Récompense : « Récompense · niv. 5 » (obtenue), « Niveau 20 » ; « dans N niveaux » seulement sur la prochaine. La récompense vient juste après son niveau.
4. **Rangs** : Doomscroller (1–2, cercle), PNJ (3–5, carré arrondi), Civil (6–9, trèfle 4 lobes), Athlète (10–19, fleur 6 pétales), Machine (20–29, cookie 9 lobes), Master (30–39, soleil 8 pointes), Légende (40–49, étoile éclatée), Gigachad (50, couronne ; numéro centré dans sa bande). L'XP prend la couleur du rang actuel (plus de bleu Google fixe).
5. Géométrie à l'échelle `largeur / 412` ; hauteurs = minimums ; textes en sp ; formes bornées à ×1,4 (repère ×1,3).
6. **Arènes** (phase 2a⁗, §3quinquies ; maquettes E1 / E2 / E3) : bloc **sans fond** centré (le rail passe derrière), halo radial couleur du rang (260 dp, 20 → 0 %), forme **104 dp** (verrouillée à 38 % + cadenas, ou rang actuel pleine) / **88 dp** (rang dépassé), pilule de rareté (12 sp, majuscules espacées 1,5, fond 14 %), nom 30 sp, info 14 sp (« Débloqué au niveau 10 · niveaux 10 à 19 » / « Atteint le 31 oct. · niveaux 6 à 9 »), phrase 15 sp (couleur du rang + 25 % de blanc). Couleurs : Doomscroller `#C4C7C5` commun · PNJ `#8FD8A0` peu commun · Civil `#A8C7FA` rare · Athlète `#6FD8E8` super rare · Machine `#CDB4FF` épique · Master `#FFB2BC` mythique · Légende `#F6C944` légendaire · Gigachad prisme `#A8C7FA → #CDB4FF → #FFB2BC → #F6C944` ultime. La couleur du rang vaut pour la forme, le halo, l'étiquette, la forme de l'en-tête et le repère (chiffre en teinte très sombre, ≥ 4,5:1), ET (depuis le Mouvement) pour les barres d'XP, la carte de progression et le rail (tronçon par rang) ; seules les icônes de récompense gardent l'accent bleu `#A8C7FA`. Mouvement : zoom 0,9 → 1 + halo en fondu à l'entrée ; arène atteinte jamais vue pleine : atténuée → pleine une fois + haptique (coupé sans animations ; l'haptique suit le réglage système).
7. **Finale Gigachad** (tout en haut) : halo multicolore 360 dp, couronne prismatique 156 dp (verrouillée 50 % + cadenas ; atteinte pleine avec « 50 »), pilule « ULTIME · NIVEAU MAX » en dégradé, « Gigachad » 34 sp / 700, « Niveau 50 · le sommet du Parcours » (atteinte : « Niveau max atteint »), phrase ; **récompense finale** intégrée dessous (carte de même largeur que les autres, « Récompense finale » / « Niveau 50 ») ; le rail s'arrête sous elle (anneau 20 dp), le repère s'y pose au niveau 50 et au-delà.

### Badges (phase 2b, docs/PLAN_parcours.md §4)
Puce « Badges · N / 23 » dans l'en-tête du Parcours ; écran plein : barre (retour + « Badges »), « N paliers sur 23 » (18 sp), « +625 XP gagnés avec les badges » (14 sp `#A9B1B0`), grille 3 colonnes (2 à partir de ×1,5), tuiles sans fond : hexagone arrondi 72 dp (teal `#43DCD0` pour Pompes et Défis libres, orange `#FFAD5C` pour le reste, icône sombre ; famille vide `#262728` / icône `#8A9190`), points (un par palier), nom 15 sp sur 2 lignes réservées, « 340 / 500 » 13 sp ou « Complet ». Feuille : poignée, forme 64 dp + nom, 16 dp, un palier par ligne (romain, seuil, « +XP », date + coche, ou « 750 / 1 000 » à droite et barre pleine largeur dessous, ou grisé), 24 dp, « Fermer ». Toutes les feuilles (badges, Parcours) : poignée, contenu, 24 dp, « Fermer ». Nombres : espace insécable U+00A0 (`FrNumber`).

### Réglages
Même langage, **sans curseur** : sections en cartes groupées (rayon 28 dp, fond `#1E1F20`, titre de section `#A8C7FA`), une ligne par réglage : libellé à gauche, valeur à droite (`#C4C7C5`), et pour les valeurs numériques deux boutons ronds tonaux « − » / « + » (40 dp, fond `#282A2C`, icône `#E3E3E3`). Mêmes bornes qu'avant (seuil 5–120 min **par pas de 5**, pompes 5–50, jokers 0–5, durée 1–15 min, objectif quotidien 10–300 par pas de 10). Un bouton « − » / « + » **maintenu appuyé** répète le pas automatiquement (après ~0,5 s, de plus en plus vite) pour tous les réglages numériques.
- Sections : **Applis et limites** (une ligne par appli avec son seuil + « Choisir les applis » + « Limite d'écran indicative »), **Défi** (pompes par défi, objectif quotidien, difficulté progressive, mode caméra en bouton segmenté M3 FACE / PROFIL), **Jokers** (nombre par jour, durée), **Son** (bip). Permissions et À propos suivront.
- Interrupteurs M3 aux couleurs du thème : piste `#004A77` et pouce `#C2E7FF` quand activé.
- **Brouillon** (UI-2) : plus de ligne d'explication sous le titre. Une icône info ⓘ (Outlined.Info, 40 dp, `#C4C7C5`) à droite du titre ouvre une boîte de dialogue du thème : « Tes changements ne s'appliquent qu'après « Valider ». Ce qui te rend plus strict s'applique tout de suite ; ce qui assouplit attend minuit. » Un bandeau discret « Modifications non validées » + boutons « Annuler » (contour) et « Valider » (pilules 40 dp) est épinglé en bas de l'écran, visible seulement quand le brouillon diffère des réglages ; il remplace les anciens boutons Valider / Annuler les modifications du bas de page, supprimés ; les mentions « → demain » sur les lignes restent. Logique de brouillon / récapitulatif inchangée.
- **Limite d'écran indicative** (section Applis et limites, défaut 3 h, 30 min à 8 h par pas de 30 min) : sert UNIQUEMENT à colorer la carte « Écran total » de Progrès, ne bloque jamais. Hors règle durcir/assouplir : appliquée tout de suite dans les deux sens (jamais de « → demain »).
- **Objectif quotidien de pompes** (défaut 50) : règle durcir/assouplir (monter = immédiat, baisser = demain). Compte toutes les pompes du jour (défis et défis libres). **Objectif hebdomadaire** (`weeklyGoal`, 0 = « Auto » = quotidien × 7) : appliqué tout de suite dans les deux sens, affichage seulement.
- Section « En attente pour demain » en tête quand le brouillon contient des assouplissements ; message rouge « Blocage en cours : les réglages sont consultables… » quand une appli est bloquée.
- **Changements en attente** (section « En attente pour demain », lignes « 15 min → 30 min demain » sous les réglages, « retrait demain » du sélecteur d'applis ; décision du 14/11/2026) : JAMAIS de rouge. Texte en `#C2E7FF` (`PbColors.PendingText`), précédé d'une icône horloge (`Icons.Filled.Schedule`, Material, même famille que les autres icônes) de la taille du texte, en sp donc suivant l'échelle de police (composable `PendingText`, aligné sur la première ligne). Le rouge (`StatusRed`) reste réservé à « Blocage en cours… » (et à « Manque : … » de l'onboarding).

## Défi libre — UI-3

- Bouton « Défi libre » de l'Accueil (pilule bleue) : ouvre une feuille du bas (« Défi libre », « Encore 25 min à gagner aujourd'hui ») avec 3 cartes (fond `#282A2C`, rayon 20 dp) : 10 pompes = +5 min, 20 = +12 min, 30 = +20 min. **Plafond : 30 min gagnées par jour**, remis au vrai minuit (UsageTimer.freeCreditMs, même règle anti-horloge que les cumuls). Un choix qui dépasserait le plafond affiche le gain réellement obtenu ; plafond atteint : « 0 min (plafond atteint) », les choix restent possibles et les pompes comptent quand même pour le Parcours.
- Le défi réutilise l'écran de défi existant (ChallengeScreen : caméra, détecteur, bip, libération de la caméra), hébergé par MainActivity (`Screen.CHALLENGE`, `ChallengeFlowScreen`). Abandon (retour, ou sortie de l'appli) : rien n'est crédité ni compté.
- Réussite : le gain (plafonné) et les pompes sont enregistrés tout de suite (stats, total à vie, niveaux, badges). Plusieurs applis surveillées : feuille « Où mettre ton temps ? » (choix obligatoire, temps restant de chaque appli) ; si l'appli est quittée avant le choix, l'appli la plus utilisée reçoit le temps. Une seule appli : automatique. Le crédit réduit le cumul du jour de l'appli (jamais sous 0, sans effet sur une appli bloquée). **Écran de fin animé** (`ui/screen/FreeChallengeResultScreen.kt`, chronologie pure `mouvement/ResultTimeline.kt`) : titre « +12 min sur Instagram » (ou « Défi libre réussi »), « 20 pompes · +45 XP » (le XP défile, `tnum`), éventuelle note « XP réduite après 50 pompes » / « Plafond du jour atteint », puis le **bloc rang** : forme du rang avec le niveau, nom du rang, « Niveau N · X / Y XP » et barre d'XP en couleur du rang qui se remplit depuis la dernière valeur vue (un tour par niveau gagné, accéléré s'il y en a plusieurs ; toucher = saut à l'état final), bouton « Terminer ». Pas d'écran de fin pour le défi de blocage.
- Appli bloquée : le bouton devient **« Défi »** et lance le défi normal de l'appli bloquée (même nombre de pompes, même effet qu'à l'écran de blocage : cumul à 0, grâce, défi compté), sans crédit de temps ; retour à l'Accueil avec un toast.
- Stats : DayStats.freeChallenges / freePushUps / freeMinutes. Les pompes du défi libre sont comprises dans le total du jour (anneau, objectif quotidien, Progrès), mais un défi libre n'est PAS un défi de blocage (il ne casse pas la série et n'entre pas dans « Défis du jour »).

## Niveaux et badges

Système d'XP (`docs/PLAN_parcours.md`, package `xp/`) ; ancien système « pompes à vie » : `HISTORIQUE.md`, « Archives de DESIGN.md ».

- **Niveaux** selon l'XP, jamais à la baisse : journal Room (`xp.db`, `xp_entries`), 12,5 × n × (n − 1) XP pour être niveau n, 50 niveaux, 8 rangs (voir Parcours). Barème dans `XpRules` : jour validé +30, journée complète +20, objectif du jour (seuil ≥ 10 pompes), dégressif après 50 pompes, plafond global 250 XP/jour. La montée de niveau a son écran (voir plus bas) ; l'XP gagnée se voit sur l'écran de fin du défi libre.
- **Badges** : 23 paliers en familles (`xp/BadgeFamilies.kt`), chaque palier rapporte de l'XP (625 XP au total) ; écran « Badges » ouvert par la puce de l'en-tête du Parcours (grille de familles, feuille de détail par famille). Snackbar « Badge … · +N XP » au déblocage. Date de déblocage persistée, déblocage unique.
- Exercices : `journey/Exercise.kt` (POMPE implémenté ; SQUAT et GAINAGE prévus, non implémentés).

## Mouvement — jetons (`ui/theme/PbMotion.kt`, 01/11/2026)

Source unique des courbes et durées de mouvement (chantier Mouvement : phases 1 à 5a validées, 5b en attente de validation ; depuis la 5b TOUTE animation passe par ces jetons). Valeurs du code de `docs/ref/levelup/maquette_levelup.dc.html`.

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

### Mouvement — migration de la phase 5b (docs/PLAN_mouvement.md §25.3, 14/11/2026)
- **Règle** : hors `ui/theme/PbMotion.kt`, aucun `tween(` / `spring(` / `keyframes` / `infiniteRepeatable(` / `snap(`, aucune courbe nommée de Compose, aucun `durationMillis =` / `delayMillis =` ; tout `animate*AsState`, `animateTo`, `animateScrollTo*`, `slideIn/Out`, `fadeIn/Out`, `scaleIn/Out`, `expand*`, `shrink*`, `AnimatedVisibility`, `Crossfade`, `animateContentSize` reçoit une spec citant `PbMotion.` ; chaque `AnimatedContent` a son `transitionSpec` et chaque `togetherWith` son `using` (transition de taille). Garde : `Phase5bGardesTest` (seul PbMotion.kt est exclu). Composants internes à Material sans spec exposée (feuille, boîtes de dialogue, `Switch`, snackbar) : non visés.
- **Valeurs inchangées** (preuve : 90 captures JVM à horloge figée avant / après, 0 pixel différent) : `Standard` = FastOutSlowIn (0,4 / 0 / 0,2 / 1, le défaut d'un `tween`) ; `RingSpec` 250 ms `Standard` (anneau du défi ; PAS `Out`) ; `MarkerSpring` (0,4 / `StiffnessLow`, départ `MarkerFrom` 0,6) et `MarkerBreathSpec` (1 200 ms `Standard`, aller-retour, 1 ↔ 1,05) ; `ArenaZoomSpec` 300 `Decelerate`, `ArenaHaloSpec` 400 `Standard`, `ArenaRevealSpec` 700 + délai 250 `Standard` ; `RowShakeSpec` 300 `Linear` (≠ `Shake` 420 du cadenas) ; `ColorSpring` (tuile), `DpSpring` (points de pagination ; remplace le jeton `Dot`, supprimé) ; `SlideSpring`, `FadeSpring`, `SizeSpring` (`StiffnessMediumLow`, onglets et onboarding, transition de taille nommée `PbSizeTransform`) ; `PageScroll` = `spring()` (`StiffnessMedium` : le défaut de `animateScrollToPage`, pas `MediumLow`). `Phase5bGardesTest` fige chaque jeton « défaut de Compose » à sa valeur littérale.

### Chantier Mouvement — barres d'XP (docs/PLAN_mouvement.md, 01/11/2026)
Toute barre d'XP prend la couleur du rang actuel : Doomscroller **blanc `#FFFFFF`** (la forme reste grise), PNJ `#8FD8A0`, Civil `#A8C7FA`, Athlète `#6FD8E8`, Machine `#CDB4FF`, Master `#FFB2BC`, Légende `#F6C944`, Gigachad prisme étalé sur la piste. Rail du Parcours : chaque tronçon dans la couleur de son rang. Jetons ajoutés : `Decelerate`, `XpFill` 900, `XpFillMin` 300, `XpWrap` 450, `XpLevelTurn` 620 / `XpLevelTurnFast` 70, `GaugeFill` 800, `CountXp` 900, `CountUp` 700, `BarRise` 500, `Stagger` 30 (max 300), `RailFillPerRow` 40 (600–1 400), `RingStep` 250, `Dot` 200. Barres et chiffres d'XP partent de la dernière valeur vue (persistée par surface) ; tout le reste part de 0 à chaque apparition.

### Accueil — apparition en cascade (phase 3, docs/PLAN_mouvement.md §19-§20, 10/11/2026)
- **Une cascade par SESSION** (règle du 10/11/2026, `HomeSessionViewModel` porté par l'activité principale : fermer l'appli depuis les récentes la réinitialise, le processus survivant grâce aux services) : première apparition de l'Accueil après le lancement. Onglet, sous-écran et retour du fond (`ON_START`) ne la rejouent pas. Aux apparitions suivantes : valeur inchangée = posée ; valeur changée depuis le dernier affichage = cet élément seul glisse de l'ancienne à la nouvelle (même `p(t)`, sans cascade) ; carrousel : pas de rejeu des pages. Quitter l'Accueil en pleine cascade : ce qui était parti est posé à sa valeur finale au retour ; ce qui n'était jamais visible joue à sa première apparition (une fois par session).
- **Retenue « LEVEL UP ! »** : au début de TOUTE entrée sur l'Accueil où une montée est en attente, tout ce qui va s'animer (la cascade ou les glissements) attend la fermeture du voile (l'ancienne valeur reste affichée derrière) ; elle ne fige jamais une valeur qui change pendant que l'Accueil est déjà visible.
- **Flamme** : jamais de défilement depuis 0 ; de la dernière série vue (DataStore « journey », clé `streak_seen`, écriture attendue) à la série actuelle si elle a augmenté (4 → 5, une fois) ; inchangée, retombée ou rien d'enregistré = posée.
- **Cascade** de haut en bas, carte par carte : jeton `CardStagger` 60 ms (cumul plafonné `CardStaggerMax` 360) ; dans une carte `Stagger` 30 ms (ordre de lecture). Cartes : rangée du haut, module principal, « Temps restant », une carte par objectif (la bannière et les boutons ne comptent pas). Les cartes elles-mêmes restent posées : seuls barres, anneaux et chiffres partent de 0. Une carte hors écran part quand ≥ 50 % d'elle est visible (`RevealVisible`), sans retard de cascade, une seule fois par apparition ; page du carrousel : la première fois qu'elle s'affiche.
- **Barre + chiffre** : un seul avancement `p(t)` (`GaugeFill` 800, `Decelerate`) ; chiffre = arrondi(`p` × valeur) ; arc / barre plafonnés à 100 %, chiffre jusqu'à la vraie valeur ; valeur 0 posée ; couleur d'usage finale posée dès le début. Chiffre seul (flamme, « N jours sur 7 ») : `CountUp` 700. Mise en page et taille de texte calculées sur le texte FINAL (le chiffre qui défile ne déplace ni ne redimensionne rien). Changement de valeur (écran visible ou depuis le dernier affichage) : de l'ancienne à la nouvelle, sans cascade ; variation de barre < 2 % (`FollowDirect`) = suivi direct.
- **Format** : `FrNumber` à chaque image ; durées par la seule fonction `HomeLogic.durationLabel` (« 45 min », « 1 h », « 1 h 58 min »), seul le numérateur défile (« N min / M min », « n / total »).
- Sceaux : `Pop` + `PopBadge` à la fin du remplissage (tuiles) ou au départ de la carte (objectif atteint) ; cercles 1-2-3 remplis un par un (`CircleStep` 120 ms, `Color` 300) ; barres d'objectifs : `BarRise` 500 du bas, `Stagger` 30.

### Montée de niveau (docs/PLAN_levelup.md, docs/ref/levelup/SPEC_mouvement_levelup.md)
Chronologie pure `levelup/LevelUpTimeline.kt` (instants), cadre pur `levelup/LevelUpFrame.kt` (tout ce qui est dessiné à l'instant t) : l'écran ne garde aucun état d'animation, les tests figent l'horloge. Écarts assumés avec la maquette : chevrons sans coupure à chaque cycle, fondu de couleur de 300 ms sur tous les éléments d'accent (le halo 400 ms).

## Onboarding, blocage et défi — UI-4

- **Onboarding** : pages plein écran, icône dans un rond `#004A77` (devient vert `#0F5223` + coche une fois la permission accordée), titre 28 sp, texte secondaire, badge « Accordé » / « Pas encore autorisé », bouton large Filled 56 dp (`#C2E7FF` / `#001D35`) ; ordre : concept, accessibilité (avec aide « paramètres restreints »), caméra, notifications, récapitulatif (batterie facultative). Pas de permission « superposition ».
- **Blocage** : dégradé `#3B1714` → fond, badge rouge « Temps écoulé », cookie 120 dp `#5C1A16`, carte « N pompes pour continuer », « Faire le défi » plein, « Utiliser un joker (N) » contour.
- **Défi** : anneau 240–280 dp (trait 20 dp, `#4FD6C9`, vert à la fin) sur disque translucide, compteur 128 sp, « sur N », sélecteur FACE/PROFIL en pilule.

