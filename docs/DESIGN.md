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
5. Deux cartes côte à côte : « Pompes » (« 35 / 50 » : pompes du jour / objectif quotidien ; badge vert « Objectif atteint » seulement quand l'objectif est atteint) et « Défis du jour » (pastilles rondes : coche verte par défi réussi, chiffre gris pour le prochain + « Prochain : N pompes »).
6. Pas de FAB sur l'Accueil : « Défi libre » n'existe que comme bouton pilule.

### Progrès (teinte violette)
1. Titre « Progrès », phrase-résumé (ex. « Ton temps d'écran baisse de 18 % cette semaine ») + une ligne.
2. Sélecteur segmenté Jour / Semaine / Mois.
3. Carte principale : moyenne des applis surveillées (grand chiffre + badge « Limite tenue »), graphique en barres arrondies (une par jour, couleur d'usage), ligne pointillée de la limite, jour courant entouré d'un rond clair. Pas de légende permanente (appui long sur une barre = détail).
4. Deux cartes : « Écran total » (toutes applis, couleur selon une limite indicative non bloquante) et « Pompes » (avec badge d'évolution).
5. En dessous (défilement) : une carte par appli avec son mini-graphique.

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
Même langage, **sans curseur** : sections en cartes groupées (rayon 28 dp, fond `#1E1F20`, titre de section `#A8C7FA`), une ligne par réglage : libellé à gauche, valeur à droite (`#C4C7C5`), et pour les valeurs numériques deux boutons ronds tonaux « − » / « + » (40 dp, fond `#282A2C`, icône `#E3E3E3`). Mêmes bornes et pas qu'avant (seuil 5–120 min, pompes 5–50, jokers 0–5, durée 1–15 min, objectif quotidien 10–300 par pas de 10).
- Sections : **Applis et limites** (une ligne par appli avec son seuil + « Choisir les applis »), **Défi** (pompes par défi, objectif quotidien, difficulté progressive, mode caméra en bouton segmenté M3 FACE / PROFIL), **Jokers** (nombre par jour, durée), **Son** (bip). Permissions et À propos suivront.
- Interrupteurs M3 aux couleurs du thème : piste `#004A77` et pouce `#C2E7FF` quand activé.
- Une seule ligne d'explication du brouillon ; brouillon + « Valider » / récapitulatif inchangés côté logique.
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
