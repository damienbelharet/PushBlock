# PushBlock — Design de l'interface (référence pour les agents)

Source : maquette validée par Damien le 29/10/2026 (canevas « PushBlock — maquette UI » : Accueil, Progrès, Parcours).
Captures : `docs/maquettes/accueil.png`, `progres.png`, `parcours.png` — à regarder avant de coder un écran.

Inspiration : la nouvelle appli Google Health / Fitbit (Material 3 Expressive). Le rendu doit en reprendre l'esprit : sombre, cartes très arrondies, boutons pilule, badges verts, teinte de fond qui change selon l'onglet.

## Principes (non négociables)

- **Toujours sombre.** Pas de thème clair.
- **Minimaliste** : peu d'informations par écran, beaucoup d'espace. Ne rien ajouter « pour remplir ». Une phrase-résumé en haut de chaque onglet, puis l'essentiel.
- **Tout en français.** « Urgence » s'appelle désormais **« Joker »** partout (UI, notifications, stats).
- Police : celle du système (Google Sans sur Pixel). Ne pas embarquer de police.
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
5. **Modules** (maquette `accueil.png` mise à jour, UI-1c) — carrousel horizontal à 2 pages (HorizontalPager, hauteur 222 dp = 3 tuiles de 70 dp + 2 espaces de 6 dp), indicateur de pages façon Google (point actif allongé 20×8 dp, inactifs 8 dp) ; il remplace les anciennes cartes « Pompes » et « Défis du jour ».
   - **Page 1** : à gauche, grand anneau (172 dp, trait 26 dp, piste `#2C2D2F`, progression `#4FD6C9` à extrémités arrondies, départ en bas, sens horaire). Au centre, les pompes du jour (42 sp ; 36 sp à 3 chiffres). « Pompes » suit la courbe en haut, « sur <objectif quotidien> » (`#4FD6C9`) suit la courbe en bas, à l'intérieur de l'anneau avec 8 dp de marge. À droite, 3 tuiles empilées de 70 dp, rayon 18 dp : **a.** Écran du jour (fond `#8B5AC8`, pastille « cookie » 12 crans `#E5CCFF`, icône téléphone `#3E1C6E`, valeur `#F6ECFF` au-dessus du libellé `#F0E2FF`) ; **b.** appli surveillée la plus proche de sa limite (fond `#0A4C57`, partie claire `#0E7C8B` à gauche = part de temps restant, capsule verticale 30×58 dp `#062E35` avec sablier `#7FE3F2`, nom `#A3EEF8`, valeur `#E3FBFF` ; « Bloquée » si bloquée, « Joker m:ss » sous joker, jauge = part de joker restante) ; **c.** Jokers (fond `#36373A`, capsule `#232426`, « Jokers » + « N restants »).
   - **Page 2** : grille 2 colonnes × 3 lignes de tuiles du même style (voisines de couleurs différentes) : Série (ambre `#5C4300` / clair `#8A6700`), Niveau du Parcours (sarcelle, jauge vers le niveau suivant : « X / Y » pompes), Défis du jour (gris), Pompes de la semaine (bleu `#0B3AA0` / clair `#3367D6`, jauge = objectif quotidien × 7), Écran de la semaine (sarcelle, moyenne par jour), Meilleure série (ambre). Le niveau se calcule sur les 90 jours de statistiques conservés (pas encore de total à vie).
   - Écran du jour = temps d'écran TOTAL du jour (toutes les applis lançables au premier plan, hors lanceur et PushBlock, écran allumé et déverrouillé : ScreenTimeTracker, UI-2). Les autres tuiles « écran » (moyenne de la semaine) comptent encore les applis surveillées seulement.
6. Ligne de boutons : « Défi libre », « Joker (N) » et, à droite, un bouton rond « crayon » (48 dp, `#282A2C`) qui affiche « Bientôt : personnalise tes modules ».
7. Carte « Temps restant » (comme avant, sous la ligne de boutons).
8. **Objectifs** (titre 22 sp) : 3 cartes (fond `#1E1F20`, rayon 28 dp, padding 22 dp), texte à gauche, visuel à droite. Semaine = lundi → dimanche, remise à zéro **le lundi au vrai minuit** (le minuteur mémorise le lundi de départ et ne l'avance que dans la branche « vrai minuit » : horloge modifiée à la main = rien ne change, et la semaine ne recule jamais).
   - « 3 défis libres cette semaine » : cercles 3 · 2 · 1 (`#333537`, chiffres `#8E918F`) qui se remplissent en `#A8C7FA` ; reste à 0 tant que le défi libre n'existe pas (UI-3).
   - « 7 jours sous tes limites » : 7 barres arrondies 12×38 dp, `#A8C7FA` pour les jours réussis, « Encore N jours ». Jour réussi = même règle que la série (aucun défi ni joker, aucune appli à sa limite) ; aujourd'hui compte tant qu'il n'a pas échoué ; les jours d'avant la première statistique ne comptent pas.
   - « 3 jours sans joker » : cercles 3 · 2 · 1, « N jours restants ». Jours d'affilée sans joker jusqu'à aujourd'hui, sans remonter avant le lundi.
   - Objectif atteint : le visuel devient le sceau vert de Google (cookie 12 crans `#34A853`, coche `#0D1F12`) et le sous-texte disparaît.
9. Pas de FAB sur l'Accueil : « Défi libre » n'existe que comme bouton pilule.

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

### Parcours (teinte sarcelle)
1. Titre « Parcours », phrase-résumé (« 130 pompes avant le niveau 4 ») + une ligne.
2. **Chemin courbe en S qui monte** (pas de ligne droite) : partie parcourue en trait plein `#80D5D0` (6 dp), suite en pointillés `#3A4544` qui se perdent vers le haut. Défilable vers le haut pour voir les niveaux suivants.
3. **Grosses balises avec léger relief** : la forme + la même forme décalée de 5–6 dp vers le bas, plus sombre (épaisseur).
   - Niveau réussi : forme **« cookie »** (cercle à 9 ondulations douces, amplitude ~6 %), `#2E7D78`, coche claire. Pas de sceau vert.
   - Niveau en cours : cookie plus grand (~104 dp) `#80D5D0`, numéro sombre, **anneau de progression** autour (pas de barre séparée), libellé à côté « Niveau N · X / Y pompes ».
   - Niveaux à venir : ronds `#2A3433` avec numéro, de plus en plus estompés en montant (opacité 0,8 puis 0,55).
   - Badges sur le chemin : forme **« trèfle »** (4 lobes, amplitude ~14 %), icône au centre ; libellé court à côté.
4. Seuls le niveau en cours et le prochain ont un texte (le prochain indique ce qu'il débloque, ex. « Débloque le squat »).

### Réglages
Même langage, **sans curseur** : sections en cartes groupées (rayon 28 dp, fond `#1E1F20`, titre de section `#A8C7FA`), une ligne par réglage : libellé à gauche, valeur à droite (`#C4C7C5`), et pour les valeurs numériques deux boutons ronds tonaux « − » / « + » (40 dp, fond `#282A2C`, icône `#E3E3E3`). Mêmes bornes qu'avant (seuil 5–120 min **par pas de 5**, pompes 5–50, jokers 0–5, durée 1–15 min, objectif quotidien 10–300 par pas de 10). Un bouton « − » / « + » **maintenu appuyé** répète le pas automatiquement (après ~0,5 s, de plus en plus vite) pour tous les réglages numériques.
- Sections : **Applis et limites** (une ligne par appli avec son seuil + « Choisir les applis » + « Limite d'écran indicative »), **Défi** (pompes par défi, objectif quotidien, difficulté progressive, mode caméra en bouton segmenté M3 FACE / PROFIL), **Jokers** (nombre par jour, durée), **Son** (bip). Permissions et À propos suivront.
- Interrupteurs M3 aux couleurs du thème : piste `#004A77` et pouce `#C2E7FF` quand activé.
- **Brouillon** (UI-2) : plus de ligne d'explication sous le titre. Une icône info ⓘ (Outlined.Info, 40 dp, `#C4C7C5`) à droite du titre ouvre une boîte de dialogue du thème : « Tes changements ne s'appliquent qu'après « Valider ». Ce qui te rend plus strict s'applique tout de suite ; ce qui assouplit attend minuit. » Un bandeau discret « Modifications non validées » + bouton « Valider » (pilule 40 dp) est épinglé en bas de l'écran, visible seulement quand le brouillon diffère des réglages ; les mentions « → demain » sur les lignes restent. Logique de brouillon / récapitulatif inchangée.
- **Limite d'écran indicative** (section Applis et limites, défaut 3 h, 30 min à 8 h par pas de 30 min) : sert UNIQUEMENT à colorer la carte « Écran total » de Progrès, ne bloque jamais. Hors règle durcir/assouplir : appliquée tout de suite dans les deux sens (jamais de « → demain »).
- **Objectif quotidien de pompes** (défaut 50) : règle durcir/assouplir (monter = immédiat, baisser = demain). Compte toutes les pompes du jour (défis ; défis libres plus tard).

## Défi libre (nouvelle fonction)

- Lançable depuis l'Accueil (bouton + FAB), hors blocage.
- Barème : 10 pompes = +5 min, 20 = +12 min, 30 = +20 min. **Plafond : 30 min gagnées par jour** (remise au vrai minuit, règle anti-horloge).
- À la fin, l'utilisateur choisit l'appli qui reçoit le temps (automatique s'il n'y en a qu'une). Le temps gagné réduit le cumul de cette appli (sans passer sous 0).
- Pendant un blocage, un défi libre compte comme le défi normal de l'appli bloquée (même nombre de pompes requis).
- Les pompes du défi libre comptent pour les stats, les niveaux et les badges.

## Parcours : niveaux et badges

- Niveaux selon le **total de pompes** (défis + défis libres) : 1 = 50, 2 = 100, 3 = 250, 4 = 500, 5 = 1 000, puis +750 par niveau.
- Prévoir dès maintenant une notion d'**exercice** (pompe aujourd'hui ; squat et gainage plus tard) : le niveau 4 affichera « Débloque le squat » mais le squat n'est pas implémenté.
- Badges de départ (peu, pas de gadget) : séries de 3, 7, 30 jours sous les limites ; 100, 500, 1 000 pompes ; premier défi libre ; une semaine sans joker.
